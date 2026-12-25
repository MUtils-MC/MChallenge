@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.randomizer

import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import net.minecraft.core.BlockPos
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.monster.Enderman
import net.minecraft.world.entity.monster.Shulker
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.block.Block
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3

/** Entering a chunk gives an effect, turns it into one block or locks the player in with a mob */
object ChunkRandomizerTests : ChallengeTestGroup(Challenges.CHUNK_RANDOMIZER) {
    override fun client(test: ChallengeTestContext) {
        effect(test, Arena(test, 124))
        block(test, Arena(test, 128))
        mob(test, Arena(test, 132))
    }

    private fun chunk(test: ChallengeTestContext) = test.player { ChunkPos.containing(it.blockPosition()) }

    private fun effects(test: ChallengeTestContext) = test.player { p -> p.activeEffects.filter { it.duration == MobEffectInstance.INFINITE_DURATION }.map { it.effect } }

    private fun effect(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.CHUNK_RANDOMIZER, "mode" to "EFFECT", "onlyNew" to true)
        arena.walk(1.0, 0.0, 9)
        val first = effects(test)
        checkEquals(1, first.size, "effects in the new chunk")
        test.context.waitTicks(5)
        test.context.takeScreenshot("chunk-randomizer-effect")
        arena.walk(-1.0, 0.0, 9)
        val other = effects(test)
        check(first.first() !in other, "effect kept in another chunk")
        arena.walk(1.0, 0.0, 9)
        checkEquals(first, effects(test), "same effect on the second visit")
        test.stop()
        checkEquals(0, effects(test).size, "effects after stop")
    }

    private fun block(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.CHUNK_RANDOMIZER, "mode" to "BLOCK", "onlyNew" to true)
        arena.walk(-1.0, 0.0, 9)
        val chunk = chunk(test)
        val blocks = test.server.computeOnServer<Set<Block>, Exception> { s ->
            val level = s.overworld()
            val found = HashSet<Block>()
            for (x in chunk.minBlockX..chunk.maxBlockX) for (z in chunk.minBlockZ..chunk.maxBlockZ) for (y in arena.floor - 2..arena.floor) found.add(level.getBlockState(BlockPos(x, y, z)).block)
            found
        }
        checkEquals(1, blocks.size, "blocks of the floor: $blocks")
        test.stop()
    }

    private fun mob(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.CHUNK_RANDOMIZER, "mode" to "MOB", "onlyNew" to true)
        arena.walk(0.0, -1.0, 9)
        val locked = chunk(test)
        val mob = test.player { p ->
            p.level().getEntitiesOfClass(LivingEntity::class.java, AABB(locked.minBlockX.toDouble(), p.y - 10, locked.minBlockZ.toDouble(), locked.maxBlockX + 1.0, p.y + 10, locked.maxBlockZ + 1.0)) {
                it !is Player && it.isCurrentlyGlowing
            }.singleOrNull()
        }
        check(mob != null, "no glowing mob in the chunk")
        test.context.waitTicks(5)
        test.context.takeScreenshot("chunk-randomizer-mob")
        arena.walk(-1.0, 0.0, 10)
        test.context.waitTicks(5)
        checkEquals(locked, chunk(test), "chunk while locked")
        // Knocked hard towards the edge, the cage holds it. Endermen and shulkers may teleport on their own
        if (mob !is Enderman && mob !is Shulker) {
            test.player { mob!!.deltaMovement = Vec3(2.0, 0.4, 0.0) }
            repeat(10) {
                test.context.waitTicks(1)
                checkEquals(locked, test.player { ChunkPos.containing(mob!!.blockPosition()) }, "chunk of the pushed ${mob!!.type}")
            }
        }
        test.player { mob!!.kill(it.level()) }
        test.context.waitTicks(5)
        arena.walk(-1.0, 0.0, 10)
        check(chunk(test) != locked, "still locked after the mob died")
        test.stop()
        arena.heal()
    }
}
