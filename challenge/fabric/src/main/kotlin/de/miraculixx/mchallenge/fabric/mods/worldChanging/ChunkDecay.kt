package de.miraculixx.mchallenge.fabric.mods.worldChanging

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.utils.PICKAXE
import de.miraculixx.mchallenge.fabric.utils.breakNaturally
import de.miraculixx.mchallenge.fabric.utils.positions
import de.miraculixx.mcommons.text.msg
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block

/** Every few seconds a share of all blocks in the chunk of every player disappears. Flowing fluids do not count. The display counts down to the next time */
class ChunkDecay(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val delay = ctx.int("delay")
    private val percentage = ctx.int("percentage")
    private val drop = ctx.bool("shouldBreak")
    private var remaining = delay
    private val display = ctx.display("next", "oak_leaves")

    init {
        ctx.task(20, 20) {
            if (--remaining <= 0) decay()
            update()
        }
    }

    override fun start(): Boolean {
        update()
        return true
    }

    private fun update() = display.update(remaining / delay.toFloat(), remaining) { it.msg("items.ch.CHUNK_DECAY.n") }

    private fun decay() {
        remaining = delay
        val players = ctx.playing
        players.forEach { display.cue(it, Cue.LOSS, "-$percentage%") }
        players.map { it.level() to it.chunkPosition() }.distinct().forEach { (level, chunk) ->
            val blocks = level.positions(chunk).filter { pos ->
                val state = level.getBlockState(pos)
                !state.isAir && (state.fluidState.isEmpty || state.fluidState.isSource)
            }.map { it.immutable() }.toList()
            // Physics only in the overworld, like on Paper
            val flags = if (level.dimension() == Level.OVERWORLD) Block.UPDATE_ALL else Block.UPDATE_CLIENTS
            blocks.shuffled().take((blocks.size * percentage / 100).coerceAtLeast(1)).forEach { pos ->
                if (drop) level.breakNaturally(pos, PICKAXE, flags) else level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), flags)
            }
        }
    }
}
