@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.force

import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.mods.force.ItemDecay
import de.miraculixx.mchallenge.fabric.utils.ItemData
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/** Items disappear some seconds after a player got them */
object ItemDecayTests : ChallengeTestGroup(Challenges.ITEM_DECAY) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 60)
        test.start(Challenges.ITEM_DECAY, "time" to 3)
        test.player { it.inventory.add(ItemStack(Items.DIRT, 5)) }
        test.context.waitFor({ client -> client.player!!.inventory.nonEquipmentItems.any { ItemData.get(it, ItemDecay.KEY) != null } }, 60)
        test.context.waitTicks(5)
        test.context.takeScreenshot("item-decay")
        test.waitForCue("ITEM_DECAY.next", Cue.LOSS, 100)
        check(test.player { p -> p.inventory.nonEquipmentItems.all { it.isEmpty } }, "items did not decay")
        test.stop()
        arena.heal()
    }
}
