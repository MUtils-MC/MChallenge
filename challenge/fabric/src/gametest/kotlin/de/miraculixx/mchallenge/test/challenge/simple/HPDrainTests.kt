@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.simple

import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.client.display.HudSound
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.CueData
import de.miraculixx.mchallenge.fabric.display.Display
import de.miraculixx.mchallenge.fabric.display.DisplayData
import de.miraculixx.mchallenge.fabric.display.Urgency
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import de.miraculixx.mcommons.text.cmp

/** Health Drainer is the example display, so this also covers every state of a display */
object HPDrainTests : ChallengeTestGroup(Challenges.HP_DRAIN) {
    override fun client(test: ChallengeTestContext) {
        val context = test.context
        val server = test.server
        context.runOnClient<Exception> { client -> HudSound.entries.forEach { check(client.soundManager.getSoundEvent(it.id) != null, "sound ${it.id} is missing") } }
        fun waitFor(timeout: Int, condition: (DisplayData) -> Boolean) = context.waitFor({ ClientDisplays.shown.firstOrNull()?.let(condition) == true }, timeout)

        test.start(Challenges.HP_DRAIN, "interval" to 30)
        waitFor(800) { it.urgency == Urgency.CRITICAL }
        context.takeScreenshot("hud-critical")
        server.runCommand("challenge pause")
        waitFor(40) { it.paused }
        context.waitTicks(5)
        context.takeScreenshot("hud-paused")
        server.runCommand("challenge resume")
        waitFor(40) { !it.paused }
        server.runCommand("bossbar add test \"Boss\"")
        server.runCommand("bossbar set test players @a")
        waitFor(300) { it.seconds!! <= 2 }
        context.takeScreenshot("hud-last")
        context.waitFor({ ClientDisplays.lastCue != null }, 100)
        listOf(1, 1, 2, 4, 8, 20).forEachIndexed { i, ticks ->
            context.waitTicks(ticks)
            context.takeScreenshot("hud-cue-$i")
        }
        checkEquals(CueData("HP_DRAIN.next", Cue.HURT, "-5.0"), ClientDisplays.lastCue, "cue")
        checkEquals(10f, context.computeOnClient<Float, Exception> { it.player!!.maxHealth }, "max health")
        checkEquals(0, test.messages.count { "Current Health" in it }, "chat about health")
        checkEquals(1, test.messages.count { "Next health draining" in it }, "chat about the next drain")
        check(ClientDisplays.shown.first().urgency == Urgency.CALM, "still urgent after the drain")
        var second: Display? = null
        test.session { session -> second = session.displays.create("test", "CLOCK").also { it.update(0.2f, 150) { cmp("Second challenge") } } }
        context.waitFor { ClientDisplays.shown.any { it.urgency == Urgency.WARN } }
        context.waitTicks(10)
        context.takeScreenshot("hud-two")
        test.session { second!!.remove() }
        context.waitFor { ClientDisplays.shown.size == 1 }
        server.runCommand("bossbar remove test")
        test.stop()

        test.start(Challenges.HP_DRAIN, "interval" to 2, "percentage" to 90)
        waitFor(200) { it.note != null }
        context.waitTicks(5)
        context.takeScreenshot("hud-done-0")
        context.waitTicks(60)
        context.takeScreenshot("hud-done-1")
        checkEquals(CueData("HP_DRAIN.next", Cue.HURT, "-0.5"), ClientDisplays.lastCue, "no drain after the minimum")
        checkEquals(1f, context.computeOnClient<Float, Exception> { it.player!!.maxHealth }, "minimum health")
        checkEquals(null, ClientDisplays.shown.first().seconds, "time after the minimum")
        test.stop()
    }
}
