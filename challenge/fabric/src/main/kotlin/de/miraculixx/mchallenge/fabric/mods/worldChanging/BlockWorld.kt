package de.miraculixx.mchallenge.fabric.mods.worldChanging

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.WorldRule
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mutils.fabric.event.FireSpreadEvent
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.LiquidBlock
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.chunk.ChunkAccess
import kotlin.random.Random

/**
 * Every chunk is replaced with one random block, fire spread off & BE stays
 */
class BlockWorld(ctx: ChallengeContext) : FabricChallenge(ctx), WorldRule {
    private val seed = Random.nextLong()
    private val blocks = ItemPools.fullBlocks.map { it.defaultBlockState() }

    init {
        ctx.listen<FireSpreadEvent> { event -> if (ctx.session.worlds.isChallengeWorld(event.level)) event.cancelled = true }
    }

    override fun start(): Boolean {
        ctx.session.worlds.add(ctx.challenge, this)
        return true
    }

    override fun finish(chunk: ChunkAccess) {
        val pos = chunk.pos
        val block = blocks[Random(seed xor pos.pack()).nextInt(blocks.size)]
        chunk.sections.forEach { section ->
            if (section.hasOnlyAir()) return@forEach
            for (y in 0..15) for (z in 0..15) for (x in 0..15) {
                if (keep(section.getBlockState(x, y, z))) continue
                section.setBlockState(x, y, z, block, false)
            }
        }
    }

    private fun keep(state: BlockState) = state.isAir || state.block is LiquidBlock || !state.fluidState.isEmpty || state.hasBlockEntity() || state.`is`(Blocks.BEDROCK) ||
        state.`is`(Blocks.END_PORTAL_FRAME) || state.`is`(Blocks.END_PORTAL)
}
