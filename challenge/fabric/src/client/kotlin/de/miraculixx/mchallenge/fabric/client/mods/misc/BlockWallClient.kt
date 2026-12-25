package de.miraculixx.mchallenge.fabric.client.mods.misc

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.mods.misc.BlockWall
import de.miraculixx.mutils.fabric.client.render.WorldMarks
import kotlinx.serialization.builtins.serializer
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import net.minecraft.util.ARGB
import net.minecraft.world.phys.Vec3

/** A mark on the ground where a wall will appear, amber at first and red shortly before. It gets stronger the closer the wall is */
class BlockWallClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    private class Pending(val column: BlockWall.Column, var ticks: Int)

    private val delay = ctx.state("delay", Int.serializer(), 60)
    private val pending = ArrayList<Pending>()

    init {
        ctx.event("pending", BlockWall.Column.serializer()) { column -> pending.add(Pending(column, delay.value)) }
    }

    override fun tick() {
        val player = Minecraft.getInstance().player ?: return
        pending.removeIf { --it.ticks < 0 }
        val dimension = player.level().dimension().identifier().toString()
        val total = delay.value.coerceAtLeast(1)
        WorldMarks.set(ctx.id, pending.filter { it.column.dimension == dimension }.map {
            val soon = it.ticks < total / 3
            val alpha = 0.55f + 0.45f * (1 - it.ticks / total.toFloat())
            val center = Vec3(it.column.x + 0.5, player.y, it.column.z + 0.5)
            WorldMarks.Square(center, 1f, ARGB.white(alpha), if (soon) DANGER else WARN)
        })
    }

    override fun stop() = WorldMarks.remove(ctx.id)

    private companion object {
        val WARN: Identifier = Identifier.fromNamespaceAndPath("mchallenge", "textures/gui/sprites/world/wall_warn.png")
        val DANGER: Identifier = Identifier.fromNamespaceAndPath("mchallenge", "textures/gui/sprites/world/wall_danger.png")
    }
}
