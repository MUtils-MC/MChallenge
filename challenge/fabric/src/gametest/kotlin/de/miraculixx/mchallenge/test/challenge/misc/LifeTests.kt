@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.misc

import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityTypes

/** Challenges where a value runs out and kills: blood, time */
object LifeTests : ChallengeTestGroup(Challenges.VAMPIRE, Challenges.IN_TIME) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 64)
        vampire(test, arena)
        inTime(test, arena)
    }

    private fun vampire(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.VAMPIRE, "startBlood" to 10, "bloodLoose" to 4.0)
        val healed = test.player { player ->
            player.health = 10f
            player.heal(5f)
            player.health
        }
        checkEquals(10f, healed, "health after healing")
        test.context.waitFor({ ClientDisplays.shown.any { it.id == "VAMPIRE.blood" } }, 40)
        test.context.takeScreenshot("vampire")
        test.waitForMessage("ran out of blood")
        test.waitForRespawn()
        test.context.waitFor({ ClientDisplays.shown.any { it.id == "VAMPIRE.blood" && it.progress > 0.0f } }, 60)
        test.stop()
        arena.heal()
    }

    private fun inTime(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.IN_TIME, "pTime" to 3, "eTime" to 100)
        val pig = test.server.computeOnServer<net.minecraft.world.entity.Entity, Exception> {
            EntityTypes.PIG.spawn(it.overworld(), arena.at(0, 0, 3), EntitySpawnReason.COMMAND)!!.apply { isNoAi = true }
        }
        test.context.waitTicks(30)
        test.context.takeScreenshot("in-time")
        check(test.server.computeOnServer<Boolean, Exception> { pig.customName == null }, "players with the mod got a name instead of a label")
        test.waitForMessage("ran out of time")
        test.waitForRespawn()
        test.context.waitFor({ ClientDisplays.shown.any { it.id == "IN_TIME.time" && (it.seconds ?: 0) >= 2 } }, 40)
        test.stop()
        test.server.runOnServer<Exception> { pig.discard() }
        arena.heal()
    }
}
