package de.miraculixx.mchallenge.fabric.mods.worldChanging

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.utils.*
import de.miraculixx.mutils.fabric.event.BlockBrokenEvent
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.phys.Vec3

/** Breaking a block breaks every block of its kind in the chunk. Bundled, all drops land on the broken block */
class ChunkBlockBreak(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val bundle = ctx.bool("bundle")

    init {
        ctx.listen<BlockBrokenEvent> { event ->
            val level = event.player.level()
            val tool = event.player.mainHandItem
            val drops = DropBundle()
            level.positions(ChunkPos.containing(event.pos)).filter { level.getBlockState(it).`is`(event.state.block) }.map { it.immutable() }.toList().forEach { pos ->
                if (!bundle) return@forEach level.breakNaturally(pos, tool, net.minecraft.world.level.block.Block.UPDATE_CLIENTS)
                drops.add(level.dropsOf(pos, level.getBlockState(pos), tool, event.player))
                level.clear(pos)
            }
            drops.drop(level, Vec3.atCenterOf(event.pos))
        }
    }
}
