@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.multiplayer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.mods.multiplayer.HitOrder
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import de.miraculixx.mchallenge.test.fakePlayer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.phys.Vec3

/** Challenges where players share damage or take turns, with a second player on the server */
object MultiplayerTests : ChallengeTestGroup(Challenges.DAMAGE_DUELL, Challenges.HIT_ORDER) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 24)
        val other = test.server.computeOnServer<ServerPlayer, Exception> { fakePlayer(it.overworld(), Vec3.atBottomCenterOf(arena.at(3, 0, 0)), "Other") }
        try {
            duell(test, arena, other)
            hitOrder(test, arena, other)
        } finally {
            test.server.runOnServer<Exception> { it.playerList.remove(other) }
        }
    }

    private fun LivingEntity.attackedBy(player: ServerPlayer, amount: Float) {
        damageCooldownTime = 0
        hurtServer(player.level(), player.damageSources().playerAttack(player), amount)
    }

    private fun pig(test: ChallengeTestContext, arena: Arena) = test.server.computeOnServer<LivingEntity, Exception> {
        EntityTypes.PIG.spawn(it.overworld(), arena.at(0, 0, 3), EntitySpawnReason.COMMAND)!!.apply { isNoAi = true }
    }

    private fun duell(test: ChallengeTestContext, arena: Arena, other: ServerPlayer) {
        test.start(Challenges.DAMAGE_DUELL, "percent" to 50)
        val pig = pig(test, arena)
        val health = test.player { player ->
            pig.attackedBy(player, 4f)
            val first = player.health to other.health
            pig.attackedBy(other, 100f)
            first to (player.health to other.health)
        }
        checkEquals((20f to 18f) to (1f to 18f), health, "health of both after each hit")
        test.stop()
        arena.heal()
    }

    private fun hitOrder(test: ChallengeTestContext, arena: Arena, other: ServerPlayer) {
        other.health = 20f
        test.start(Challenges.HIT_ORDER, "wrongDamage" to 4.0)
        val pig = pig(test, arena)
        test.context.waitFor({ ClientDisplays.shown.any { it.id == "HIT_ORDER.current" } }, 40)
        test.context.waitTicks(10)
        test.context.takeScreenshot("hit-order")
        val icon = ClientDisplays.shown.first { it.id == "HIT_ORDER.current" }.icon
        check(icon?.startsWith("player:") == true, "hit order icon is not a face: $icon")
        val result = test.player { player ->
            val hitOrder = ChallengeSession.of(player.level().server)!!.instance(Challenges.HIT_ORDER) as HitOrder
            val (right, wrong) = if (hitOrder.current == player.uuid) player to other else other to player
            pig.attackedBy(wrong, 2f)
            val afterWrong = pig.health to wrong.health
            pig.attackedBy(right, 2f)
            Triple(afterWrong, pig.health, hitOrder.current == wrong.uuid)
        }
        checkEquals(Triple(10f to 16f, 8f, true), result, "pig and player health, next player")
        check(test.messages.none { "Current Damager" in it }, "chat repeats the display")
        test.stop()
    }
}
