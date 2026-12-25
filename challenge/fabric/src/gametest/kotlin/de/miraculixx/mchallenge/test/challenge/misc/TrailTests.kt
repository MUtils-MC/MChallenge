@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.misc

import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mutils.fabric.client.render.WorldMarks
import net.minecraft.world.level.block.Blocks

/** Trails that only the players see: Tron lines and the snake. The world below stays */
object TrailTests : ChallengeTestGroup(Challenges.TRON, Challenges.SNAKE) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 68)
        tron(test, arena)
        snake(test, arena)
    }

    private fun tron(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.TRON)
        arena.walk(1.0, 0.0, 3)
        test.context.waitFor({ WorldMarks.marks().size >= 2 }, 40)
        test.context.takeScreenshot("tron")
        check(test.server.computeOnServer<Boolean, Exception> { it.overworld().getBlockState(arena.at(1, -1, 0)).`is`(Blocks.STONE) }, "world block changed")
        arena.walk(-1.0, 0.0, 2)
        test.waitForMessage("stepped into a line")
        test.waitForRespawn()
        test.stop()
        check(WorldMarks.marks().isEmpty(), "trail stays after stop")
        arena.heal()
    }

    private fun snake(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.SNAKE, "speed" to 10)
        test.context.waitFor({ WorldMarks.marks().size >= 3 }, 40)
        test.context.takeScreenshot("snake")
        test.waitForMessage("left their snake")
        test.waitForRespawn()
        test.stop()
        check(WorldMarks.marks().isEmpty(), "snake stays after stop")
        arena.heal()
    }
}
