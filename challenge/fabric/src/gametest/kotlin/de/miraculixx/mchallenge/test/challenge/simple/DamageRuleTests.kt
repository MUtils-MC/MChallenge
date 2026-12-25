@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.simple

import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.Displays
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks

/** Challenges that change or punish damage and actions */
object DamageRuleTests : ChallengeTestGroup(Challenges.DAMAGE_MULTIPLIER, Challenges.NO_DOUBLE_KILL, Challenges.DISABLED, Challenges.DAMAGER, Challenges.RIGHT_TOOL) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 20)
        multiplier(test)
        noDoubleKill(test, arena)
        disabled(test, arena)
        damager(test, arena)
        rightTool(test, arena)
    }

    private fun ServerPlayer.hurt(amount: Float, source: (ServerPlayer) -> net.minecraft.world.damagesource.DamageSource = { it.damageSources().generic() }) {
        damageCooldownTime = 0
        hurtServer(level(), source(this), amount)
    }

    private fun LivingEntity.attackedBy(player: ServerPlayer, amount: Float) {
        damageCooldownTime = 0
        hurtServer(player.level(), player.damageSources().playerAttack(player), amount)
    }

    private fun multiplier(test: ChallengeTestContext) {
        test.start(Challenges.DAMAGE_MULTIPLIER, "multiplier" to 3.0)
        test.context.waitFor({ ClientDisplays.shown.any { it.id == "DAMAGE_MULTIPLIER.multiplier" && it.look == Displays.BADGE } }, 40)
        val health = test.player {
            it.health = 20f
            it.hurt(2f)
            it.health
        }
        checkEquals(14f, health, "health after a multiplied hit")
        test.stop()
    }

    private fun noDoubleKill(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.NO_DOUBLE_KILL)
        val alive = test.player { player ->
            val level = player.level()
            val cow = EntityTypes.COW.spawn(level, arena.at(3, 0, 0), EntitySpawnReason.COMMAND)!!
            cow.attackedBy(player, 100f)
            val afterOther = player.isAlive
            listOf(EntityTypes.PIG, EntityTypes.PIG).forEach { EntityTypes.PIG.spawn(level, arena.at(-3, 0, 0), EntitySpawnReason.COMMAND)!!.attackedBy(player, 100f) }
            afterOther to player.isAlive
        }
        checkEquals(true to false, alive, "alive after a cow and two pigs")
        test.waitForMessage("killed the same mob twice")
        test.waitForRespawn()
        test.stop()
    }

    private fun disabled(test: ChallengeTestContext, arena: Arena) {
        arena.heal()
        test.start(Challenges.DISABLED, "block.break" to true, "damage" to 3)
        val result = test.player { player ->
            val pos = arena.at(2, 0, 0)
            player.level().setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState())
            player.gameMode.destroyBlock(pos)
            player.level().getBlockState(pos).`is`(Blocks.DIRT) to player.health
        }
        checkEquals(true to 17f, result, "block and health after breaking")
        test.waitForCue("DISABLED.disabled", Cue.HURT)
        checkEquals(listOf("iron_pickaxe"), ClientDisplays.shown.first { it.id == "DISABLED.disabled" }.icons, "disabled icons")
        test.context.waitTicks(5)
        test.context.takeScreenshot("disabled-badge")
        test.stop()
    }

    private fun damager(test: ChallengeTestContext, arena: Arena) {
        arena.heal()
        test.start(Challenges.DAMAGER, "damage" to 2)
        test.context.runOnClient<Exception> { it.player!!.inventory.selectedSlot = (it.player!!.inventory.selectedSlot + 1) % 9 }
        test.server.waitFor({ it.playerList.players.first().health == 18f }, 40)
        test.stop()

        arena.heal()
        test.start(Challenges.DAMAGER, "mode" to "INTERVAL", "interval" to 2, "damage" to 1)
        test.waitForCue("DAMAGER.next", Cue.HURT)
        test.context.takeScreenshot("damager-interval")
        check(test.player { it.health } < 20f, "no damage after the interval")
        test.stop()
    }

    private fun rightTool(test: ChallengeTestContext, arena: Arena) {
        arena.heal()
        val pos = arena.at(2, 0, 0)
        test.server.runOnServer<Exception> { it.overworld().setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState()) }
        test.start(Challenges.RIGHT_TOOL)
        val axe = test.player { player -> player.inventory.nonEquipmentItems.firstOrNull { it.`is`(Items.WOODEN_AXE) } }
        check(axe != null && axe.damageValue == axe.maxDamage / 2, "starter axe: $axe")
        fun progress(): Pair<Float, Float> {
            test.context.waitTicks(2)
            val server = test.player { it.level().getBlockState(pos).getDestroyProgress(it, it.level(), pos) }
            val client = test.context.computeOnClient<Float, Exception> { it.level!!.getBlockState(pos).getDestroyProgress(it.player!!, it.level!!, pos) }
            return server to client
        }
        test.context.runOnClient<Exception> { client -> client.player!!.inventory.let { it.selectedSlot = (0..8).first { slot -> it.getItem(slot).isEmpty } } }
        checkEquals(0f to 0f, progress(), "progress with the hand")
        test.player { it.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack(Items.WOODEN_SHOVEL)) }
        val (server, client) = progress()
        check(server > 0f && client > 0f, "progress with a shovel: $server $client")

        val health = test.player { player ->
            val pig = EntityTypes.PIG.spawn(player.level(), arena.at(-2, 0, 0), EntitySpawnReason.COMMAND)!!
            pig.attackedBy(player, 2f)
            val withShovel = pig.health
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack(Items.IRON_SWORD))
            pig.attackedBy(player, 2f)
            withShovel to pig.health
        }
        checkEquals(10f to 8f, health, "pig health after a shovel and a sword")
        test.stop()
        checkEquals(null, test.context.computeOnClient<Any?, Exception> { de.miraculixx.mutils.fabric.event.ClientRules.mining }, "client rule after stop")
    }
}
