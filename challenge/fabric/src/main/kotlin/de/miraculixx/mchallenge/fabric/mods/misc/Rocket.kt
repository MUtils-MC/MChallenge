package de.miraculixx.mchallenge.fabric.mods.misc

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.display.Urgency
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mutils.fabric.event.PlayerFloatEvent
import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import de.miraculixx.mutils.fabric.event.PlayerRespawnEvent
import kotlinx.serialization.builtins.serializer
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.level.Level
import java.util.*

/**
 * Holding jump in the air pushes the player up. The rocket heats up meanwhile and cools down otherwise, at full heat it explodes.
 * The client moves the player, the server keeps the heat. It only explodes after a short time at full heat, so the bar is full on every client
 */
class Rocket(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val step = 1f / (ctx.int("capacity") * 20)
    private val heat = HashMap<UUID, Float>()
    private val overheated = HashSet<UUID>()
    private val ready = ctx.playerState("ready", Boolean.serializer(), true)
    private val display = ctx.display("heat", "firework_rocket")

    init {
        ctx.task(1, 1) {
            ctx.playing.forEach { player ->
                val thrust = thrusting(player)
                val current = ((heat[player.uuid] ?: 0f) + if (thrust) step else -step).coerceIn(0f, 1f + GRACE * step)
                heat[player.uuid] = current
                if (thrust) {
                    player.level().sendParticles(ParticleTypes.FIREWORK, player.x, player.y, player.z, 2, 0.1, 0.05, 0.1, 0.02)
                    if (current >= 1f + GRACE * step) explode(player)
                }
                if (player.uuid in overheated && current <= COOLED) {
                    overheated.remove(player.uuid)
                    ready[player] = true
                }
                if (thrust || current > 0f) display.show(player)
            }
        }
        ctx.listen<PlayerFloatEvent> { if (it.player.playing) it.cancelled = true }
        ctx.listen<PlayerRespawnEvent>(whilePaused = true) {
            heat.remove(it.player.uuid)
            overheated.remove(it.player.uuid)
            ready[it.player] = true
        }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) { display.show(it.player) }
        display.updateEach { player ->
            if (!player.playing) return@updateEach null
            val current = (heat[player.uuid] ?: 0f).coerceAtMost(1f)
            val tone = if (player.uuid in overheated || current >= 0.85f) Urgency.CRITICAL else if (current >= 0.6f) Urgency.WARN else Urgency.CALM
            DisplayContent(player.locale.msg("event.rocket.heat"), current, tone = tone)
        }
    }

    override fun start(): Boolean {
        ctx.players.forEach { display.show(it) }
        return true
    }

    private fun thrusting(player: ServerPlayer) = player.uuid !in overheated && player.lastClientInput.jump() && !player.onGround() &&
        !player.isInWater && !player.isInLava && !player.abilities.flying && !player.isFallFlying && !player.isPassenger

    private fun explode(player: ServerPlayer) {
        overheated.add(player.uuid)
        ready[player] = false
        display.cue(player, Cue.HURT, null, SoundEvents.GENERIC_EXPLODE.value())
        player.level().explode(null, player.x, player.y, player.z, 3f, Level.ExplosionInteraction.NONE)
    }

    companion object {
        private const val COOLED = 0.3f
        /** Ticks at full heat before it explodes */
        private const val GRACE = 10
        /** Upwards speed the client adds each tick, and the highest */
        const val PUSH = 0.12
        const val MAX_SPEED = 0.7
    }
}
