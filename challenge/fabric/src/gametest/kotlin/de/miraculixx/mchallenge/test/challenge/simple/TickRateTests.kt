@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.simple

import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import de.miraculixx.mutils.fabric.event.ClientRules

object TickRateTests : ChallengeTestGroup(Challenges.TICK_RATE) {
    override fun client(test: ChallengeTestContext) {
        fun rate() = test.server.computeOnServer<Float, Exception> { it.tickRateManager().tickrate() }
        test.start(Challenges.TICK_RATE, "ticks.min" to 40, "ticks.max" to 40, "timings.min" to 1, "timings.max" to 1)
        test.waitForCue("TICK_RATE.speed", Cue.NEWS, 200)
        test.server.waitFor({ it.tickRateManager().tickrate() == 40f }, 200)
        test.context.waitTicks(10)
        test.context.takeScreenshot("tick-rate")
        check(test.context.computeOnClient<Boolean, Exception> { ClientRules.fasterTicks }, "client does not follow a faster tick rate")
        checkEquals(25f, test.context.computeOnClient<Float, Exception> { it.level!!.tickRateManager().millisecondsPerTick() }, "client tick length")
        test.server.runCommand("challenge pause")
        checkEquals(20f, rate(), "rate while paused")
        test.server.runCommand("challenge resume")
        checkEquals(40f, rate(), "rate after resume")
        test.stop()
        checkEquals(20f, rate(), "rate after stop")
        check(!test.context.computeOnClient<Boolean, Exception> { ClientRules.fasterTicks }, "client rule after stop")
    }
}
