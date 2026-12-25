@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.randomizer

import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.Item
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.ChestBlockEntity
import net.minecraft.world.level.storage.loot.BuiltInLootTables
import net.minecraft.world.phys.AABB

object RandomizerTests : ChallengeTestGroup(Challenges.RUN_RANDOMIZER, Challenges.RANDOMIZER_DAMAGE, Challenges.RANDOMIZER_CHESTS) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 26)
        run(test, arena)
        damage(test, arena)
        chests(test, arena)
    }

    private fun loot(level: ServerLevel, arena: Arena): List<Item> {
        val pos = arena.at(0, 0, 4)
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState())
        val chest = level.getBlockEntity(pos) as ChestBlockEntity
        chest.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON, 7L)
        chest.unpackLootTable(null)
        return (0 until chest.containerSize).map { chest.getItem(it) }.filterNot { it.isEmpty }.map { it.item }
    }

    private fun run(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.RUN_RANDOMIZER, "goal" to 3, "global" to false)
        arena.walk(0.5, 0.0, 8)
        test.waitForCue("RUN_RANDOMIZER.goal", Cue.GAIN, 40)
        test.context.waitTicks(4)
        test.context.takeScreenshot("run-randomizer")
        check(test.player { p -> p.inventory.nonEquipmentItems.any { !it.isEmpty } }, "no reward")
        val (drops, chest) = test.player { player ->
            val level = player.level()
            val pig = EntityTypes.PIG.spawn(level, arena.at(-3, 0, 0), EntitySpawnReason.COMMAND)!!
            pig.hurtServer(level, player.damageSources().playerAttack(player), 100f)
            level.getEntitiesOfClass(ItemEntity::class.java, AABB(arena.center).inflate(6.0)).size to loot(level, arena)
        }
        checkEquals(0 to emptyList<Item>(), drops to chest, "pig drops and chest loot")
        test.stop()
        arena.heal()
    }

    private fun damage(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.RANDOMIZER_DAMAGE)
        val (first, second) = test.player { player ->
            val level = player.level()
            fun hit(): Float {
                val zombie = EntityTypes.ZOMBIE.spawn(level, arena.at(3, 0, 0), EntitySpawnReason.COMMAND)!!
                player.health = 20f
                player.damageCooldownTime = 0
                player.hurtServer(level, player.damageSources().mobAttack(zombie), 1f)
                zombie.discard()
                return player.health
            }
            hit() to hit()
        }
        check(first < 20f && first == second, "same damage for every zombie: $first $second")
        test.stop()
        arena.heal()
    }

    private fun chests(test: ChallengeTestContext, arena: Arena) {
        val normal = test.server.computeOnServer<List<Item>, Exception> { loot(it.overworld(), arena) }
        test.start(Challenges.RANDOMIZER_CHESTS)
        val random = test.server.computeOnServer<List<Item>, Exception> { loot(it.overworld(), arena) }
        check(random.isNotEmpty() && random != normal, "loot did not change: $random")
        test.stop()
    }
}
