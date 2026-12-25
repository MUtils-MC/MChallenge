package de.miraculixx.mchallenge.fabric.client.mods.simple

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.client.display.HudColors
import de.miraculixx.mchallenge.fabric.client.display.ScreenBorder
import de.miraculixx.mutils.fabric.client.render.WorldMarks
import kotlinx.serialization.builtins.serializer
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player

/** A red ring around everything you have to stay away from. It gets stronger when you come close. With warning, a red border shows how close you are */
class StayAwayClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    private val distance = ctx.state("distance", Double.serializer(), 3.0)
    private val warning = ctx.state("warning", Boolean.serializer(), true)

    override fun tick() {
        val player = Minecraft.getInstance().player ?: return
        val radius = distance.value
        val entities = player.level().getEntitiesOfClass(LivingEntity::class.java, player.boundingBox.inflate(radius + VIEW)) { entity ->
            entity != player && entity.isAlive && !entity.isInvisible && (entity !is Player || (!entity.isSpectator && !entity.isCreative))
        }
        WorldMarks.set(ctx.id, entities.map { entity ->
            val near = entity.distanceTo(player) <= radius + WARN
            WorldMarks.Ring(entity.position(), radius.toFloat(), BRUSH, if (near) 1f else 0.55f)
        })
        if (!warning.value || player.isSpectator || player.isCreative) return
        val nearest = entities.minOfOrNull { it.distanceTo(player).toDouble() } ?: return
        val closeness = ((radius + WARN - nearest) / WARN).coerceIn(0.0, 1.0).toFloat()
        if (closeness > 0) ScreenBorder.hold(HudColors.RED, 0.2f + 0.8f * closeness)
    }

    override fun stop() = WorldMarks.remove(ctx.id)

    private companion object {
        const val VIEW = 12
        const val WARN = 2
        val BRUSH: Identifier = Identifier.fromNamespaceAndPath("mchallenge", "textures/gui/sprites/world/ring_danger.png")
    }
}
