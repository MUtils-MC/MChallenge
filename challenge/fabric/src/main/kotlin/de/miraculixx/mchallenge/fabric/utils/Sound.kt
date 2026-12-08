package de.miraculixx.mchallenge.fabric.utils

import net.minecraft.core.Holder
import net.minecraft.network.protocol.game.ClientboundSoundPacket
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource

/** Only this player hears it */
fun ServerPlayer.play(sound: Holder<SoundEvent>, volume: Float = 1f, pitch: Float = 1f, source: SoundSource = SoundSource.PLAYERS) =
    connection.send(ClientboundSoundPacket(sound, source, x, y, z, volume, pitch, random.nextLong()))

fun ServerPlayer.play(sound: SoundEvent, volume: Float = 1f, pitch: Float = 1f) = play(Holder.direct(sound), volume, pitch)
