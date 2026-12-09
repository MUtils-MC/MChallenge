@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.simple

import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import de.miraculixx.mutils.fabric.event.ClientRules
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/** Rules the client has to know as well: stack size and gliding */
object LimitTests : ChallengeTestGroup(Challenges.STACK_LIMIT, Challenges.FLY) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 56)
        stackLimit(test, arena)
        fly(test, arena)
    }

    private fun stackLimit(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.STACK_LIMIT, "limit" to 16)
        test.context.waitFor({ ClientRules.stackLimit == 16 }, 40)
        val counts = test.player { player ->
            player.inventory.add(ItemStack(Items.COBBLESTONE, 40))
            player.inventory.nonEquipmentItems.filterNot { it.isEmpty }.map { it.count }
        }
        checkEquals(listOf(16, 16, 8), counts, "stacks")
        test.context.waitTicks(5)
        test.context.takeScreenshot("stack-limit")
        test.stop()
        check(ClientRules.stackLimit == null, "client limit stays")
        arena.heal()
    }

    private fun fly(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.FLY)
        test.context.waitFor({ ClientRules.glide }, 40)
        val glides = test.player { player ->
            player.snapTo(player.x, player.y + 20, player.z)
            player.setOnGround(false)
            player.tryToStartFallFlying().also { player.stopFallFlying() }
        }
        check(glides, "no gliding without elytra")
        test.stop()
        check(!ClientRules.glide, "client still glides")
        arena.tp(arena.center)
        arena.heal()
    }
}
