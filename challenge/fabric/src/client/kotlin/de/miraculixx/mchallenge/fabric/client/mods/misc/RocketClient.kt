package de.miraculixx.mchallenge.fabric.client.mods.misc

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.mods.misc.Rocket
import kotlinx.serialization.builtins.serializer
import net.minecraft.client.Minecraft
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.level.GameType
import kotlin.math.min

/** Holding jump in the air pushes the own player up, the server only keeps the heat */
class RocketClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    private val ready = ctx.state("ready", Boolean.serializer(), true)
    private var ticks = 0

    override fun tick() {
        val mc = Minecraft.getInstance()
        val player = mc.player ?: return
        val mode = mc.gameMode?.playerMode
        if (ctx.paused || !ready.value || mode == GameType.CREATIVE || mode == GameType.SPECTATOR) return
        if (!player.input.keyPresses.jump() || player.onGround() || player.isInWater || player.isInLava || player.isFallFlying || player.isPassenger) return
        val motion = player.deltaMovement
        player.setDeltaMovement(motion.x, min(motion.y + Rocket.PUSH, Rocket.MAX_SPEED), motion.z)
        player.fallDistance = 0.0
        player.level().addParticle(ParticleTypes.FLAME, player.x, player.y, player.z, 0.0, -0.2, 0.0)
        if (++ticks % 4 == 0) player.playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.3f, 1.6f)
    }
}
