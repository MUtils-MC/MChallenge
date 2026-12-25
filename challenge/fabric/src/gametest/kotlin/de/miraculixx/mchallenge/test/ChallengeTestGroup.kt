@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test

import de.miraculixx.challenge.api.modules.challenges.ChallengeStatus
import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenges
import de.miraculixx.mchallenge.fabric.client.ClientChallenges
import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.modules.challenges.flatten
import de.miraculixx.mchallenge.modules.challenges.setText
import de.miraculixx.mchallenge.test.challenge.force.HuntTests
import de.miraculixx.mchallenge.test.challenge.force.ItemDecayTests
import de.miraculixx.mchallenge.test.challenge.misc.LifeTests
import de.miraculixx.mchallenge.test.challenge.misc.MovementTests
import de.miraculixx.mchallenge.test.challenge.misc.TrailTests
import de.miraculixx.mchallenge.test.challenge.multiplayer.CollectTests
import de.miraculixx.mchallenge.test.challenge.multiplayer.SharedTests
import de.miraculixx.mchallenge.test.challenge.randomizer.DropTests
import de.miraculixx.mchallenge.test.challenge.simple.LimitTests
import de.miraculixx.mchallenge.test.challenge.worldChanging.SyncTests
import de.miraculixx.mchallenge.test.challenge.misc.FallingTests
import de.miraculixx.mchallenge.test.challenge.misc.TimerTests
import de.miraculixx.mchallenge.test.challenge.multiplayer.MinuteBattleTests
import de.miraculixx.mchallenge.test.challenge.multiplayer.MultiplayerTests
import de.miraculixx.mchallenge.test.challenge.randomizer.RandomizerTests
import de.miraculixx.mchallenge.test.challenge.simple.DamageRuleTests
import de.miraculixx.mchallenge.test.challenge.simple.HPDrainTests
import de.miraculixx.mchallenge.test.challenge.simple.NearbyTests
import de.miraculixx.mchallenge.test.challenge.simple.TickRateTests
import de.miraculixx.mchallenge.test.challenge.worldChanging.ChunkTests
import de.miraculixx.mchallenge.test.challenge.worldChanging.NewWorldTests
import de.miraculixx.mchallenge.test.challenge.worldChanging.DimSwapTests
import de.miraculixx.mchallenge.test.challenge.misc.MLGTests
import de.miraculixx.mchallenge.test.challenge.misc.GravityTests
import de.miraculixx.mchallenge.test.challenge.misc.GhostTests
import de.miraculixx.mchallenge.test.challenge.multiplayer.BlockAsyncTests
import de.miraculixx.mchallenge.test.challenge.randomizer.ChunkRandomizerTests
import de.miraculixx.mchallenge.test.challenge.worldChanging.WorldChangingTests
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.server.level.ServerPlayer

/** Every group, a challenge without one fails the core tests */
object ChallengeTestGroups {
    val all = listOf(
        HPDrainTests, DamageRuleTests, NearbyTests, TickRateTests, MultiplayerTests, RandomizerTests,
        HuntTests, TimerTests, FallingTests, ChunkTests, WorldChangingTests, LimitTests, ItemDecayTests, LifeTests, TrailTests, MovementTests,
        CollectTests, SharedTests, DropTests, SyncTests, NewWorldTests, MLGTests, DimSwapTests, ChunkRandomizerTests, GravityTests, GhostTests, BlockAsyncTests, MinuteBattleTests
    )
    val selected get() = all.filter { it.selected }
}

/**
 * The tests of similar challenges, in `challenge/<category>` like the challenges. Add new ones to [ChallengeTestGroups].
 * `-Pchallenge=LOW_VISION` runs only the groups of the named challenges (comma separated) and skips the core client tests.
 * `-Pcore` skips all groups.
 */
abstract class ChallengeTestGroup(vararg challenges: Challenges) {
    val challenges = challenges.toSet()
    val selected get() = TestSelection.runs(this)

