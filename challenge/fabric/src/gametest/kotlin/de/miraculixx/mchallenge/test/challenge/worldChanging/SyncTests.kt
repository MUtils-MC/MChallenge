@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.worldChanging

import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals

/** Changes for the whole world: a border per player, blocks in every chunk */
object SyncTests : ChallengeTestGroup(Challenges.BORDER, Challenges.CHUNK_SYNC) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 92)
        border(test, arena)
        chunkSync(test, arena)
    }

    private fun border(test: ChallengeTestContext, arena: Arena) {
        val real = test.server.computeOnServer<Double, Exception> { it.overworld().worldBorder.size }
        test.start(Challenges.BORDER, "radius.start" to 5.0, "mode" to "TIMED", "extra" to 0)
        test.context.waitFor({ client -> client.level!!.worldBorder.size == 10.0 }, 40)
        test.context.takeScreenshot("border")
        checkEquals(real, test.server.computeOnServer<Double, Exception> { it.overworld().worldBorder.size }, "server border")
        arena.tp(arena.at(10, 0, 0))
        test.server.waitFor({ it.playerList.players.first().health < 20f }, 60)
        test.stop()
        test.context.waitFor({ client -> client.level!!.worldBorder.size == real }, 40)
        arena.tp(arena.center)
        arena.heal()
    }

    private fun chunkSync(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.CHUNK_SYNC)
        val pos = arena.at(0, -1, 2)
        test.player { it.gameMode.destroyBlock(pos) }
        test.context.waitTicks(5)
        check(test.player { it.level().getBlockState(pos.offset(16, 0, 0)).isAir }, "broken block not synced to the next chunk")
        test.stop()
        arena.heal()
    }
}
