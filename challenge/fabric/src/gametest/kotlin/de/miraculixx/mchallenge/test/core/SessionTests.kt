package de.miraculixx.mchallenge.test.core

import de.miraculixx.mchallenge.test.*
import de.miraculixx.challenge.api.modules.challenges.ChallengeStatus
import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenges
import de.miraculixx.mchallenge.fabric.display.DisplayData
import de.miraculixx.mchallenge.fabric.display.Urgency
import de.miraculixx.mchallenge.fabric.login.ServerLogin
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.modules.challenges.flatten
import de.miraculixx.mchallenge.utils.config.configFolder
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mutils.fabric.ServerScope
import de.miraculixx.mutils.fabric.event.PlayerRespawnEvent
import net.fabricmc.fabric.api.gametest.v1.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.server.level.ServerPlayer
import java.io.File

class SessionTests {
    private fun run(helper: GameTestHelper, command: String) =
        helper.level.server.commands.performPrefixedCommand(helper.level.server.createCommandSourceStack(helper.level), command)

    @GameTest
    fun urgency(helper: GameTestHelper) {
        fun of(seconds: Int?, total: Int, progress: Float = (seconds ?: 0) / total.toFloat()) = DisplayData("t", cmp("t"), progress, null, seconds).urgency
        checkEquals(Urgency.CALM, of(300, 600), "half of the time left")
        checkEquals(Urgency.WARN, of(150, 600), "a quarter left")
        checkEquals(Urgency.CRITICAL, of(10, 600), "ten seconds left")
        checkEquals(Urgency.CALM, of(10, 15), "short countdown")
        checkEquals(Urgency.CRITICAL, of(5, 15), "end of a short countdown")
        checkEquals(Urgency.CRITICAL, of(0, 600), "time is up")
        checkEquals(Urgency.CALM, of(null, 1, 0f), "no countdown")
        helper.succeed()
    }

    @GameTest(maxTicks = 400)
    fun lifecycle(helper: GameTestHelper) {
        val session = ChallengeSession.of(helper.level.server)!!
        val player = helper.player()
        lateinit var other: ServerPlayer
        run(helper, "challenge start")
        checkEquals(ChallengeStatus.STOPPED, session.status, "start without an active challenge")

        run(helper, "challenge manage enable HP_DRAIN")
        run(helper, "challenge manage set HP_DRAIN interval 15")
        run(helper, "challenge manage set HP_DRAIN percentage 999")
        val values = session.data(Challenges.HP_DRAIN).settings.flatten()
        checkEquals(50, values["percentage"]?.getValue(), "invalid value")
        values["interval"]!!.toInt()!!.setValue(1)

        run(helper, "ch start")
        checkEquals(listOf(Challenges.HP_DRAIN), session.running, "running")
        helper.startSequence()
            .thenExecuteAfter(25) { checkEquals(10f, player.maxHealth, "after the first drain") }
            .thenExecute { run(helper, "challenge pause") }
            .thenExecuteAfter(50) { checkEquals(10f, player.maxHealth, "while paused") }
            .thenExecute {
                val uuid = player.uuid
                helper.remove(player)
                val again = helper.player("again", uuid)
                checkEquals(10f, again.maxHealth, "after rejoin while paused")
                helper.remove(again)
                run(helper, "challenge resume")
            }
            .thenExecute {
                other = helper.player("other")
                checkEquals(20f, other.maxHealth, "new player")
            }
            .thenExecuteAfter(130) { checkEquals(1f, other.maxHealth, "minimum") }
            .thenExecute {
                run(helper, "challenge stop")
                checkEquals(20f, other.maxHealth, "after stop")
                checkEquals(ChallengeStatus.STOPPED, session.status, "status")
                checkEquals(false, ServerScope.of(helper.level.server)!!.events.has<PlayerRespawnEvent>(), "listeners left over")

                session.save()
                val saved = File(configFolder, "settings.json").readText()
                check("HP_DRAIN" in saved && "FLY" !in saved, "only changed settings are saved: $saved")
                session.reset(Challenges.HP_DRAIN)
                session.data(Challenges.HP_DRAIN).active = false
                helper.remove(other)
            }
            .thenSucceed()
    }

    @GameTest
    fun everyChallengeHasTests(helper: GameTestHelper) {
        val missing = FabricChallenges.available.filter { challenge -> ChallengeTestGroups.all.none { challenge in it.challenges } }
        checkEquals(emptyList(), missing, "challenges without a test group in ChallengeTestGroups")
        helper.succeed()
    }

    @GameTest
    fun teams(helper: GameTestHelper) {
        val session = ChallengeSession.of(helper.level.server)!!
        val player = helper.player("teamer")
        val team = session.teams.createTeam("Reds", player.uuid)!!
        val scoreboard = helper.level.server.scoreboard
        checkEquals(team.color, scoreboard.getPlayersTeam("teamer")?.color?.get()?.serializedName, "color")
        session.teams.leaveTeam(player.uuid)
        checkEquals(null, scoreboard.getPlayerTeam("mch_Reds"), "empty team")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun premiumNeedsAnAccount(helper: GameTestHelper) {
        ServerLogin.devPremium = false
        checkEquals(false, ChallengeSession.of(helper.level.server)!!.login.premium, "premium")
        helper.succeed()
    }
}