    /** Runs in a singleplayer world with premium. Nothing runs before, and [ChallengeTestContext.stop] puts everything back */
    open fun client(test: ChallengeTestContext) = Unit

    /** Wrap each server game test of the group in this, so a selection of other challenges skips it */
    fun server(helper: GameTestHelper, body: () -> Unit) = if (selected) body() else helper.succeed()
}

object TestSelection {
    private val names = System.getProperty("mchallenge.test").orEmpty().split(',').map { it.trim().uppercase() }.filter { it.isNotEmpty() }
    private val coreOnly = System.getProperty("mchallenge.test.core").toBoolean()

    /** Login, menu and packet tests, skipped when only some challenges are selected */
    val core get() = names.isEmpty()

    fun runs(group: ChallengeTestGroup) = !coreOnly && (names.isEmpty() || group.challenges.any { it.name in names })

    /** A typo must not end in a green run that tested nothing */
    fun validate() = names.forEach { name ->
        check(!coreOnly) { "-Pcore and -Pchallenge can not be combined" }
        val challenge = Challenges.entries.firstOrNull { it.name == name } ?: error("-Pchallenge: unknown challenge $name")
        check(ChallengeTestGroups.all.any { challenge in it.challenges }) { "-Pchallenge: $name has no test group" }
    }
}

class ChallengeTestContext(val context: ClientGameTestContext, val server: TestServerContext, val messages: List<String>) {
    fun <T> session(action: (ChallengeSession) -> T): T = server.computeOnServer<T, Exception> { action(ChallengeSession.of(it)!!) }

    /** Turns the challenge on. Values may be below the limits of the menu, to keep tests short */
    fun configure(challenge: Challenges, vararg values: Pair<String, Any>) = session { session ->
        val data = session.data(challenge)
        data.active = true
        val settings = data.settings.flatten()
        values.forEach { (key, value) ->
            val setting = settings[key] ?: error("$challenge has no setting $key")
            when (value) {
                is Int -> setting.toInt()!!.setValue(value)
                is Double -> setting.toDouble()!!.setValue(value)
                is Boolean -> setting.toBool()!!.setValue(value)
                else -> setting.setText(value.toString())
            }
        }
    }

    fun start(challenge: Challenges, vararg values: Pair<String, Any>) {
        configure(challenge, *values)
        server.runCommand("challenge start")
        check(session { it.status } == ChallengeStatus.RUNNING, "$challenge did not start, enabled: ${session { s -> FabricChallenges.available.filter { s.data(it).active } }}")
    }

    /** Stops, turns every challenge off and resets its settings */
    fun stop() {
        server.runCommand("challenge stop")
        session { session ->
            checkEquals(ChallengeStatus.STOPPED, session.status, "status")
            FabricChallenges.available.forEach {
                session.reset(it)
                session.data(it).active = false
            }
        }
        context.waitFor { ClientChallenges.running.isEmpty() }
    }

    /** The own player on the server, a new object after every respawn */
    fun <T> player(action: (ServerPlayer) -> T): T = server.computeOnServer<T, Exception> { action(it.playerList.players.first()) }

    fun waitForMessage(text: String, timeout: Int = 200) = context.waitFor({ messages.any { text in it } }, timeout)

    /** [ClientDisplays.lastCue] stays from earlier groups, so this also checks the display */
    fun waitForCue(display: String, cue: Cue, timeout: Int = 100) = context.waitFor({ ClientDisplays.lastCue?.let { it.display == display && it.cue == cue } == true }, timeout)

    fun waitForRespawn() = server.waitFor({ it.playerList.players.first().let { p -> p.isAlive && p.connection.hasClientLoaded() } }, 100)

    fun hud(visible: Boolean) = context.runOnClient<Exception> { if (it.gui.hud.isHidden == visible) it.gui.hud.toggle() }
}
