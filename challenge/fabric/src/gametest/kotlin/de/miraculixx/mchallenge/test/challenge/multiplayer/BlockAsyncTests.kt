@file:Suppress("UnstableApiUsage", "UNCHECKED_CAST")

package de.miraculixx.mchallenge.test.challenge.multiplayer

import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import net.minecraft.resources.ResourceKey
import net.minecraft.world.level.Level
import java.util.UUID
import de.miraculixx.mutils.fabric.client.render.HiddenBlocks
import de.miraculixx.mutils.fabric.client.render.WorldMarks
import de.miraculixx.mutils.fabric.world.PassableBlocks
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.AABB

/** A broken wall is gone only for the breaker. Breaking a block someone else broke kills */
object BlockAsyncTests : ChallengeTestGroup(Challenges.BLOCK_ASYNC) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 144)
        val c = arena.center
        val wall = listOf(c.east(2), c.east(2).above())
        val foreign = c.west(2)
        test.server.runCommand("fill ${c.x + 2} ${c.y} ${c.z - 1} ${c.x + 2} ${c.y + 1} ${c.z + 1} oak_planks")
        test.server.runCommand("setblock ${foreign.x} ${foreign.y} ${foreign.z} oak_planks")
        arena.tp(c, -90f, 10f)
        test.start(Challenges.BLOCK_ASYNC, "hide" to false)
        test.player { p -> wall.forEach { p.gameMode.destroyBlock(it) } }
        test.context.waitTicks(5)
        val (blocks, drops) = test.player { p ->
            wall.all { p.level().getBlockState(it).`is`(Blocks.OAK_PLANKS) } to
                p.level().getEntitiesOfClass(ItemEntity::class.java, AABB(c).inflate(4.0)).sumOf { it.item.count }
        }
        check(blocks, "the wall is gone on the server")
        checkEquals(2, drops, "drops of the broken blocks")
        check(test.player { p -> wall.all { PassableBlocks.passable(p, it, p.level().getBlockState(it)) } }, "the wall is not passable for the breaker")
        check(test.context.computeOnClient<Boolean, Exception> { mc -> wall.all { HiddenBlocks.isHidden(mc.level!!.getBlockState(it), it.x, it.y, it.z) } }, "the wall is not hidden")
        test.context.waitTicks(10)
        test.context.takeScreenshot("block-async-broken")

        arena.walk(0.5, 0.0, 8)
        check(test.player { it.x } > c.x + 3, "the breaker did not walk through the broken wall")

        // As if another player broke it, there is no second client with the mod
        test.server.runOnServer<Exception> { s ->
            val challenge = ChallengeSession.of(s)!!.instance(Challenges.BLOCK_ASYNC)!!
            val removed = challenge.javaClass.getDeclaredField("removed").apply { isAccessible = true }.get(challenge) as HashMap<UUID, HashMap<ResourceKey<Level>, HashSet<Long>>>
            removed[UUID.randomUUID()] = hashMapOf(Level.OVERWORLD to hashSetOf(foreign.asLong()))
        }
        test.player { it.gameMode.destroyBlock(foreign) }
        test.waitForRespawn()
        test.context.waitFor({ WorldMarks.marks().any { it is WorldMarks.Box } }, 20)
        arena.tp(c.west(5), -90f, 10f)
        test.context.waitTicks(5)
        test.context.takeScreenshot("block-async-mark")
        checkEquals(true, test.player { it.level().getBlockState(foreign).`is`(Blocks.OAK_PLANKS) }, "the deadly block stays")
        test.stop()
        check(test.server.computeOnServer<Boolean, Exception> { s -> (wall + foreign).all { s.overworld().getBlockState(it).isAir } }, "broken blocks not removed for everyone after stop")
        test.server.runCommand("kill @e[type=item]")
        arena.heal()
    }
}
