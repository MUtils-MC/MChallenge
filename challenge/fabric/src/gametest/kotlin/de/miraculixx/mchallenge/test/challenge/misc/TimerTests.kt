@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.misc

import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.display.Urgency
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals

/** Challenges with a timer that punishes the player */
object TimerTests : ChallengeTestGroup(Challenges.AREA_TIMER, Challenges.TRAFFIC_LIGHT) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 30)
        areaTimer(test, arena)
        trafficLight(test, arena)
    }

    private fun areaTimer(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.AREA_TIMER, "time" to 3, "mode" to "HEIGHT")
        test.context.waitFor({ ClientDisplays.shown.any { it.id == "AREA_TIMER.area" && it.seconds != null && it.seconds!! < 3 } }, 60)
        test.context.waitTicks(5)
        test.context.takeScreenshot("area-timer")
        val icon = ClientDisplays.shown.first { it.id == "AREA_TIMER.area" }.icon
        check(icon in setOf("feather", "grass_block", "stone", "deepslate"), "area icon of a height: $icon")
        test.waitForMessage("stayed too long")
        test.waitForRespawn()
        test.stop()
        arena.heal()
    }

    private fun trafficLight(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.TRAFFIC_LIGHT, "green.min" to 1, "green.max" to 1, "yellow.min" to 1, "yellow.max" to 1, "red.min" to 4, "red.max" to 4, "damage" to 4.0)
        fun urgency() = ClientDisplays.shown.firstOrNull { it.id == "TRAFFIC_LIGHT.light" }?.urgency
        checkEquals(20f, test.player { it.health }, "health on green")
        arena.walk(0.5, 0.0, 2)
        checkEquals(20f, test.player { it.health }, "health after walking on green")
        test.context.waitFor({ urgency() == Urgency.CRITICAL }, 80)
        test.context.waitTicks(5)
        test.context.takeScreenshot("traffic-light-red")
        arena.walk(0.5, 0.0, 2)
        test.server.waitFor({ it.playerList.players.first().health == 16f }, 20)
        check(urgency() == Urgency.CRITICAL, "light changed too early")
        test.stop()
        arena.heal()
    }
}
