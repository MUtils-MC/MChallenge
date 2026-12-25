package de.miraculixx.mchallenge.fabric.client.mods.misc

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.utils.Trails
import de.miraculixx.mutils.fabric.client.render.WorldMarks
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.Vec3

/** Draws the tiles of [Trails] near the player: lines of Tron, the snake */
class TrailClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    private val tiles = HashMap<String, HashMap<Long, Int>>()
    private var shownAt: BlockPos? = null
    private var dirty = true

    init {
        ctx.event("trail", Trails.Update.serializer()) { update ->
            val map = tiles.getOrPut(update.dimension) { HashMap() }
            if (update.reset) map.clear()
            update.tiles.forEach { (pos, color) -> if (color == 0) map.remove(pos) else map[pos] = color }
            dirty = true
        }
    }

    override fun tick() {
        val player = Minecraft.getInstance().player ?: return
        val pos = player.blockPosition()
        if (!dirty && pos == shownAt) return
        dirty = false
        shownAt = pos
        val map = tiles[player.level().dimension().identifier().toString()].orEmpty()
        WorldMarks.set(ctx.id, map.mapNotNull { (key, color) ->
            val tile = BlockPos.of(key)
            if (tile.distManhattan(pos) > RANGE) return@mapNotNull null
            WorldMarks.Square(Vec3(tile.x + 0.5, tile.y.toDouble(), tile.z + 0.5), 1f, color)
        })
    }

    override fun stop() = WorldMarks.remove(ctx.id)

    private companion object {
        const val RANGE = 40
    }
}
