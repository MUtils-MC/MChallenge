package de.miraculixx.mchallenge.fabric.display

import de.miraculixx.challenge.api.settings.ComponentSerializer
import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.network.ChallengeChannels
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mcommons.text.plus
import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import de.miraculixx.mutils.fabric.event.PlayerQuitEvent
import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.serialization.Serializable
import net.kyori.adventure.text.Component
import net.minecraft.core.Holder
import net.minecraft.network.protocol.game.ClientboundSoundPacket
import net.minecraft.server.level.ServerBossEvent
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.BossEvent
import java.util.*

@Serializable
data class DisplayData(
    val id: String,
    val text: @Serializable(with = ComponentSerializer::class) Component,
    val progress: Float,
    val icon: String? = null,
    val seconds: Int? = null,
    val paused: Boolean = false,
    val note: @Serializable(with = ComponentSerializer::class) Component? = null
) {
    private val total get() = if (seconds != null && progress > 0) seconds / progress else 0f

    /** The last seconds that get a tick each */
    val criticalSeconds get() = minOf(10, (total / 3).toInt())

    val urgency get() = when {
        seconds == null -> Urgency.CALM
        seconds <= criticalSeconds -> Urgency.CRITICAL
        progress <= 0.25f -> Urgency.WARN
        else -> Urgency.CALM
    }
}

/** Only displays with a countdown get urgent */
enum class Urgency(internal val bar: BossEvent.BossBarColor) {
    CALM(BossEvent.BossBarColor.BLUE),
    WARN(BossEvent.BossBarColor.YELLOW),
    CRITICAL(BossEvent.BossBarColor.RED)
}

/** Something happened to the player. See STYLE.md before adding one */
@Serializable
enum class Cue(internal val vanilla: Holder<SoundEvent>) {
    HURT(Holder.direct(SoundEvents.PLAYER_HURT))
}

/** @param text short and without words, shown on a marker below the display */
@Serializable
data class CueData(val display: String, val cue: Cue, val text: String? = null)

fun formatTime(seconds: Int): String {
    val time = "%02d:%02d".format(seconds / 60 % 60, seconds % 60)
    return if (seconds >= 3600) "${seconds / 3600}:$time" else time
}

/** Shown on the HUD for players with the mod, as bossbar for everyone else */
class Display internal constructor(private val displays: Displays, private val id: String, private val icon: String?) {
    private val bars = HashMap<UUID, ServerBossEvent>()
    private var content: ((ServerPlayer) -> DisplayData)? = null
    internal var paused = false
        set(value) {
            if (field == value) return
            field = value
            displays.players.forEach { show(it) }
        }

    /**
     * @param progress 0 to 1
     * @param note replaces bar and time for players who are done
     */
    fun update(progress: Float, seconds: Int? = null, note: (ServerPlayer) -> Component? = { null }, text: (Locale) -> Component) {
        content = { player ->
            val done = note(player)
            if (done != null) DisplayData(id, text(player.locale), 0f, icon, paused = paused, note = done)
            else DisplayData(id, text(player.locale), progress.coerceIn(0f, 1f), icon, seconds, paused)
        }
        displays.players.forEach { show(it) }
    }

    /** @param sounds unique for this challenge, played on top of the sound of the cue */
    fun cue(player: ServerPlayer, cue: Cue, text: String? = null, vararg sounds: Holder<SoundEvent>) {
        if (CoreNetwork.hasMod(player)) CoreNetwork.send(player, ChallengeChannels.CUE, CueData(id, cue, text)) else player.play(cue.vanilla)
        sounds.forEach { player.play(it) }
    }

    private fun ServerPlayer.play(sound: Holder<SoundEvent>) =
        connection.send(ClientboundSoundPacket(sound, SoundSource.PLAYERS, x, y, z, 1f, 1f, random.nextLong()))

    fun hide() {
        content = null
        displays.players.forEach { CoreNetwork.send(it, ChallengeChannels.DISPLAY_HIDE, id) }
        bars.values.forEach { it.removeAllPlayers() }
        bars.clear()
    }

    fun remove() {
        hide()
        displays.all.remove(this)
    }

    internal fun show(player: ServerPlayer) {
        val data = content?.invoke(player) ?: return
        if (CoreNetwork.hasMod(player)) return CoreNetwork.send(player, ChallengeChannels.DISPLAY, data)
        val title = (data.note?.let { data.text + cmp(" - ") + it } ?: data.seconds?.let { data.text + cmp(" ${formatTime(it)}") } ?: data.text).native()
        val bar = bars.getOrPut(player.uuid) {
            ServerBossEvent(UUID.randomUUID(), title, BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS).apply { addPlayer(player) }
        }
        bar.name = title
        bar.progress = data.progress
        bar.color = if (data.paused || data.note != null) BossEvent.BossBarColor.WHITE else data.urgency.bar
    }

    internal fun forget(player: ServerPlayer) {
        bars.remove(player.uuid)?.removeAllPlayers()
    }
}

class Displays internal constructor(private val session: ChallengeSession) {
    internal val all = ArrayList<Display>()
    internal val players get() = session.server.playerList.players

    fun create(id: String, icon: String? = null) = Display(this, id, icon).also { all.add(it) }

    internal fun setup() {
        session.scope.events.listen<PlayerJoinEvent> { event -> all.forEach { it.show(event.player) } }
        session.scope.events.listen<PlayerQuitEvent> { event -> all.forEach { it.forget(event.player) } }
    }
}
