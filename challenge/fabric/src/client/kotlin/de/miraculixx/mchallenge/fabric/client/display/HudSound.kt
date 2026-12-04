package de.miraculixx.mchallenge.fabric.client.display

import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.sounds.SoundSource

/** Sounds that several challenges use, from sounds.json. Never put them in the registry, players without the mod could not join anymore */
enum class HudSound(path: String, private val source: SoundSource = SoundSource.UI) {
    SHOW("hud.show"),
    HIDE("hud.hide"),
    WARN("hud.warn"),
    TICK("hud.tick"),
    TICK_LAST("hud.tick_last"),
    HURT("cue.hurt", SoundSource.PLAYERS),
    LOSS("cue.loss"),
    GAIN("cue.gain"),
    NEWS("cue.news");

    val id = hudId(path)

    fun play(pitch: Float = 1f) {
        Minecraft.getInstance().soundManager.play(
            SimpleSoundInstance(id, source, 1f, pitch, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true)
        )
    }
}
