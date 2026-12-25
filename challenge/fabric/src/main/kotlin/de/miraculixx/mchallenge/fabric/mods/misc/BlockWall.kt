package de.miraculixx.mchallenge.fabric.mods.misc

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mutils.fabric.event.BlockBreakEvent
import de.miraculixx.mutils.fabric.event.BlockMiningEvent
import de.miraculixx.mutils.fabric.event.FluidSpreadEvent
import de.miraculixx.mutils.fabric.event.PlayerMoveEvent
import it.unimi.dsi.fastutil.longs.LongOpenHashSet
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks
import kotlin.math.roundToInt

/** Every block a player leaves becomes a wall from bottom to top after a delay */
class BlockWall(ctx: ChallengeContext) : FabricChallenge(ctx) {
    /** A column that becomes a wall soon, for the preview on the client */
    @Serializable
    data class Column(val dimension: String, val x: Int, val z: Int)

    private val material = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(ctx.enum("material").lowercase())).defaultBlockState()
    private val delay = (ctx.double("delay") * 20).roundToInt().coerceAtLeast(1)
    private val walls = HashMap<ResourceKey<Level>, LongOpenHashSet>()
    private val pending = ctx.event("pending", Column.serializer())

    init {
        ctx.globalState("delay", Int.serializer(), delay)
        ctx.listen<PlayerMoveEvent> { event ->
            val player = event.player
            if (!event.changedBlock || !player.playing) return@listen
            val from = BlockPos.containing(event.from)
            val level = player.level()
            val column = Column(level.dimension().identifier().toString(), from.x, from.z)
            pending.sendAll(column)
            ctx.task(delay) { build(level, from.x, from.z) }
        }
        ctx.listen<BlockBreakEvent> { if (isWall(it.player.level(), it.pos)) it.cancelled = true }
        ctx.listen<BlockMiningEvent> { if (isWall(it.player.level(), it.pos)) it.progress = 0f }
        ctx.listen<FluidSpreadEvent> { if (isWall(it.level, it.pos)) it.cancelled = true }
    }

    private fun isWall(level: Level, pos: BlockPos) = walls[level.dimension()]?.contains(pos.asLong()) == true

    private fun build(level: ServerLevel, x: Int, z: Int) {
        val set = walls.getOrPut(level.dimension()) { LongOpenHashSet() }
        val pos = BlockPos.MutableBlockPos()
        for (y in level.minY + 1..level.maxY) {
            pos.set(x, y, z)
            if (level.getBlockState(pos).`is`(Blocks.BEDROCK)) continue
            set.add(pos.asLong())
            level.setBlockAndUpdate(pos, material)
        }
    }
}
