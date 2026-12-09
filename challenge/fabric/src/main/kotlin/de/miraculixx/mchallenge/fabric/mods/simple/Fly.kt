package de.miraculixx.mchallenge.fabric.mods.simple

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mutils.fabric.event.PlayerGlideEvent
import de.miraculixx.mutils.fabric.event.PlayerSneakEvent
import net.minecraft.core.particles.DustParticleOptions
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import java.util.*

/** Sneaking in the air starts gliding without an elytra, holding sneak boosts in the look direction */
class Fly(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val power = ctx.double("power")
    private val boosting = HashSet<UUID>()

    init {
        ctx.listen<PlayerGlideEvent> { if (it.player.playing) it.allowed = true }
        ctx.listen<PlayerSneakEvent> { event ->
            val player = event.player
            if (!event.sneaking || !player.playing || player.onGround()) return@listen
            if (!player.isFallFlying) {
                player.setPos(player.x, player.y + 0.1, player.z)
                player.push(player.lookAngle.normalize().scale(2.0))
                player.startFallFlying()
            }
            boosting.add(player.uuid)
            player.syncVelocity = true
        }
        ctx.task(1, 1) {
            boosting.removeIf { uuid ->
                val player = ctx.server.playerList.getPlayer(uuid) ?: return@removeIf true
                if (!player.isShiftKeyDown || !player.isFallFlying || player.onGround() || !player.playing) return@removeIf true
                boost(player)
                false
            }
        }
    }

    private fun boost(player: ServerPlayer) {
        player.deltaMovement = player.lookAngle.normalize().scale(power / 2)
        player.syncVelocity = true
        player.addEffect(MobEffectInstance(MobEffects.SPEED, 2, 2, true, false))
        val level = player.level() as ServerLevel
        level.sendParticles(DustParticleOptions(0xFF0000, 1f), player.x, player.y, player.z, 2, 0.05, 0.05, 0.05, 1.0)
        level.sendParticles(ParticleTypes.NAUTILUS, player.x, player.y, player.z, 3, 0.1, 0.1, 0.1, 0.2)
    }
}
