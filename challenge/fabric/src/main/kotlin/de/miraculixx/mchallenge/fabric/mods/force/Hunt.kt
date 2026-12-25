package de.miraculixx.mchallenge.fabric.mods.force

import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.command.literal
import de.miraculixx.mchallenge.fabric.command.run
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.utils.broadcast
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.send
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mcommons.serializer.miniMessage
import de.miraculixx.mcommons.text.*
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.kyori.adventure.text.format.NamedTextColor
import net.minecraft.resources.Identifier
import net.minecraft.sounds.SoundEvents
import net.minecraft.util.datafix.DataFixTypes
import net.minecraft.world.level.saveddata.SavedData
import net.minecraft.world.level.saveddata.SavedDataType

/** Find every entry one after another, all players together. The progress is saved with the world and kept after a stop */
abstract class Hunt<T : Any>(ctx: ChallengeContext, private val key: String, icon: String) : FabricChallenge(ctx) {
    protected abstract val all: List<T>
    protected abstract fun id(entry: T): String
    /** MiniMessage, like `<lang:item.minecraft.stone>` */
    protected abstract fun name(entry: T): String
    protected open fun icon(entry: T): String? = null

    /** After a new target was picked */
    protected open fun targetChanged() = Unit

    private val display = ctx.display("target", icon)
    private val saved get() = ctx.server.dataStorage.computeIfAbsent(HuntProgress.TYPE)
    private val remaining = ArrayList<T>()
    var target: T? = null
        private set

    override fun start(): Boolean {
        val progress = saved[key]
        val byId = all.associateBy { id(it) }
        val current = progress?.current?.let { byId[it] }
        if (current == null) reset() else {
            target = current
            remaining.addAll(progress.remaining.mapNotNull { byId[it] })
        }
        update()
        targetChanged()
        return true
    }

    /** @param by name of the player, or of the one who skipped */
    fun found(by: String) {
        val found = target ?: return
        ctx.server.playerList.players.forEach { player ->
            player.send(player.locale.msg("event.$key.collect", listOf(by, name(found))))
            display.cue(player, Cue.GAIN, "${all.size - remaining.size}/${all.size}", SoundEvents.CHICKEN_EGG)
        }
        next()
        if (target == null) {
            ctx.server.broadcast("event.$key.success", all.size.toString())
            // Not while the event that found it is still running
            ctx.session.scope.tasks.run(1) { ctx.session.stop() }
        }
    }

    fun reset() {
        remaining.clear()
        remaining.addAll(all)
        next()
    }

    private fun next() {
        target = remaining.randomOrNull()?.also { remaining.remove(it) }
        saved[key] = HuntProgress.Entry(target?.let { id(it) }, remaining.map { id(it) })
        update()
        if (target != null) targetChanged()
    }

    private fun update() {
        val done = all.size - remaining.size - if (target == null) 0 else 1
        display.update(done / all.size.toFloat(), icon = target?.let { icon(it) }) { locale ->
            val current = target
            if (current == null) locale.msg("event.hunt.finished")
            else miniMessage.deserialize(name(current)) + cmp(" $done/${all.size}", NamedTextColor.GRAY)
        }
    }

    companion object {
        internal fun registerCommands() = CommandRegistrationCallback.EVENT.register { dispatcher, _, _ ->
            mapOf("itemhunt" to Challenges.ITEM_HUNT, "mobhunt" to Challenges.MOB_HUNT, "deathhunt" to Challenges.DEATH_HUNT).forEach { (name, challenge) ->
                dispatcher.register(literal(name, true) {
                    then(literal("skip") { run { session -> (session.instance(challenge) as? Hunt<*>)?.found(source.textName) ?: notRunning() } })
                    then(literal("reset") { run { session -> (session.instance(challenge) as? Hunt<*>)?.reset() ?: notRunning() } })
                })
            }
        }

        private fun de.miraculixx.mchallenge.fabric.command.Ctx.notRunning() = source.send(source.locale.msg("event.hunt.notRunning"))
    }
}

/** Progress of all hunts of one world */
class HuntProgress : SavedData() {
    class Entry(val current: String?, val remaining: List<String>)

    private val hunts = HashMap<String, Entry>()

    operator fun get(key: String) = hunts[key]

    operator fun set(key: String, entry: Entry) {
        hunts[key] = entry
        setDirty()
    }

    companion object {
        private val ENTRY: Codec<Entry> = RecordCodecBuilder.create { i ->
            i.group(
                Codec.STRING.optionalFieldOf("current").forGetter { java.util.Optional.ofNullable(it.current) },
                Codec.STRING.listOf().fieldOf("remaining").forGetter { it.remaining }
            ).apply(i) { current, remaining -> Entry(current.orElse(null), remaining) }
        }

        val TYPE = SavedDataType(
            Identifier.fromNamespaceAndPath("mchallenge", "hunts"), ::HuntProgress,
            Codec.unboundedMap(Codec.STRING, ENTRY).xmap({ saved -> HuntProgress().apply { hunts.putAll(saved) } }, { it.hunts }),
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE
        )
    }
}
