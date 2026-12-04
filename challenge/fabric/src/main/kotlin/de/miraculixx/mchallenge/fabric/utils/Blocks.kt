package de.miraculixx.mchallenge.fabric.utils

import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.Vec3

val PICKAXE: ItemStack get() = ItemStack(Items.DIAMOND_PICKAXE)

/** Every position of the chunk, from the bottom to the top */
fun ServerLevel.positions(chunk: ChunkPos): Sequence<BlockPos> = sequence {
    val pos = BlockPos.MutableBlockPos()
    for (y in minY..maxY) for (x in chunk.minBlockX..chunk.maxBlockX) for (z in chunk.minBlockZ..chunk.maxBlockZ) yield(pos.set(x, y, z))
}

fun ServerLevel.dropsOf(pos: BlockPos, state: BlockState, tool: ItemStack, entity: Entity? = null): List<ItemStack> =
    Block.getDrops(state, this, pos, getBlockEntity(pos), entity, tool)

/** Drops like a player with [tool] */
fun ServerLevel.breakNaturally(pos: BlockPos, tool: ItemStack, flags: Int = Block.UPDATE_ALL) {
    val state = getBlockState(pos)
    if (state.isAir) return
    Block.dropResources(state, this, pos, getBlockEntity(pos), null, tool)
    setBlock(pos, state.fluidState.createLegacyBlock(), flags)
}

/** Without neighbor updates, for many blocks at once */
fun ServerLevel.clear(pos: BlockPos) = setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS)

/** Adds up drops, so they can be dropped as few full stacks */
class DropBundle {
    private val counts = LinkedHashMap<Item, Int>()

    fun add(stacks: List<ItemStack>) = stacks.filterNot { it.isEmpty }.forEach { counts.merge(it.item, it.count, Int::plus) }

    fun drop(level: ServerLevel, at: Vec3) = counts.forEach { (item, total) ->
        val max = item.defaultMaxStackSize.coerceAtLeast(1)
        var left = total
        while (left > 0) {
            val amount = minOf(max, left)
            level.addFreshEntity(ItemEntity(level, at.x, at.y, at.z, ItemStack(item, amount)))
            left -= amount
        }
    }
}
