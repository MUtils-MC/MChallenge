package de.miraculixx.mchallenge.fabric.mods.simple

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import kotlinx.serialization.builtins.serializer
import net.minecraft.core.Direction
import net.minecraft.world.entity.LivingEntity

/** Everything near a player flies up, also while the player stands still. Players with the mod see the range as a ring */
class BoostUp(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val radius = ctx.double("radius")
    private val boost = ctx.int("boost").toDouble()
    private val onlyMobs = ctx.bool("mode")

    init {
        ctx.globalState("radius", Double.serializer(), radius)
        ctx.task(1, 1) {
            ctx.playing.forEach { player ->
                player.level().getEntities(player, player.boundingBox.inflate(radius)) { it.position().subtract(player.position()).horizontalDistance() <= radius }.forEach { entity ->
                    if (onlyMobs && entity !is LivingEntity) return@forEach
                    entity.deltaMovement = entity.deltaMovement.with(Direction.Axis.Y, boost)
                    entity.syncVelocity = true
                }
            }
        }
    }
}
