@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.force

import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.mods.force.DeathHunt
import de.miraculixx.mchallenge.fabric.mods.force.ItemHunt
import de.miraculixx.mchallenge.fabric.mods.force.MobHunt
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.server.MinecraftServer
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack

/** The three hunts and Force Collect */
object HuntTests : ChallengeTestGroup(Challenges.ITEM_HUNT, Challenges.MOB_HUNT, Challenges.DEATH_HUNT, Challenges.FORCE_COLLECT) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 28)
        itemHunt(test)
        mobHunt(test, arena)
        deathHunt(test)
        forceCollect(test, arena)
    }

    private inline fun <reified T> hunt(server: MinecraftServer, challenge: Challenges) = ChallengeSession.of(server)!!.instance(challenge) as T

    private fun itemHunt(test: ChallengeTestContext) {
        test.start(Challenges.ITEM_HUNT)
        fun target() = test.server.computeOnServer<Item?, Exception> { hunt<ItemHunt>(it, Challenges.ITEM_HUNT).target }
        val first = target()!!
        test.context.waitFor({ ClientDisplays.shown.any { it.id == "ITEM_HUNT.target" } }, 40)
        test.context.waitTicks(10)
        test.context.takeScreenshot("item-hunt")
        test.player { it.inventory.add(ItemStack(first)) }
        test.server.waitFor({ hunt<ItemHunt>(it, Challenges.ITEM_HUNT).target != first }, 40)
        test.waitForMessage("collected")
        test.waitForCue("ITEM_HUNT.target", Cue.GAIN, 20)
        val second = target()
        test.server.runCommand("challenge stop")
        test.server.runCommand("challenge start")
        checkEquals(second, target(), "target after a restart")
        test.server.runCommand("itemhunt skip")
        check(target() != second, "skip did not change the target")
        test.server.runCommand("itemhunt reset")
        test.stop()
        test.player { it.inventory.clearContent() }
    }

    private fun mobHunt(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.MOB_HUNT)
        fun target() = test.server.computeOnServer<EntityType<*>?, Exception> { hunt<MobHunt>(it, Challenges.MOB_HUNT).target }
        // Bosses and mobs that can not be killed at once are skipped
        while (target() in setOf(EntityTypes.ENDER_DRAGON, EntityTypes.WITHER, EntityTypes.WARDEN, EntityTypes.ARMOR_STAND)) test.server.runCommand("mobhunt skip")
        val first = target()!!
        test.player { player ->
            val mob = first.spawn(player.level(), player.blockPosition().east(3), EntitySpawnReason.COMMAND) as LivingEntity
            mob.hurtServer(player.level(), player.damageSources().playerAttack(player), Float.MAX_VALUE)
            mob.discard()
        }
        check(target() != first, "killing ${first.descriptionId} did not count")
        test.waitForMessage("found")
        test.server.runCommand("mobhunt reset")
        test.stop()
        test.server.runCommand("kill @e[type=!player]")
        test.player { it.health = 20f }
    }

    private fun deathHunt(test: ChallengeTestContext) {
        test.start(Challenges.DEATH_HUNT)
        val result = test.player { player ->
            val hunt = hunt<DeathHunt>(player.level().server, Challenges.DEATH_HUNT)
            val sources = player.damageSources()
            val known = mapOf("death.attack.magic" to sources.magic(), "death.attack.wither" to sources.wither(), "death.attack.cactus" to sources.cactus(),
                "death.attack.freeze" to sources.freeze(), "death.attack.starve" to sources.starve(), "death.attack.dryout" to sources.dryOut(), "death.attack.generic" to sources.generic())
            repeat(500) { if (hunt.target !in known) hunt.found("test") }
            val target = hunt.target
            val source = known[target] ?: return@player "no known death: $target"
            player.health = 1f
            player.damageCooldownTime = 0
            player.hurtServer(player.level(), source, 100f)
            "${player.isAlive} ${hunt.target != target}"
        }
        checkEquals("true true", result, "alive after the death and next target")
        test.waitForMessage("died to")
        test.server.runCommand("deathhunt reset")
        test.stop()
        test.player { it.health = 20f }
    }

    private fun forceCollect(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.FORCE_COLLECT, "times.minCooldown" to 1, "times.maxCooldown" to 1, "times.minTime" to 3, "times.maxTime" to 3)
        test.waitForCue("FORCE_COLLECT.goal", Cue.NEWS, 60)
        val icon = ClientDisplays.shown.first { it.id == "FORCE_COLLECT.goal" }.icon!!
        test.context.waitTicks(10)
        test.context.takeScreenshot("force-collect")
        test.player { it.inventory.add(ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(icon)))) }
        test.waitForCue("FORCE_COLLECT.goal", Cue.GAIN)
        test.player { it.inventory.clearContent() }
        test.waitForMessage("failed to complete the goal", 200)
        test.waitForRespawn()
        test.stop()
        arena.heal()
    }
}
