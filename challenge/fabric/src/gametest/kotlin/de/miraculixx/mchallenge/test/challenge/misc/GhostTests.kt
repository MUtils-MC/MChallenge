@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.misc

import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import de.miraculixx.mutils.fabric.client.render.HiddenBlocks
import de.miraculixx.mutils.fabric.world.PassableBlocks
import net.minecraft.core.BlockPos

/** Sneak and right click a wall, walk through it without the block overlay, swap hands and it is solid again */
object GhostTests : ChallengeTestGroup(Challenges.GHOST) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 140)
        val c = arena.center
        test.server.runCommand("fill ${c.x + 2} ${c.y} ${c.z - 2} ${c.x + 2} ${c.y + 2} ${c.z + 2} oak_planks")
        arena.tp(c, -90f, 10f)
        test.start(Challenges.GHOST, "radius" to 7, "glide" to true)
        val wall = BlockPos(c.x + 2, c.y, c.z)
        fun passable() = test.player { PassableBlocks.passable(it, wall, it.level().getBlockState(wall)) }

        test.context.input.holdKey { it.keyShift }
        test.context.waitTicks(3)
        test.context.input.pressKey { it.keyUse }
        test.context.waitTicks(3)
        test.context.input.releaseKey { it.keyShift }
        test.context.waitTicks(5)
        check(passable(), "the wall is not passable on the server")
        check(test.context.computeOnClient<Boolean, Exception> { HiddenBlocks.isHidden(it.level!!.getBlockState(wall), wall.x, wall.y, wall.z) }, "the wall is not hidden for the ghost look")
        test.context.waitTicks(30)
        test.context.takeScreenshot("ghost")

        arena.walk(0.5, 0.0, 4)
        test.context.waitTicks(5)
        check(test.context.computeOnClient<Boolean, Exception> { it.gameRenderer.gameRenderState().levelRenderState.playerRenderState.blockOverlay == null },
            "inside the wall the screen shows the block overlay")
        test.context.takeScreenshot("ghost_inside")
        arena.walk(0.5, 0.0, 6)
        test.context.waitTicks(5)
        val (x, y) = test.player { it.x to it.blockY }
        check(x > wall.x + 1, "the player did not get through the wall: x $x")
        checkEquals(c.y, y, "floor of stone stays solid")

        test.context.input.pressKey { it.keySwapOffhand }
        test.context.waitTicks(5)
        check(!passable(), "the wall is still passable after swapping hands")
        test.stop()
        arena.heal()
    }
}
