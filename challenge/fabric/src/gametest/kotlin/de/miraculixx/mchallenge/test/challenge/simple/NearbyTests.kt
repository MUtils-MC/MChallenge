@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.simple

import de.miraculixx.mchallenge.fabric.client.display.ScreenBorder
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mutils.fabric.client.render.WorldMarks
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.Mob
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.AABB

/** Challenges about what is around the player */
object NearbyTests : ChallengeTestGroup(Challenges.STAY_AWAY, Challenges.BOOST_UP, Challenges.SNEAK_SPAWN) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 22)
        stayAway(test, arena)
        boostUp(test, Arena(test, 22))
        sneakSpawn(test, Arena(test, 22))
    }

    private fun pig(test: ChallengeTestContext, arena: Arena, dx: Int, dz: Int, ai: Boolean = false) = test.server.computeOnServer<Mob, Exception> { server ->
        EntityTypes.PIG.spawn(server.overworld(), arena.at(dx, 0, dz), EntitySpawnReason.COMMAND)!!.apply { isNoAi = !ai }
    }

    private fun stayAway(test: ChallengeTestContext, arena: Arena) {
        pig(test, arena, 0, 6)
        arena.tp(arena.center, 0f, 50f)
        test.start(Challenges.STAY_AWAY, "distance" to 3.0)
        test.context.waitFor { WorldMarks.marks().any { it is WorldMarks.Ring } }
        test.context.waitTicks(10)
        test.context.takeScreenshot("stay-away-ring")
        arena.walk(0.0, 0.5, 4)
        test.context.waitTicks(5)
        test.context.takeScreenshot("stay-away-close")
        check(test.context.computeOnClient<Boolean, Exception> { ScreenBorder.held }, "no warning border when close")
        arena.walk(0.0, 0.5, 4)
        test.waitForMessage("got too close")
        test.waitForRespawn()
        test.stop()
        check(test.context.computeOnClient<Boolean, Exception> { WorldMarks.marks().isEmpty() }, "rings after stop")
    }

    private fun boostUp(test: ChallengeTestContext, arena: Arena) {
        // Mobs without AI ignore any push
        val pig = pig(test, arena, 0, 2, ai = true)
        arena.tp(arena.center, 0f, 50f)
        test.start(Challenges.BOOST_UP, "radius" to 4.0, "boost" to 3)
        // Standing still is enough
        test.server.waitFor({ pig.y > arena.center.y + 1.5 }, 40)
        test.context.waitFor { WorldMarks.marks().any { it is WorldMarks.Ring } }
        test.context.waitTicks(5)
        test.context.takeScreenshot("boost-up-ring")
        test.stop()
    }

    private fun sneakSpawn(test: ChallengeTestContext, arena: Arena) {
        fun sneak() {
            test.context.input.holdKey { it.keyShift }
            test.context.waitTicks(4)
            test.context.input.releaseKey { it.keyShift }
            test.context.waitTicks(4)
        }
        fun around(type: Class<out net.minecraft.world.entity.Entity>) = test.server.computeOnServer<Int, Exception> { server ->
            server.overworld().getEntitiesOfClass(type, AABB(arena.center).inflate(4.0)) { it !is Player }.size
        }
        test.start(Challenges.SNEAK_SPAWN, "onlyMob" to false)
        sneak()
        check(around(ItemEntity::class.java) == 1, "no item after sneaking")
        test.stop()
        test.start(Challenges.SNEAK_SPAWN)
        sneak()
        check(around(net.minecraft.world.entity.LivingEntity::class.java) >= 1, "no mob after sneaking")
        test.server.runCommand("kill @e[type=!player]")
        test.stop()
    }
}
