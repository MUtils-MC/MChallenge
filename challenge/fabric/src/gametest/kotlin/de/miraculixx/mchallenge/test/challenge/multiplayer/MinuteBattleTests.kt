@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.multiplayer

import de.miraculixx.challenge.api.modules.challenges.ChallengeStatus
import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.client.ClientChallenges
import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.client.mods.multiplayer.MinuteBattleClient
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.mods.multiplayer.MinuteBattle
import de.miraculixx.mchallenge.fabric.mods.multiplayer.MinutePrompt
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import de.miraculixx.mchallenge.test.fakePlayer
import de.miraculixx.mcommons.text.plainText
import net.minecraft.client.sounds.SoundEventListener
import net.minecraft.server.level.ServerPlayer
import net.minecraft.stats.Stats
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.phys.Vec3
import java.util.*
import java.util.concurrent.atomic.AtomicInteger

/** Two prompts with a team against single players, then the whole reveal until the challenge stops by itself */
object MinuteBattleTests : ChallengeTestGroup(Challenges.MINUTE_BATTLE) {
    override fun client(test: ChallengeTestContext) {
        scores()
        val arena = Arena(test, 88)
        val broken = test.player { player ->
            MinutePrompt.pick(Int.MAX_VALUE).onEach { it.measure(player) }.flatMap { p -> listOf("en", "de").map { p.text(Locale.of(it)).plainText() } }.filter { it.isBlank() || "minuteBattle" in it }
        }
        checkEquals(emptyList(), broken, "prompts without a text")
        val others = test.server.computeOnServer<List<ServerPlayer>, Exception> { server ->
            (listOf("Mate", "Alex", "Zuri", "Efe", "Ari") + (1..4).map { "Last$it" }).mapIndexed { i, name -> fakePlayer(server.overworld(), Vec3.atBottomCenterOf(arena.at(i - 2, 0, 3)), name) }
        }
        try {
            battle(test, others)
        } finally {
            test.session { session -> session.teams.getTeam("Red")?.let { session.teams.deleteTeam(it) } }
            test.server.runOnServer<Exception> { server -> others.forEach { server.playerList.remove(it) } }
            arena.heal()
        }
    }

    private fun scores() {
        checkEquals(mapOf("a" to 20, "b" to 20, "c" to 10, "d" to 0), MinuteBattle.points(mapOf("a" to 9, "b" to 9, "c" to 1, "d" to 0)), "points with a tie and a zero")
        val results = listOf(mapOf("a" to 5, "b" to 1), mapOf("a" to 1, "b" to 7, "c" to 0), mapOf("c" to 1))
        checkEquals(mapOf("a" to 20, "b" to 20, "c" to 5), MinuteBattle.total(results), "total with a late team")
        val kinds = MinutePrompt("FOOD_KINDS", "", MinutePrompt.Source.FOOD, kinds = true)
        val sum = MinutePrompt("FOOD", "", MinutePrompt.Source.FOOD)
        val tallies = listOf(mapOf("bread" to 3, "apple" to 1), mapOf("bread" to 2))
        checkEquals(2 to 6, kinds.score(tallies) to sum.score(tallies), "kinds and sum of a team")
        checkEquals(10, MinutePrompt.pick(10).size, "prompts for the highest setting")
    }

