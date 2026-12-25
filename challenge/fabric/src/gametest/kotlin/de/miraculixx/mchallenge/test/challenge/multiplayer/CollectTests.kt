@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.multiplayer

import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.client.mods.multiplayer.RivalsClient
import de.miraculixx.mchallenge.fabric.mods.multiplayer.RivalsCollect
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.fakePlayer
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.phys.Vec3

/** Challenges about collecting items against or with other players, with a second player on the server */
object CollectTests : ChallengeTestGroup(Challenges.NO_SAME_ITEM, Challenges.PARTNER_ITEMS, Challenges.RIVALS_COLLECT, Challenges.COLLECT_BATTLE) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 80)
        val other = test.server.computeOnServer<ServerPlayer, Exception> { fakePlayer(it.overworld(), Vec3.atBottomCenterOf(arena.at(3, 0, 0)), "Other") }
        try {
            noSameItem(test, arena, other)
            rivals(test, arena)
            collectBattle(test, arena, other)
            partnerItems(test, arena, other)
        } finally {
            test.server.runOnServer<Exception> { it.playerList.remove(other) }
        }
    }

    /** Fake players are not ticked, their inventory changes are sent by hand */
    private fun ServerPlayer.give(item: Item) {
        inventory.add(ItemStack(item))
        inventoryMenu.broadcastChanges()
    }

    private fun ServerPlayer.swap() =
        connection.handlePlayerAction(ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN))

    private fun noSameItem(test: ChallengeTestContext, arena: Arena, other: ServerPlayer) {
        test.start(Challenges.NO_SAME_ITEM, "lives" to 2)
        test.server.runOnServer<Exception> { other.give(Items.DIRT) }
        test.player { it.give(Items.DIRT) }
        test.waitForMessage("already collected by Other")
        test.context.waitTicks(5)
        test.context.takeScreenshot("no-same-item")
        test.stop()
        arena.heal()
        test.server.runOnServer<Exception> { other.inventory.clearContent() }
    }

    private fun rivals(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.RIVALS_COLLECT, "joker" to 2)
        test.context.waitFor({ ClientDisplays.shown.any { it.id == "RIVALS_COLLECT.target" } }, 40)
        // Players with the mod keep the jokers in their slot, can not drop them and use them with the key
        test.context.waitFor({ RivalsCollect.isJoker(it.player!!.inventory.getItem(RivalsCollect.JOKER_SLOT)) }, 40)
        test.player { player -> player.drop(player.inventory.removeItem(RivalsCollect.JOKER_SLOT, 1), true, net.minecraft.util.Prediction.SERVER_ONLY) }
        test.context.waitTicks(2)
        check(test.player { p -> p.level().getEntitiesOfClass(ItemEntity::class.java, p.boundingBox.inflate(5.0)) { RivalsCollect.isJoker(it.item) }.isEmpty() }, "joker dropped")
        test.context.takeScreenshot("rivals-joker")
        test.context.input.pressKey(RivalsClient.key)
        test.server.waitFor({ it.playerList.players.first().inventory.nonEquipmentItems.filter { s -> RivalsCollect.isJoker(s) }.sumOf { s -> s.count } == 1 }, 40)
        test.context.runOnClient<Exception> { it.player!!.connection.sendCommand("rivalscollect score") }
        test.waitForMessage("has completed 1 task")
        test.stop()
        check(test.player { p -> p.inventory.nonEquipmentItems.none { RivalsCollect.isJoker(it) } }, "jokers stay after stop")
        arena.heal()
    }

    private fun collectBattle(test: ChallengeTestContext, arena: Arena, other: ServerPlayer) {
        test.start(Challenges.COLLECT_BATTLE, "maxSetTime" to 20, "cooldown" to 2, "bufferTime" to 5)
        test.player { player ->
            player.give(Items.DIRT)
            player.inventory.selectedSlot = player.inventory.nonEquipmentItems.indexOfFirst { it.`is`(Items.DIRT) }
        }
        test.context.waitTicks(5)
        test.player { it.swap() }
        test.waitForMessage("as your item")
        test.server.runOnServer<Exception> {
            other.give(Items.COBBLESTONE)
            other.inventory.selectedSlot = other.inventory.nonEquipmentItems.indexOfFirst { it.`is`(Items.COBBLESTONE) }
            other.swap()
        }
        test.waitForMessage("Now you have to find", 60)
        test.context.takeScreenshot("collect-battle")
        test.player { it.give(Items.COBBLESTONE) }
        test.server.runOnServer<Exception> { other.give(Items.DIRT) }
        test.waitForMessage("Round 1 finished", 200)
        test.stop()
        arena.heal()
        test.server.runOnServer<Exception> { other.inventory.clearContent() }
    }

    private fun partnerItems(test: ChallengeTestContext, arena: Arena, other: ServerPlayer) {
        test.start(Challenges.PARTNER_ITEMS, "time" to 3)
        test.player { player ->
            ItemEntity(player.level(), player.x, player.y, player.z, ItemStack(Items.STONE, 2)).apply { setNoPickUpDelay() }.playerTouch(player)
        }
        test.waitForMessage("Collect the same amount")
        test.waitForMessage("did not collect the item in time", 120)
        test.stop()
        arena.heal()
    }
}
