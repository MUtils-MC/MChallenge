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
import de.miraculixx.mutils.fabric.world.FakeBlocks
import de.miraculixx.mutils.fabric.world.PassableBlocks
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.AABB

/**
 * A broken wall is gone only for the breaker, also its chest. Placing into an own broken block replaces the real one, others keep the old look.
 * Breaking a block someone else broke kills
 */
object BlockAsyncTests : ChallengeTestGroup(Challenges.BLOCK_ASYNC) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 144)
        val c = arena.center
        val chest = c.east(2).north()
        val wall = listOf(c.east(2), c.east(2).above(), chest)
        val foreign = c.west(2)
        val other = c.east(3).south()
        test.server.runCommand("fill ${c.x + 2} ${c.y} ${c.z - 1} ${c.x + 2} ${c.y + 1} ${c.z + 1} oak_planks")
        test.server.runCommand("setblock ${chest.x} ${chest.y} ${chest.z} chest[facing=west]")
        test.server.runCommand("setblock ${foreign.x} ${foreign.y} ${foreign.z} oak_planks")
        test.server.runCommand("setblock ${other.x} ${other.y} ${other.z} glass")
        arena.tp(c, -90f, 10f)
        test.start(Challenges.BLOCK_ASYNC, "hide" to false)
        test.player { p -> wall.forEach { p.gameMode.destroyBlock(it) } }
        test.context.waitTicks(5)
        val (blocks, drops) = test.player { p ->
            ((wall - chest).all { p.level().getBlockState(it).`is`(Blocks.OAK_PLANKS) } && p.level().getBlockState(chest).`is`(Blocks.CHEST)) to
                p.level().getEntitiesOfClass(ItemEntity::class.java, AABB(c).inflate(4.0)).sumOf { it.item.count }
        }
        check(blocks, "the wall is gone on the server")
        checkEquals(3, drops, "drops of the broken blocks")
        check(test.player { p -> wall.all { PassableBlocks.passable(p, it, p.level().getBlockState(it)) } }, "the wall is not passable for the breaker")
        check(test.context.computeOnClient<Boolean, Exception> { mc -> wall.all { HiddenBlocks.isHidden(mc.level!!.getBlockState(it), it.x, it.y, it.z) } }, "the wall is not hidden")
        test.context.waitTicks(10)
        test.context.takeScreenshot("block-async-broken")

        arena.walk(0.5, 0.0, 8)
        check(test.player { it.x } > c.x + 3, "the breaker did not walk through the broken wall")

        // Placing into the own broken block replaces the real one
        arena.tp(c, -90f, 10f)
        test.player { p ->
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack(Items.STONE))
            val floor = wall[0].below()
            p.gameMode.useItemOn(p, p.level(), p.mainHandItem, InteractionHand.MAIN_HAND, BlockHitResult(Vec3.atCenterOf(floor).add(0.0, 0.5, 0.0), Direction.UP, floor, false))
        }
        test.context.waitTicks(5)
        check(test.player { it.level().getBlockState(wall[0]).`is`(Blocks.STONE) }, "placing into the own broken block did not replace it")
        check(test.player { !PassableBlocks.passable(it, wall[0], it.level().getBlockState(wall[0])) }, "the placed block is still passable")
        check(test.context.computeOnClient<Boolean, Exception> { mc -> mc.level!!.getBlockState(wall[0]).`is`(Blocks.STONE) && HiddenBlocks.visible(mc.level!!.getBlockState(wall[0]), wall[0].x, wall[0].y, wall[0].z).`is`(Blocks.STONE) }, "the placed block is not shown to the placer")

        // As if another player broke planks there and placed glass: the real block is glass, this player keeps seeing and touching planks
        test.server.runOnServer<Exception> { s ->
            val challenge = ChallengeSession.of(s)!!.instance(Challenges.BLOCK_ASYNC)!!
            val placed = challenge.javaClass.getDeclaredField("placed").apply { isAccessible = true }.get(challenge) as HashMap<ResourceKey<Level>, HashMap<Long, Any>>
            val entry = Class.forName("${challenge.javaClass.name}\$Placed").declaredConstructors.single().apply { isAccessible = true }
            placed.getOrPut(Level.OVERWORLD) { HashMap() }[other.asLong()] = entry.newInstance(UUID.randomUUID(), Blocks.OAK_PLANKS.defaultBlockState())
            val player = s.playerList.players.single()
            challenge.javaClass.getDeclaredMethod("sendAll", ServerPlayer::class.java).apply { isAccessible = true }.invoke(challenge, player)
        }
        test.context.waitTicks(5)
        check(test.player { FakeBlocks.view(it, other, it.level().getBlockState(other)).`is`(Blocks.OAK_PLANKS) }, "the server does not touch the old block")
        check(test.context.computeOnClient<Boolean, Exception> { mc ->
            val real = mc.level!!.getBlockState(other)
            real.`is`(Blocks.GLASS) && FakeBlocks.view(mc.player, other, real).`is`(Blocks.OAK_PLANKS) && HiddenBlocks.visible(real, other.x, other.y, other.z).`is`(Blocks.OAK_PLANKS)
        }, "the client does not show the old block")
        test.context.takeScreenshot("block-async-placed")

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
        check(test.server.computeOnServer<Boolean, Exception> { s -> (wall.drop(1) + foreign).all { s.overworld().getBlockState(it).isAir } }, "broken blocks not removed for everyone after stop")
        check(test.server.computeOnServer<Boolean, Exception> { s -> s.overworld().getBlockState(wall[0]).`is`(Blocks.STONE) && s.overworld().getBlockState(other).`is`(Blocks.GLASS) }, "placed blocks changed after stop")
        check(test.context.computeOnClient<Boolean, Exception> { mc -> HiddenBlocks.visible(mc.level!!.getBlockState(other), other.x, other.y, other.z).`is`(Blocks.GLASS) }, "the old look stays after stop")
        test.server.runCommand("kill @e[type=item]")
        arena.heal()
    }
}
