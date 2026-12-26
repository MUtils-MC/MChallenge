@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.randomizer

import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.Mob
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.Item
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.AABB

/** Randomizers of drops and mobs */
object DropTests : ChallengeTestGroup(Challenges.RANDOMIZER_BLOCK, Challenges.RANDOMIZER_ENTITY, Challenges.RANDOMIZER_MOBS, Challenges.MOB_BLOCKS) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 88)
        blocks(test)
        entities(test, arena)
        mobs(test, arena)
        mobBlocks(test, arena)
    }

    private fun drops(test: ChallengeTestContext) = test.player { player ->
        listOf(Blocks.STONE, Blocks.OAK_LOG, Blocks.DIRT).map { block ->
            Block.getDrops(block.defaultBlockState(), player.level(), player.blockPosition(), null, player, player.mainHandItem).map { it.item }
        }
    }

    private fun blocks(test: ChallengeTestContext) {
        val normal = drops(test)
        test.start(Challenges.RANDOMIZER_BLOCK)
        val first = drops(test)
        checkEquals(first, drops(test), "same drops each time")
        check(first != normal && first.all { it.size == 1 }, "drops did not change: $first")
        test.stop()
    }

    private fun kill(test: ChallengeTestContext, arena: Arena): List<Item> = test.player { player ->
        val level = player.level()
        val pig = EntityTypes.PIG.spawn(level, arena.at(3, 0, 0), EntitySpawnReason.COMMAND)!!
        pig.hurtServer(level, player.damageSources().playerAttack(player), 100f)
        level.getEntitiesOfClass(ItemEntity::class.java, AABB(arena.center).inflate(8.0)).onEach { it.discard() }.map { it.item.item }
    }

    private fun entities(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.RANDOMIZER_ENTITY, "itemMode" to true)
        val loot = kill(test, arena)
        check(loot.isNotEmpty() && loot.size <= 3, "items of item mode: $loot")
        test.stop()
    }

    private fun mobs(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.RANDOMIZER_MOBS)
        val types = test.player { player ->
            val level = player.level()
            checkEquals(emptyList(), ItemPools.mobs.filter { it.create(level, EntitySpawnReason.LOAD) !is Mob }, "pool entries that are no mobs")
            (0 until 2).map {
                EntityTypes.ZOMBIE.spawn(level, arena.at(-3, 0, it * 2), EntitySpawnReason.NATURAL)
                level.getEntitiesOfClass(Mob::class.java, AABB(arena.center).inflate(10.0)) { mob -> mob.isAlive }.onEach { mob -> mob.discard() }.map { mob -> mob.type }
            }
        }
        check(types.all { it.size == 1 && it.single() != EntityTypes.ZOMBIE } && types[0] == types[1], "zombies were not replaced the same way: $types")
        test.stop()
    }

    private fun mobBlocks(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.MOB_BLOCKS)
        val pos = arena.at(0, 0, 3)
        val carried = test.player { player ->
            val level = player.level()
            level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState())
            player.gameMode.destroyBlock(pos)
            level.getEntitiesOfClass(ItemEntity::class.java, AABB(pos).inflate(3.0)).map { it.isPassenger to it.item.item }
        }
        checkEquals(listOf(true to Blocks.DIRT.asItem()), carried, "items after breaking")
        test.context.waitTicks(10)
        test.context.takeScreenshot("mob-blocks")
        test.stop()
        test.server.runCommand("kill @e[type=!player]")
        arena.heal()
    }
}
