package de.miraculixx.mchallenge.fabric.mods.worldChanging

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.utils.*
import de.miraculixx.mutils.fabric.event.PlayerMoveEvent
import net.minecraft.core.BlockPos
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks

/** Touching a block clears all blocks of its kind in the chunk, or the whole chunk. The block below turns into glass */
class ChunkClearer(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val all = ctx.bool("breakAll")
    private val drop = ctx.bool("shouldBreak")
    private val bundle = ctx.bool("bundle")

    init {
        ctx.listen<PlayerMoveEvent> { event ->
            val player = event.player
            if (!player.playing || !event.changedBlock || !player.onGround()) return@listen
            val level = player.level()
            val below = BlockPos.containing(event.to).below()
            val type = level.getBlockState(below)
            if (type.isAir || type.`is`(Blocks.GLASS) || type.block in KEEP) return@listen
            val drops = DropBundle()
            level.positions(ChunkPos.containing(below)).filter { pos ->
                val state = level.getBlockState(pos)
                !state.isAir && state.block !in KEEP && (all || state.`is`(type.block))
            }.map { it.immutable() }.toList().forEach { pos ->
                when {
                    !drop -> level.clear(pos)
                    bundle -> {
                        drops.add(level.dropsOf(pos, level.getBlockState(pos), PICKAXE))
                        level.clear(pos)
                    }
                    else -> level.breakNaturally(pos, PICKAXE, Block.UPDATE_CLIENTS)
                }
            }
            drops.drop(level, event.to)
            level.setBlockAndUpdate(below, Blocks.GLASS.defaultBlockState())
        }
    }

    private companion object {
        val KEEP = setOf(Blocks.END_PORTAL, Blocks.END_PORTAL_FRAME, Blocks.OBSIDIAN, Blocks.NETHER_PORTAL, Blocks.BEDROCK)
    }
}
