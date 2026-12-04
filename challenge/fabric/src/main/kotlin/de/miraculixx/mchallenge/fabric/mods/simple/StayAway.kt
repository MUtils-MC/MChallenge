package de.miraculixx.mchallenge.fabric.mods.simple

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mutils.fabric.event.PlayerMoveEvent
import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.serialization.builtins.serializer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.LivingEntity

/** Coming closer than the distance to any mob or player kills you. Players with the mod see a ring around everything and get a red border as warning instead of damage */
class StayAway(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val distance = ctx.double("distance")
    private val warning = ctx.bool("warning")

    init {
        ctx.globalState("distance", Double.serializer(), distance)
        ctx.globalState("warning", Boolean.serializer(), warning)
        ctx.listen<PlayerMoveEvent> { event ->
            val player = event.player
            if (!player.playing || !player.isAlive) return@listen
            val nearest = player.level().getEntitiesOfClass(LivingEntity::class.java, player.boundingBox.inflate(distance + 2)) { it.counts(player) }
                .minByOrNull { it.distanceTo(player) } ?: return@listen
            if (nearest.distanceTo(player) <= distance) {
                nearest.setGlowingTag(true)
                ctx.kill(player, "stayAway")
            } else if (warning && !CoreNetwork.hasMod(player)) ctx.hurt(player, 0.01f)
        }
    }

    private fun LivingEntity.counts(player: ServerPlayer) = this != player && isAlive && (this !is ServerPlayer || playing)
}
