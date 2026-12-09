package de.miraculixx.mchallenge.fabric.client.mods.simple

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mutils.fabric.client.render.WorldMarks
import kotlinx.serialization.builtins.serializer
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import net.minecraft.world.entity.player.Player

/** A ring around every player that shows how far the boost reaches. The own ring is the strongest */
class BoostUpClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    private val radius = ctx.state("radius", Double.serializer(), 4.0)

    override fun tick() {
        val own = Minecraft.getInstance().player ?: return
        val marks = own.level().players().filter { !it.isSpectator && !it.isCreative && it.distanceTo(own) <= VIEW }.map { player: Player ->
            WorldMarks.Ring(player.position(), radius.value.toFloat(), BRUSH, if (player == own) 0.8f else 0.5f)
        }
        WorldMarks.set(ctx.id, marks)
    }

    override fun stop() = WorldMarks.remove(ctx.id)

    private companion object {
        const val VIEW = 48
        val BRUSH: Identifier = Identifier.fromNamespaceAndPath("mchallenge", "textures/gui/sprites/world/ring_boost.png")
    }
}
