package de.miraculixx.mchallenge.fabric.display

import de.miraculixx.mchallenge.fabric.network.ChallengeChannels
import de.miraculixx.mchallenge.fabric.utils.play
import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.serialization.Serializable
import net.minecraft.core.Holder
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import net.minecraft.network.chat.TextColor
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket
import net.minecraft.server.MinecraftServer
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource

class TitleSound(val sound: Holder<SoundEvent>, val volume: Float, val pitch: Float)

/** Big word in the middle of the screen when the challenges change their status. Sprites in `status/` */
@Serializable
enum class StatusTitle(val color: Int, internal vararg val sounds: TitleSound) {
    START(0x3FCF7A, TitleSound(Holder.direct(SoundEvents.BEACON_ACTIVATE), 1f, 1f), TitleSound(Holder.direct(SoundEvents.PLAYER_LEVELUP), 0.6f, 1.2f)),
    STOP(0xE8364A, TitleSound(Holder.direct(SoundEvents.BEACON_DEACTIVATE), 1f, 0.9f), TitleSound(SoundEvents.NOTE_BLOCK_BASS, 0.8f, 0.5f)),
    PAUSE(0x837C94, TitleSound(Holder.direct(SoundEvents.BEACON_POWER_SELECT), 0.7f, 0.6f), TitleSound(SoundEvents.NOTE_BLOCK_BASS, 0.5f, 0.8f)),
    RESUME(0x3FA7FF, TitleSound(Holder.direct(SoundEvents.BEACON_POWER_SELECT), 0.8f, 1.3f), TitleSound(SoundEvents.NOTE_BLOCK_PLING, 0.5f, 1.4f));

    val sprite = "status/${name.lowercase()}"

    fun show(server: MinecraftServer) = server.playerList.players.forEach { player ->
        if (CoreNetwork.hasMod(player)) CoreNetwork.send(player, ChallengeChannels.STATUS_TITLE, this)
        else {
            player.connection.send(ClientboundSetTitlesAnimationPacket(4, 28, 8))
            player.connection.send(ClientboundSetSubtitleTextPacket(Component.empty()))
            player.connection.send(ClientboundSetTitleTextPacket(Component.literal(name).withStyle(Style.EMPTY.withBold(true).withColor(TextColor.fromRgb(color)))))
        }
        sounds.forEach { player.play(it.sound, it.volume, it.pitch, SoundSource.UI) }
    }
}