    private fun battle(test: ChallengeTestContext, others: List<ServerPlayer>) {
        checkEquals(listOf(true, true, false), listOf("DISTANCE", "DAMAGE", "JUMPS").map { key -> MinutePrompt.pick(Int.MAX_VALUE).first { it.key == key }.constant }, "prompts without a pling")
        val (mate, alex, zuri, efe) = others
        fun battle() = ChallengeSession.current!!.instance(Challenges.MINUTE_BATTLE) as MinuteBattle
        fun kill(player: ServerPlayer, amount: Int) = player.awardStat(Stats.ENTITY_KILLED.get(EntityTypes.ZOMBIE), amount)
        fun shown() = (ClientChallenges.running[Challenges.MINUTE_BATTLE.name] as? MinuteBattleClient)?.lines.orEmpty().map { it.row }
        fun rows() = shown().map { Triple(it.rank, it.score, it.points) }

        test.session { session ->
            val team = session.teams.createTeam("Red", session.server.playerList.players.first().uuid)!!
            session.teams.joinTeam(team, mate.uuid)
        }
        test.start(Challenges.MINUTE_BATTLE, "time" to 1, "prompts" to 2)
        test.waitForCue("MINUTE_BATTLE.prompt", Cue.NEWS)
        test.server.runCommand("challenge pause")
        test.session { _ ->
            battle().prompts[0] = MinutePrompt.mob(EntityTypes.ZOMBIE)
            battle().prompts[1] = MinutePrompt.item(Items.TNT)
            kill(alex, 50)
        }
        test.server.runCommand("challenge resume")
        val plings = AtomicInteger()
        // The title of the resume plays a lower one
        val listener = SoundEventListener { sound, _, _, _ -> if (sound.identifier.path == "block.note_block.pling" && sound.pitch == 2f) plings.incrementAndGet() }
        test.context.runOnClient<Exception> { it.soundManager.addListener(listener) }
        test.player { _ ->
            kill(mate, 4)
            kill(alex, 5)
            kill(zuri, 5)
            kill(efe, 1)
        }
        test.context.waitTicks(20)
        checkEquals(0, plings.get(), "plings for the kills of others")
        repeat(2) { round ->
            test.player { kill(it, 1 + round) }
            test.context.waitFor({ plings.get() == round + 1 }, 40)
        }
        test.context.waitTicks(100)
        test.context.takeScreenshot("minute-battle-prompt")
        test.session { battle().timeLeft = 1 }
        test.context.waitFor({ ClientDisplays.shown.any { "2/2" in it.text.toString() } }, 60)
        test.player { player ->
            player.inventory.add(ItemStack(Items.TNT, 10))
            alex.inventory.add(ItemStack(Items.TNT, 20))
            zuri.inventory.add(ItemStack(Items.DIRT, 64))
        }
        test.context.waitTicks(20)
        checkEquals(2, plings.get(), "plings of a prompt that counts at the end")
        test.context.runOnClient<Exception> { it.soundManager.removeListener(listener) }
        test.session { battle().timeLeft = 1 }
        checkEquals(emptyList(), shown(), "scores before the reveal")

        test.context.waitFor({ shown().size == 6 }, 900)
        checkEquals(null, shown().first().score, "score right after the name")
        test.context.waitTicks(3)
        test.context.takeScreenshot("minute-battle-name")
        test.context.waitFor({ shown().first().score != null }, 60)
        test.context.waitTicks(5)
        test.context.takeScreenshot("minute-battle-reveal")
        checkEquals(listOf(Triple(4, 1, 30)) + List(5) { Triple(5, 0, 0) }, rows(), "worst teams of the first prompt")
        test.context.waitFor({ shown().size == 8 }, 400)
        test.context.waitTicks(60)
        test.context.takeScreenshot("minute-battle-suspense")
        test.context.waitFor({ shown().size == 9 && shown().first().score != null }, 400)
        test.context.waitTicks(50)
        test.context.takeScreenshot("minute-battle-winner")
        checkEquals(Triple(1, 7, 45), rows().first(), "team with both members")
        val spots = test.player { player -> (others + player).map { it.position() } }
        val distances = spots.flatMapIndexed { i, spot -> spots.drop(i + 1).map { it.distanceTo(spot) } }
        check(distances.all { it in 1.0..8.0 }, "players do not stand in a circle: $spots")

        test.context.waitFor({ shown().size == 9 && shown().all { it.points == null && it.score != null } }, 1800)
        test.context.waitTicks(80)
        check(test.messages.none { "Final Ranking" in it }, "the chat covers the final ranking")
        test.context.takeScreenshot("minute-battle-final")
        // Zombies: Red 7, Alex and Zuri 5, Efe 1, the others 0. TNT: Alex 20, Red 10, nobody else
        checkEquals(listOf(1 to 85, 1 to 85, 3 to 40, 4 to 30) + List(5) { 5 to 0 }, shown().map { it.rank to it.score }, "final ranking")
        test.server.waitFor({ ChallengeSession.of(it)!!.status == ChallengeStatus.STOPPED }, 400)
        test.waitForMessage("Final Ranking")
        test.stop()
    }
}
