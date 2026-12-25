@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.misc

import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mutils.fabric.client.render.WorldMarks
import net.minecraft.world.level.block.Blocks

/** Things that come from above or grow out of the ground, with their marks on the client */
object FallingTests : ChallengeTestGroup(Challenges.ANVIL_CRUSHER, Challenges.BLOCK_WALL) {
    override fun client(test: ChallengeTestContext) {
        anvils(test, Arena(test, 32))
        wall(test, Arena(test, 34))
    }

    private fun marks(test: ChallengeTestContext) = test.context.computeOnClient<List<WorldMarks.Mark>, Exception> { WorldMarks.marks() }

    private fun anvils(test: ChallengeTestContext, arena: Arena) {
        arena.tp(arena.center, 0f, 60f)
        test.start(Challenges.ANVIL_CRUSHER, "delay.startDelay" to 20, "density.startDensity" to 100, "radius" to 2, "height" to 8)
        test.context.waitFor({ WorldMarks.marks().any { it is WorldMarks.Square } }, 60)
        test.context.waitTicks(4)
        test.context.takeScreenshot("anvil-crusher")
        test.waitForMessage("was hit by an anvil")
        test.server.runCommand("challenge stop")
        check(test.server.computeOnServer<Boolean, Exception> { it.overworld().getBlockState(arena.at(1, -1, 0)).isAir }, "the anvil left the floor")
        test.stop()
        test.waitForRespawn()
    }

    private fun wall(test: ChallengeTestContext, arena: Arena) {
        arena.tp(arena.center, 0f, 40f)
        test.start(Challenges.BLOCK_WALL, "material" to "COBWEB", "delay" to 1.5)
        arena.walk(0.0, 1.0)
        test.context.waitFor({ WorldMarks.marks().any { it is WorldMarks.Square && it.texture != null } }, 20)
        arena.walk(0.0, 1.0)
        test.context.runOnClient<Exception> { client -> client.player!!.let { it.yRot = 180f; it.xRot = 20f } }
        test.context.waitTicks(5)
        test.context.takeScreenshot("block-wall-pending")
        val wall = arena.center
        test.server.waitFor({ it.overworld().getBlockState(wall).`is`(Blocks.COBWEB) }, 60)
        val kept = test.player { player ->
            player.gameMode.destroyBlock(wall.above())
            player.level().getBlockState(wall.above()).`is`(Blocks.COBWEB) && player.level().getBlockState(wall.below(5)).`is`(Blocks.COBWEB)
        }
        check(kept, "wall was broken or is not a full column")
        test.context.waitFor({ marks(test).isEmpty() }, 80)
        test.stop()
    }
}
