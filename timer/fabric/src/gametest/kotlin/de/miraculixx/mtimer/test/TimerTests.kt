package de.miraculixx.mtimer.test

import com.mojang.serialization.JsonOps
import de.miraculixx.mtimer.data.TimerPresets
import de.miraculixx.mtimer.fabric.*
import de.miraculixx.mutils.fabric.ServerScope
import de.miraculixx.mutils.fabric.event.ChallengeStatusEvent
import de.miraculixx.mutils.fabric.event.TimerStatusEvent
import net.fabricmc.fabric.api.gametest.v1.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.level.GameType
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** All tests share the one global timer of the test server, so the timer runs in one test after the other */
class TimerTests {
    @GameTest
    fun parse(helper: GameTestHelper) {
        checkEquals(90.seconds, parseTime("90"), "seconds")
        checkEquals(90.minutes, parseTime("1:30:00"), "clock")
        checkEquals(90.seconds, parseTime("1:30"), "minutes and seconds")
        checkEquals(90.minutes, parseTime("1h 30m"), "letters")
        checkEquals(5.minutes + 3.seconds, parseTime("5m3s"), "letters without space")
        checkEquals(-5.minutes, parseTime("-5m"), "negative")
        checkEquals(null, parseTime("soon"), "text")
        checkEquals(null, parseTime("1:2:3:4"), "too many parts")
        helper.succeed()
    }

    @GameTest
    fun save(helper: GameTestHelper) {
        val save = TimerSave()
        save.global.apply {
            time = 2.hours
            countUp = false
            designId = TimerPresets.GALAXY.uuid
        }
        val player = java.util.UUID.randomUUID()
        save.personal[player] = FabricTimer(player).apply {
            time = 5.seconds
            visible = false
        }
        val json = TimerSave.CODEC.encodeStart(JsonOps.INSTANCE, save).orThrow
        val loaded = TimerSave.CODEC.parse(JsonOps.INSTANCE, json).orThrow
        checkEquals(2.hours, loaded.global.time, "global time")
        checkEquals(false, loaded.global.countUp, "direction")
        checkEquals(TimerPresets.GALAXY.uuid, loaded.global.designId, "design")
        checkEquals(5.seconds, loaded.personal[player]?.time, "personal time")
        checkEquals(false, loaded.personal[player]?.visible, "personal visibility")
        val broken = TimerSave.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonPrimitive("not json")).orThrow
        checkEquals(Duration.ZERO, broken.global.time, "broken data starts empty")
        helper.succeed()
    }

    @GameTest(maxTicks = 600)
    fun timer(helper: GameTestHelper) {
        val server = helper.level.server
        val session = TimerSession.of(server)!!
        val global = session.global
        val scope = ServerScope.of(server)!!
        val statuses = ArrayList<Boolean>()
        val listener = scope.events.listen<TimerStatusEvent> { statuses += it.running }
        val player = helper.player()
        lateinit var other: net.minecraft.server.level.ServerPlayer
        lateinit var own: FabricTimer
        helper.run("timer reset")
        helper.run("timer direction up")
        helper.run("timer rule freezeWorld false")
        helper.run("timer goal playerDeath false")

        helper.startSequence()
            .thenExecute {
                helper.run("timer start")
                checkEquals(true, global.running, "started")
                checkEquals(listOf(true), statuses, "status event")
            }
            .thenExecuteAfter(20) {
                checkEquals(1.seconds, global.time, "one second later")
                helper.run("timer pause")
                checkEquals(false, global.running, "paused")
            }
            .thenExecuteAfter(10) {
                checkEquals(1.seconds, global.time, "time stands while paused")
                // Paper could set negative times and showed them
                helper.run("timer time add -5m")
                checkEquals(Duration.ZERO, global.time, "never below 0")
                helper.run("timer time set 1s")
                helper.run("timer direction down")
                helper.run("timer start")
            }
            .thenExecuteAfter(25) {
                checkEquals(Duration.ZERO, global.time, "countdown stops at 0")
                checkEquals(false, global.running, "countdown pauses at 0")
                helper.run("timer start")
                checkEquals(false, global.running, "countdown without time does not start")
            }
            .thenExecute {
                // The world stands still while the timer pauses, only if the timer froze it
                helper.run("timer rule freezeWorld true")
                checkEquals(true, server.tickRateManager().isFrozen, "frozen while paused")
                helper.run("timer direction up")
                helper.run("timer start")
                checkEquals(false, server.tickRateManager().isFrozen, "running")
                helper.run("timer pause")
                helper.run("timer rule freezeWorld false")
                checkEquals(false, server.tickRateManager().isFrozen, "rule off")
            }
            .thenExecute {
                // A death ends the run, the player watches from the place of death
                helper.run("timer goal playerDeath true")
                helper.run("timer rule specOnDeath true")
                helper.run("timer start")
                player.kill(helper.level)
                checkEquals(false, global.running, "death goal paused the timer")
                val again = server.playerList.respawn(player, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED)
                checkEquals(GameType.SPECTATOR, again.gameMode(), "spectator after death")
                helper.remove(again)
                helper.run("timer goal playerDeath false")
            }
            .thenExecute {
                // Personal timers only count while their player is online
                other = helper.player()
                own = session.personal(other.uuid)
                checkEquals(false, own.visible, "personal timers start hidden")
                session.change(own) { visible = true }
                session.start(own)
                checkEquals(own, session.shown(other), "own timer shown while the global one is paused")
                helper.run("timer start")
                checkEquals(global, session.shown(other), "running global timer wins")
                helper.run("timer pause")
                helper.remove(other)
            }
            .thenExecuteAfter(1) { checkEquals(false, own.running, "paused when the player left") }
            .thenExecute {
                // MChallenge and the timer start and stop each other, without going back and forth
                statuses.clear()
                scope.events.call(ChallengeStatusEvent(true))
                checkEquals(true, global.running, "challenges started the timer")
                scope.events.call(ChallengeStatusEvent(false))
                checkEquals(false, global.running, "challenges paused the timer")
                checkEquals(listOf(true, false), statuses, "one event each")
            }
            .thenExecute {
                listener.unregister()
                helper.run("timer reset")
                helper.succeed()
            }
    }
}
