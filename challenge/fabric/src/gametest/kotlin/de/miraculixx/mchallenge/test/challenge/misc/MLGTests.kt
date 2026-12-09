@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.misc

import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import de.miraculixx.mutils.fabric.ServerScope
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level

/** An MLG in its own world: landing brings the player back with the inventory, a failed one kills the player at home */
object MLGTests : ChallengeTestGroup(Challenges.MLG) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 108)
        test.player { it.inventory.add(ItemStack(Items.DIAMOND, 3)) }
        test.start(Challenges.MLG, "delay.minDelay" to 4, "delay.maxDelay" to 4, "height.minHeight" to 30, "height.maxHeight" to 30, "hardMLGs" to false)
        test.context.waitFor({ ClientDisplays.shown.any { it.id == "MLG.mlg" && it.seconds == null } }, 40)
        jump(test)
        test.context.waitTicks(20)
        test.context.takeScreenshot("mlg")
        // Landing softly by moving down on the client
        test.context.runOnClient<Exception> { client -> client.player!!.let { it.setPos(it.x, it.level().minY + 2.0, it.z); it.fallDistance = 0.0 } }
        test.server.waitFor({ it.playerList.players.first().level().dimension() == Level.OVERWORLD }, 60)
        val (pos, diamonds) = test.player { it.blockPosition() to it.inventory.countItem(Items.DIAMOND) }
        checkEquals(arena.center to 3, pos to diamonds, "back home with the inventory")
        test.server.waitFor({ s -> ServerScope.of(s)!!.worlds.all.isEmpty() }, 40)

        // Falling 30 blocks without doing anything
        jump(test)
        test.player { it.inventory.clearContent() }
        test.waitForMessage("failed the MLG", 200)
        test.waitForRespawn()
        checkEquals(Level.OVERWORLD, test.player { it.level().dimension() }, "world after the failed MLG")
        test.stop()
        check(test.server.computeOnServer<Boolean, Exception> { s -> ServerScope.of(s)!!.worlds.all.isEmpty() }, "MLG world left after stop")
        arena.heal()
    }

    private fun jump(test: ChallengeTestContext) =
        test.server.waitFor({ s -> s.playerList.players.first().level() in ServerScope.of(s)!!.worlds.all }, 200)
}
