package de.miraculixx.mchallenge.fabric.mods.misc

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.Urgency
import de.miraculixx.mchallenge.fabric.utils.play
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mutils.fabric.event.PlayerMoveEvent
import net.minecraft.core.Holder
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import java.util.*
import kotlin.math.abs

/** Moving on red hurts. Nobody knows how long a light lasts. Players with the mod see a traffic light instead of the plate */
class TrafficLight(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private enum class Light(val tone: Urgency, val sound: Holder<SoundEvent>, val pitch: Float) {
        GREEN(Urgency.CALM, SoundEvents.NOTE_BLOCK_FLUTE, 1.5f),
        YELLOW(Urgency.WARN, SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE, 0.8f),
        RED(Urgency.CRITICAL, SoundEvents.NOTE_BLOCK_BASS, 0.8f)
    }

    private val times = Light.entries.associateWith { light ->
        val name = light.name.lowercase()
        range(ctx.int("$name.min"), ctx.int("$name.max"))
    }
    private val damage = ctx.double("damage").toFloat()
    private val cooldown = HashMap<UUID, Int>()
    private val display = ctx.display("light", "redstone_lamp", LOOK)
    private var light = Light.RED
    private var remaining = 0
    private var ticks = 0

    init {
        ctx.task(20, 20) { if (--remaining <= 0) switch() }
        ctx.task(1, 1) { ticks++ }
        ctx.listen<PlayerMoveEvent> { event ->
            val player = event.player
            if (light != Light.RED || !player.playing) return@listen
            val from = event.from
            val to = event.to
            if (abs(from.x - to.x) < 0.06 && abs(from.y - to.y) < 0.06 && abs(from.z - to.z) < 0.06) return@listen
            if ((cooldown[player.uuid] ?: Int.MIN_VALUE) > ticks) return@listen
            cooldown[player.uuid] = ticks + 30
            ctx.hurt(player, damage)
            display.cue(player, Cue.HURT, "-%.1f".format(Locale.ROOT, damage / 2))
        }
    }

    override fun start(): Boolean {
        switch()
        return true
    }

    private fun switch() {
        light = when (light) {
            Light.RED -> Light.GREEN
            Light.GREEN -> Light.YELLOW
            Light.YELLOW -> Light.RED
        }
        remaining = times.getValue(light).random().coerceAtLeast(1)
        val progress = when (light) {
            Light.GREEN -> 1f
            Light.YELLOW -> 0.5f
            Light.RED -> 0f
        }
        display.update(progress, tone = light.tone) { it.msg("event.trafficLight.${light.name.lowercase()}") }
        ctx.players.forEach {
            display.cue(it, Cue.NEWS)
            it.play(light.sound, 1f, light.pitch)
        }
    }

    companion object {
        const val LOOK = "traffic_light"
        private fun range(a: Int, b: Int) = minOf(a, b)..maxOf(a, b)
    }
}
