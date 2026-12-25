package de.miraculixx.mtimer.fabric

import de.miraculixx.mcommons.serializer.miniMessage
import de.miraculixx.mtimer.data.TimerDisplaySlot
import de.miraculixx.mutils.fabric.network.CoreNetwork
import net.minecraft.core.Holder
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.*
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerBossEvent
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.world.BossEvent
import java.util.*

/**
 * Shows every player the timer of [TimerSession.shown]. Players with the mod draw it themselves above the hotbar and only get
 * the state when it changes. Players without it get the text in the action bar or a boss bar every tick, like on Paper
 */
class TimerDisplay(private val session: TimerSession) {
    private val bars = HashMap<UUID, ServerBossEvent>()
    /** Players without the mod that saw a text in the action bar, so it can be cleared once */
    private val inActionBar = HashSet<UUID>()
    private var ticks = 0

    internal fun tick() {
        // Players with the mod count on their own, a regular update only corrects small differences
        val sync = ticks++ % SYNC == 0
        session.server.playerList.players.forEach { player ->
            if (CoreNetwork.hasMod(player)) {
                if (sync) sendHud(player)
            } else showVanilla(player)
        }
    }

    /** Sends a change right away to everyone who sees [timer] */
    internal fun changed(timer: FabricTimer) = session.server.playerList.players.forEach { player ->
        if (CoreNetwork.hasMod(player) && (timer.owner == null || timer.owner == player.uuid)) sendHud(player)
    }

    internal fun join(player: ServerPlayer) = sendHud(player)

    internal fun quit(player: ServerPlayer) {
        bars.remove(player.uuid)?.removeAllPlayers()
        inActionBar.remove(player.uuid)
    }

    internal fun close() {
        bars.values.forEach { it.removeAllPlayers() }
        bars.clear()
    }

    private fun sendHud(player: ServerPlayer) {
        val timer = session.shown(player)
        val state = if (timer == null) TimerHudState(false)
        else TimerHudState(true, timer.running, timer.countUp, timer.time.inWholeMilliseconds, timer.design, timer.personal, timer.animator, timer.synced)
        CoreNetwork.send(player, TimerChannels.HUD, state)
    }

    private fun showVanilla(player: ServerPlayer) {
        val timer = session.shown(player)
        val boss = TimerConfig.settings.displaySlot == TimerDisplaySlot.BOSSBAR
        if (timer == null || !boss) bars.remove(player.uuid)?.removeAllPlayers()
        if (timer == null) {
            if (inActionBar.remove(player.uuid)) player.connection.send(ClientboundSetActionBarTextPacket(Component.empty()))
            return
        }
        val text = miniMessage.deserialize(timer.miniMessage()).native()
        if (!boss) {
            inActionBar.add(player.uuid)
            return player.connection.send(ClientboundSetActionBarTextPacket(text))
        }
        if (inActionBar.remove(player.uuid)) player.connection.send(ClientboundSetActionBarTextPacket(Component.empty()))
        val bar = bars.getOrPut(player.uuid) {
            ServerBossEvent(UUID.randomUUID(), text, BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS).apply { addPlayer(player) }
        }
        bar.name = text
        bar.color = runCatching { BossEvent.BossBarColor.valueOf(timer.design.barColor.name) }.getOrDefault(BossEvent.BossBarColor.WHITE)
    }

    /** Title and the end sound of the design for everyone who saw the countdown */
    internal fun timeUp(timer: FabricTimer) = session.server.playerList.players.forEach { player ->
        if (timer.owner != null && timer.owner != player.uuid) return@forEach
        if (timer.owner == null && !timer.visible) return@forEach
        val language = player.language
        player.connection.send(ClientboundSetTitlesAnimationPacket(6, 100, 20))
        player.connection.send(ClientboundSetSubtitleTextPacket(text(language, "event.timeout.sub").native()))
        player.connection.send(ClientboundSetTitleTextPacket(text(language, "event.timeout.head").native()))
        val sound = timer.design.stopSound
        val id = Identifier.tryParse(sound.key)?.takeIf { sound.key.isNotBlank() } ?: return@forEach
        player.connection.send(ClientboundSoundPacket(Holder.direct(SoundEvent.createVariableRangeEvent(id)), SoundSource.MASTER,
            player.x, player.y, player.z, 1f, sound.pitch.coerceIn(0f, 2f), player.random.nextLong()))
    }

    companion object {
        const val SYNC = 20
    }
}
