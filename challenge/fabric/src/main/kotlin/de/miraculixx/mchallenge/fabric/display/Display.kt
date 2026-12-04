package de.miraculixx.mchallenge.fabric.display

import de.miraculixx.challenge.api.settings.ComponentSerializer
import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.network.ChallengeChannels
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mchallenge.fabric.utils.play
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mcommons.text.plus
import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import de.miraculixx.mutils.fabric.event.PlayerQuitEvent
import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.serialization.Serializable
import net.kyori.adventure.text.Component
import net.minecraft.core.Holder
import net.minecraft.server.level.ServerBossEvent
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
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
    val note: @Serializable(with = ComponentSerializer::class) Component? = null,
    val tone: Urgency? = null,
    val look: String? = null,
    val icons: List<String> = emptyList(),
    val crossed: Boolean = false
) {
    private val total get() = if (seconds != null && progress > 0) seconds / progress else 0f

    /** The last seconds that get a tick each */
    val criticalSeconds get() = minOf(10, (total / 3).toInt())

    val urgency get() = tone ?: when {
        seconds == null -> Urgency.CALM
        seconds <= criticalSeconds -> Urgency.CRITICAL
        progress <= 0.25f -> Urgency.WARN
        else -> Urgency.CALM
    }
}

/** Only displays with a countdown get urgent, others can set a tone */
enum class Urgency(internal val bar: BossEvent.BossBarColor) {
    CALM(BossEvent.BossBarColor.BLUE),
    WARN(BossEvent.BossBarColor.YELLOW),
    CRITICAL(BossEvent.BossBarColor.RED)
}

/** Something happened to the player. See STYLE.md before adding one */
@Serializable
enum class Cue(internal val vanilla: Holder<SoundEvent>) {
    HURT(Holder.direct(SoundEvents.PLAYER_HURT)),
    LOSS(Holder.direct(SoundEvents.BEACON_DEACTIVATE)),
    GAIN(Holder.direct(SoundEvents.EXPERIENCE_ORB_PICKUP)),
    NEWS(SoundEvents.NOTE_BLOCK_PLING)
}

/** @param text short and without words, shown on a marker below the display */
@Serializable
data class CueData(val display: String, val cue: Cue, val text: String? = null)

fun formatTime(seconds: Int): String {
    val time = "%02d:%02d".format(seconds / 60 % 60, seconds % 60)
    return if (seconds >= 3600) "${seconds / 3600}:$time" else time
}

/** Icon of a player's face, works for [DisplayContent.icon] and [DisplayContent.icons] */
fun playerIcon(uuid: UUID) = "player:$uuid"

/**
 * What one player sees. [seconds] makes it a countdown, [note] replaces bar and time (like done/maxed).
 * [icons] and [crossed] are only used by badges
 */
class DisplayContent(
    val text: Component, val progress: Float, val seconds: Int? = null, val note: Component? = null,
    val icon: String? = null, val tone: Urgency? = null, val icons: List<String> = emptyList(), val crossed: Boolean = false
)

/**
 * Shown on the HUD for players with the mod, as bossbar for everyone else.
 * @param look a client drawing other than the title plate, see [Displays.BADGE]
 * @param bossbar false: players without the mod get nothing
 */
class Display internal constructor(
    private val displays: Displays, private val id: String, private val icon: String?, private val look: String?, private val bossbar: Boolean
) {
    private val bars = HashMap<UUID, ServerBossEvent>()
    private val shown = HashSet<UUID>()
    private var content: ((ServerPlayer) -> DisplayContent?)? = null
    internal var paused = false
        set(value) {
            if (field == value) return
            field = value
            displays.players.forEach { show(it) }
        }

    /**
     * The same for everyone
     * @param progress 0 to 1
     * @param note replaces bar and time for players who are done
     * @param icon replaces the icon of the display
     */
    fun update(
        progress: Float, seconds: Int? = null, note: (ServerPlayer) -> Component? = { null }, icon: String? = null, tone: Urgency? = null,
        text: (Locale) -> Component
    ) = updateEach { player -> DisplayContent(text(player.locale), progress, seconds, note(player), icon, tone) }

    /** Different for each player, null hides it for that player */
    fun updateEach(content: (ServerPlayer) -> DisplayContent?) {
        this.content = content
        displays.players.forEach { show(it) }
    }

    /** @param sounds unique for this challenge, played on top of the sound of the cue */
    fun cue(player: ServerPlayer, cue: Cue, text: String? = null, vararg sounds: Holder<SoundEvent>) {
        if (CoreNetwork.hasMod(player)) CoreNetwork.send(player, ChallengeChannels.CUE, CueData(id, cue, text)) else player.play(cue.vanilla)
        sounds.forEach { player.play(it) }
    }

    fun cue(player: ServerPlayer, cue: Cue, text: String?, sound: SoundEvent) = cue(player, cue, text, Holder.direct(sound))

    fun hide() {
        content = null
        displays.players.forEach { hide(it) }
        bars.values.forEach { it.removeAllPlayers() }
        bars.clear()
        shown.clear()
    }

    fun remove() {
        hide()
        displays.all.remove(this)
    }

    private fun hide(player: ServerPlayer) {
        if (!shown.remove(player.uuid)) return
        if (CoreNetwork.hasMod(player)) CoreNetwork.send(player, ChallengeChannels.DISPLAY_HIDE, id)
        bars.remove(player.uuid)?.removeAllPlayers()
    }

    internal fun show(player: ServerPlayer) {
        val content = content ?: return
        val entry = content(player) ?: return hide(player)
        shown.add(player.uuid)
        val data = DisplayData(
            id, entry.text, if (entry.note != null) 0f else entry.progress.coerceIn(0f, 1f), entry.icon ?: icon,
            entry.seconds.takeIf { entry.note == null }, paused, entry.note, entry.tone, look, entry.icons, entry.crossed
        )
        if (CoreNetwork.hasMod(player)) return CoreNetwork.send(player, ChallengeChannels.DISPLAY, data)
        if (!bossbar) return
        val title = (data.note?.let { data.text + cmp(" - ") + it } ?: data.seconds?.let { data.text + cmp(" ${formatTime(it)}") } ?: data.text).native()
        val bar = bars.getOrPut(player.uuid) {
            ServerBossEvent(UUID.randomUUID(), title, BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS).apply { addPlayer(player) }
        }
        bar.name = title
        bar.progress = data.progress
        bar.color = if (data.paused || data.note != null) BossEvent.BossBarColor.WHITE else data.urgency.bar
    }

    internal fun forget(player: ServerPlayer) {
        shown.remove(player.uuid)
        bars.remove(player.uuid)?.removeAllPlayers()
    }
}

class Displays internal constructor(private val session: ChallengeSession) {
    companion object {
        /** Small plate at the top left for a rule that is always on, like a multiplier. Text and [DisplayContent.icons], no bar */
        const val BADGE = "badge"
    }

    internal val all = ArrayList<Display>()
    internal val players get() = session.server.playerList.players

    fun create(id: String, icon: String? = null, look: String? = null, bossbar: Boolean = true) = Display(this, id, icon, look, bossbar).also { all.add(it) }

    internal fun setup() {
        session.scope.events.listen<PlayerJoinEvent> { event -> all.forEach { it.show(event.player) } }
        session.scope.events.listen<PlayerQuitEvent> { event -> all.forEach { it.forget(event.player) } }
    }
}
