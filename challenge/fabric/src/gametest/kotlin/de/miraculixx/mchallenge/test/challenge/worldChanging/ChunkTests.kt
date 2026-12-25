@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.worldChanging

import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.checkEquals
import net.minecraft.core.BlockPos
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.AABB

/** Challenges that change the whole chunk of a player. Each one gets its own place, they break the terrain below */
object ChunkTests : ChallengeTestGroup(Challenges.CHUNK_FLATTENER, Challenges.CHUNK_BLOCK_BREAK, Challenges.CHUNK_DECAY, Challenges.CHUNK_CLEARER) {
    override fun client(test: ChallengeTestContext) {
        flattener(test, Arena(test, 40))
        blockBreak(test, Arena(test, 44))
        decay(test, Arena(test, 48))
        clearer(test, Arena(test, 52))
    }

    private fun block(test: ChallengeTestContext, pos: BlockPos) = test.server.computeOnServer<net.minecraft.world.level.block.Block, Exception> { it.overworld().getBlockState(pos).block }

    private fun flattener(test: ChallengeTestContext, arena: Arena) {
        val inside = BlockPos(arena.chunk.minBlockX + 2, arena.floor, arena.chunk.minBlockZ + 2)
        val outside = inside.west(4)
        test.start(Challenges.CHUNK_FLATTENER, "delay" to 3)
        test.context.waitFor({ ClientDisplays.shown.any { it.id == "CHUNK_FLATTENER.next" && it.seconds != null } }, 40)
        test.context.waitTicks(6)
        test.context.takeScreenshot("chunk-flattener")
        test.server.waitFor({ it.overworld().getBlockState(inside).isAir }, 100)
        checkEquals(Blocks.STONE, block(test, inside.below()), "block below the top")
        checkEquals(Blocks.STONE, block(test, outside), "block in another chunk")
        test.stop()
    }

    private fun blockBreak(test: ChallengeTestContext, arena: Arena) {
        val spots = (1..5).map { BlockPos(arena.chunk.minBlockX + it * 2, arena.floor + 1, arena.chunk.minBlockZ + 1) }
        test.server.runOnServer<Exception> { s -> spots.forEach { s.overworld().setBlockAndUpdate(it, Blocks.HAY_BLOCK.defaultBlockState()) } }
        test.start(Challenges.CHUNK_BLOCK_BREAK)
        val result = test.player { player ->
            player.gameMode.destroyBlock(spots.first())
            val level = player.level()
            val hay = level.getEntitiesOfClass(ItemEntity::class.java, AABB(spots.first()).inflate(1.0)).filter { it.item.`is`(Items.HAY_BLOCK) }.sumOf { it.item.count }
            spots.all { level.getBlockState(it).isAir } to hay
        }
        checkEquals(true to 5, result, "all hay gone and dropped at the broken block")
        test.stop()
        test.server.runCommand("kill @e[type=item]")
    }

    private fun decay(test: ChallengeTestContext, arena: Arena) {
        fun floor() = test.server.computeOnServer<Int, Exception> { s ->
            var count = 0
            for (x in arena.chunk.minBlockX..arena.chunk.maxBlockX) for (z in arena.chunk.minBlockZ..arena.chunk.maxBlockZ)
                if (!s.overworld().getBlockState(BlockPos(x, arena.floor, z)).isAir) count++
            count
        }
        test.start(Challenges.CHUNK_DECAY, "delay" to 2, "percentage" to 20)
        test.waitForCue("CHUNK_DECAY.next", Cue.LOSS, 80)
        test.server.waitFor({ floor() < 256 }, 60)
        test.stop()
    }

    private fun clearer(test: ChallengeTestContext, arena: Arena) {
        val x0 = arena.chunk.minBlockX
        val z0 = arena.chunk.minBlockZ
        test.server.runCommand("fill $x0 ${arena.floor} $z0 ${x0 + 15} ${arena.floor} ${z0 + 15} white_wool")
        test.start(Challenges.CHUNK_CLEARER, "shouldBreak" to false)
        arena.walk(1.0, 0.0)
        val below = arena.center.east().below()
        test.server.waitFor({ it.overworld().getBlockState(below).`is`(Blocks.GLASS) }, 40)
        checkEquals(Blocks.AIR, block(test, BlockPos(x0 + 1, arena.floor, z0 + 1)), "other wool")
        checkEquals(Blocks.STONE, block(test, BlockPos(x0 + 1, arena.floor - 1, z0 + 1)), "stone below the wool")
        test.stop()
    }
}
