package de.miraculixx.mchallenge.fabric.mods.misc

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.display.formatTime
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mcommons.text.plus
import de.miraculixx.mutils.fabric.event.*
import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import net.kyori.adventure.text.format.NamedTextColor
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.Marker
import java.util.*

/**
 * Every entity has a time to live, players too. Damage moves time from the target to the attacker, a kill moves all of it
 */
class InTime(ctx: ChallengeContext) : FabricChallenge(ctx) {
    /** @param change seconds won or lost just now. @param named the name of the entity already shows it */
    @Serializable
    data class Label(val seconds: Int, val change: Int = 0, val named: Boolean = false)

    private class Named(val entity: Entity, val name: Component?, val visible: Boolean)
    private class Change(val seconds: Int, var left: Int = 3)

    private val playerTime = ctx.int("pTime")
    private val entityTime = ctx.int("eTime")
    private val damageTime = ctx.int("hpTime")
    private val times = HashMap<UUID, Int>()
    private val changes = HashMap<UUID, Change>()
    private val named = HashMap<UUID, Named>()
    private val labels = ctx.event("labels", MapSerializer(Int.serializer(), Label.serializer()))
    private val display = ctx.display("time", "clock")
    private var paused = false

    init {
        ctx.task(20, 20) { second() }
        ctx.listen<EntitySpawnEvent> { if (it.entity !is ServerPlayer && counts(it.entity)) times.putIfAbsent(it.entity.uuid, entityTime) }
        ctx.listen<ItemMergeEvent> { it.cancelled = true }
        ctx.listen<EntityDamageEvent> { event ->
            val attacker = event.source.entity as? LivingEntity ?: return@listen
            if (attacker == event.entity || event.entity.health - event.amount <= 0) return@listen
            transfer(event.entity, attacker, (damageTime * event.amount).toInt())
        }
        ctx.listen<EntityDiedEvent> { event ->
            val attacker = event.source.entity as? LivingEntity
            if (attacker != null && attacker != event.entity) transfer(event.entity, attacker, time(event.entity))
            if (event.entity is ServerPlayer) times[event.entity.uuid] = 0 else times.remove(event.entity.uuid)
        }
        ctx.listen<PlayerRespawnEvent>(whilePaused = true) { if (time(it.player) <= 0) times[it.player.uuid] = playerTime }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) { display.show(it.player) }
        display.updateEach { player ->
            if (!player.playing) return@updateEach null
            val left = time(player)
            DisplayContent(player.locale.msg("items.ch.IN_TIME.n"), (left / playerTime.toFloat()).coerceAtMost(1f), left)
        }
    }

    override fun start(): Boolean {
        ctx.server.allLevels.forEach { level -> level.allEntities.forEach { if (counts(it)) time(it) } }
        update()
        return true
    }

    override fun register() {
        paused = false
    }

    override fun unregister() {
        paused = true
        sendLabels()
    }
    override fun stop() = named.keys.toList().forEach { restore(it) }

    private fun update() = ctx.players.forEach { display.show(it) }
    private fun counts(entity: Entity) = entity !is Marker && (entity !is ServerPlayer || entity.playing)
    private fun time(entity: Entity) = times.getOrPut(entity.uuid) { if (entity is ServerPlayer) playerTime else entityTime }

    private fun transfer(from: LivingEntity, to: LivingEntity, seconds: Int) {
        if (!counts(from) || !counts(to)) return
        val amount = seconds.coerceAtMost(time(from))
        if (amount <= 0) return
        times[from.uuid] = time(from) - amount
        times[to.uuid] = time(to) + amount
        changes[from.uuid] = Change(-amount)
        changes[to.uuid] = Change(amount)
        (from as? ServerPlayer)?.let { display.cue(it, Cue.HURT, "-${amount}s") }
        (to as? ServerPlayer)?.let { display.cue(it, Cue.GAIN, "+${amount}s", SoundEvents.AMETHYST_BLOCK_CHIME) }
    }

    private fun second() {
        changes.values.removeIf { --it.left < 0 }
        ctx.server.allLevels.forEach { level ->
            level.allEntities.filter { it !is ServerPlayer && counts(it) && it.isAlive }.forEach { entity ->
                val left = time(entity) - 1
                times[entity.uuid] = left
                if (left <= 0) expire(level, entity)
            }
        }
        ctx.playing.filter { it.isAlive }.forEach { player ->
            val left = (time(player) - 1).coerceAtLeast(0)
            times[player.uuid] = left
            if (left > 0) return@forEach
            player.level().playSound(null, player.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1f, 1.2f)
            ctx.kill(player, "inTime")
        }
        update()
        sendLabels()
    }

    private fun expire(level: ServerLevel, entity: Entity) {
        level.sendParticles(ParticleTypes.WITCH, entity.x, entity.y + 0.2, entity.z, 20, 0.1, 0.1, 0.1, 0.1)
        level.playSound(null, entity.blockPosition(), SoundEvents.VEX_DEATH, SoundSource.NEUTRAL, 0.7f, 0.1f)
        restore(entity.uuid)
        times.remove(entity.uuid)
        entity.discard()
    }

    private fun near(player: ServerPlayer) =
        player.level().getEntities(player, player.boundingBox.inflate(RANGE)) { counts(it) && it.isAlive && it.uuid in times }

    // Players without the mod get the time as name, the old name comes back when nobody is near
    private fun sendLabels() {
        val wanted = HashSet<UUID>()
        ctx.players.filterNot { CoreNetwork.hasMod(it) }.forEach { player ->
            near(player).filter { it !is ServerPlayer }.forEach { entity ->
                wanted.add(entity.uuid)
                named.getOrPut(entity.uuid) { Named(entity, entity.customName, entity.isCustomNameVisible) }
                entity.customName = text(entity)
                entity.isCustomNameVisible = true
            }
        }
        (named.keys - wanted).forEach { restore(it) }
        ctx.players.filter { CoreNetwork.hasMod(it) }.forEach { player ->
            labels.send(player, near(player).associate { it.id to Label(time(it), changes[it.uuid]?.seconds ?: 0, it.uuid in named) })
        }
    }

    private fun restore(uuid: UUID) {
        val entry = named.remove(uuid) ?: return
        if (entry.entity.isRemoved) return
        entry.entity.customName = entry.name
        entry.entity.isCustomNameVisible = entry.visible
    }

    private fun text(entity: Entity): Component {
        val left = time(entity)
        var text = cmp(formatTime(left), if (left <= 30) NamedTextColor.RED else NamedTextColor.BLUE, true)
        if (paused) text = cmp("${formatTime(left)} paused", NamedTextColor.GRAY, italic = true)
        changes[entity.uuid]?.let { text += cmp(" (${if (it.seconds > 0) "+" else ""}${it.seconds}s)", if (it.seconds > 0) NamedTextColor.GREEN else NamedTextColor.RED) }
        return text.native()
    }

    private companion object {
        const val RANGE = 15.0
    }
}
