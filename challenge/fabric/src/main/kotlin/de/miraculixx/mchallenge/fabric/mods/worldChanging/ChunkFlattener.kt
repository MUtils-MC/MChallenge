package de.miraculixx.mchallenge.fabric.mods.worldChanging

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.utils.PICKAXE
import de.miraculixx.mchallenge.fabric.utils.breakNaturally
import de.miraculixx.mcommons.text.msg
import net.minecraft.core.BlockPos
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.LiquidBlock
import net.minecraft.world.level.levelgen.Heightmap

/** Every few seconds the top block of each column in the chunk of every player disappears. The display counts down to the next time */
class ChunkFlattener(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val delay = ctx.int("delay")
    private val drop = ctx.bool("shouldBreak")
    private var remaining = delay
    private val display = ctx.display("next", "iron_trapdoor")

    init {
        ctx.task(20, 20) {
            if (--remaining <= 0) flatten()
            update()
        }
    }

    override fun start(): Boolean {
        update()
        return true
    }

    private fun update() = display.update(remaining / delay.toFloat(), remaining) { it.msg("items.ch.CHUNK_FLATTENER.n") }

    private fun flatten() {
        remaining = delay
        val players = ctx.playing
        players.forEach { display.cue(it, Cue.LOSS) }
        players.map { it.level() to it.chunkPosition() }.distinct().forEach { (level, chunk) ->
            for (x in chunk.minBlockX..chunk.maxBlockX) for (z in chunk.minBlockZ..chunk.maxBlockZ) {
                var pos = BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z)
                if (pos.y <= level.minY + 1) continue
                if (!drop) {
                    level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())
                    continue
                }
                // Fluids do not drop anything, so the block below them breaks
                while (pos.y > level.minY + 1 && level.getBlockState(pos).block is LiquidBlock) pos = pos.below()
                level.breakNaturally(pos, PICKAXE)
            }
        }
    }
}
