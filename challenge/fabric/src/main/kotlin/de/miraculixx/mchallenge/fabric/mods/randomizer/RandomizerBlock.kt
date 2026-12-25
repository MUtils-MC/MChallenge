package de.miraculixx.mchallenge.fabric.mods.randomizer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mutils.fabric.event.BlockBreakEvent
import de.miraculixx.mutils.fabric.event.BlockBrokenEvent
import de.miraculixx.mutils.fabric.event.BlockDropsEvent
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.item.PrimedTnt
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.Block
import java.util.*

/**
 * Every block drops another item, the same for the same block. Covers breaking, explosions and everything else that drops blocks.
 * Players also get an item for blocks that would drop nothing, like glass or stone without a pickaxe
 */
class RandomizerBlock(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val random = ctx.bool("random")
    private val perPlayer = ctx.bool("perPlayer")
    private val seed = ctx.server.overworld().seed
    private val blocks = BuiltInRegistries.BLOCK.toList()
    private val maps = HashMap<UUID?, Map<Block, Item>>()
    private var breaking: Block? = null
    private var dropped = false

    init {
        ctx.listen<BlockBreakEvent> {
            breaking = it.state.block
            dropped = false
        }
        ctx.listen<BlockDropsEvent> { event ->
            if (event.items.isEmpty()) return@listen
            if (event.state.block == breaking) dropped = true
            val count = event.items.sumOf { it.count }
            val item = item(event.state.block, event.entity)
            event.items.clear()
            event.items.add(ItemStack(item, count.coerceIn(1, item.defaultMaxStackSize)))
        }
        // Also counts drops of the other half of doors and beds, they drop while the player breaks this one
        ctx.listen<BlockBrokenEvent> { event ->
            breaking = null
            if (dropped || event.player.isCreative) return@listen
            Block.popResource(event.player.level(), event.pos, ItemStack(item(event.state.block, event.player)))
        }
    }

    private fun item(block: Block, entity: Entity?) = if (random) ItemPools.survival.random() else map(owner(entity)).getValue(block)

    private fun owner(entity: Entity?): UUID? = if (!perPlayer) null else when (entity) {
        is ServerPlayer -> entity.uuid
        is PrimedTnt -> (entity.owner as? ServerPlayer)?.uuid
        else -> null
    }

    private fun map(owner: UUID?) = maps.getOrPut(owner) { ItemPools.shuffled(blocks, ItemPools.survival, seed + (owner?.mostSignificantBits ?: 0)) }
}
