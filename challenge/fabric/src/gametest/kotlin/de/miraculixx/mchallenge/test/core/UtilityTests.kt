package de.miraculixx.mchallenge.test.core

import de.miraculixx.mchallenge.test.*
import com.mojang.serialization.JsonOps
import de.miraculixx.mchallenge.fabric.utility.Backpacks
import de.miraculixx.mchallenge.fabric.utility.Positions
import net.fabricmc.fabric.api.gametest.v1.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.permissions.LevelBasedPermissionSet
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.gamerules.GameRules
import net.minecraft.world.scores.DisplaySlot

class UtilityTests {
    private fun GameTestHelper.console(command: String) = level.server.commands.performPrefixedCommand(level.server.createCommandSourceStack(level), command)
    private fun GameTestHelper.command(player: ServerPlayer, command: String, admin: Boolean = false) {
        val source = player.createCommandSourceStack()
        level.server.commands.performPrefixedCommand(if (admin) source.withPermission(LevelBasedPermissionSet.GAMEMASTER) else source, command)
    }

    private fun ServerPlayer.click(slot: Int, input: ContainerInput = ContainerInput.PICKUP, button: Int = 0) = containerMenu.clicked(slot, button, input, this)

    @GameTest
    fun heal(helper: GameTestHelper) {
        val player = helper.player("healed")
        fun hurt() {
            player.health = 3f
            player.foodData.foodLevel = 4
        }
        hurt()
        helper.command(player, "heal")
        checkEquals(3f, player.health, "healed without permission")
        helper.command(player, "heal", true)
        checkEquals(20f, player.health, "health")
        checkEquals(20, player.foodData.foodLevel, "food")

        hurt()
        player.getAttribute(Attributes.MAX_HEALTH)!!.baseValue = 6.0
        player.addEffect(MobEffectInstance(MobEffects.SPEED, 200))
        helper.console("heal healed true")
        checkEquals(20f, player.health, "health after the attributes were reset")
        check(player.activeEffects.isEmpty(), "effects left")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun backpack(helper: GameTestHelper) {
        val player = helper.player("packer")
        val other = helper.player("packer2")
        helper.console("backpack setup global true")
        helper.console("backpack setup size 2")
        helper.command(player, "backpack")
        val menu = player.containerMenu
        check(menu !== player.inventoryMenu, "not opened")
        checkEquals(3 * 9 + 36, menu.slots.size, "slots")

        // The header can not be changed in any way
        val header = (0..8).map { menu.getSlot(it).item.copy() }
        menu.setCarried(ItemStack(Items.DIRT))
        player.click(4)
        player.click(0)
        checkEquals(1, menu.carried.count, "dirt placed into the header")
        menu.setCarried(ItemStack.EMPTY)
        player.inventory.setItem(0, ItemStack(Items.STONE, 5))
        player.click(4)
        player.click(4, ContainerInput.QUICK_MOVE)
        player.click(0, ContainerInput.SWAP)
        player.click(4, ContainerInput.THROW)
        check((0..8).all { ItemStack.matches(header[it], menu.getSlot(it).item) } && menu.carried.isEmpty, "header changed")

        player.click(3 * 9 + 27, ContainerInput.QUICK_MOVE)
        checkEquals(5, menu.getSlot(9).item.count, "moved into the backpack")
        helper.command(other, "backpack")
        checkEquals(5, other.containerMenu.getSlot(9).item.count, "the global backpack is shared")
        other.click(9, ContainerInput.QUICK_MOVE)
        check(menu.getSlot(9).item.isEmpty && other.inventory.countItem(Items.STONE) == 5 && player.inventory.countItem(Items.STONE) == 0, "duplicated")

        helper.console("backpack setup global false")
        helper.console("backpack setup size 5")
        helper.command(player, "backpack")
        checkEquals(6 * 9 + 36, player.containerMenu.slots.size, "slots of the biggest one")
        player.containerMenu.getSlot(9).set(ItemStack(Items.DIAMOND, 2))
        player.closeContainer()
        helper.command(other, "backpack")
        check(other.containerMenu.getSlot(9).item.isEmpty, "own backpack is shared")
        other.closeContainer()
        helper.command(other, "backpack packer")
        check(other.containerMenu === other.inventoryMenu, "opened the backpack of somebody else without permission")
        helper.command(other, "backpack packer", true)
        checkEquals(2, other.containerMenu.getSlot(9).item.count, "backpack of somebody else")

        helper.console("backpack setup reset")
        check(other.containerMenu.getSlot(9).item.isEmpty, "not cleared")
        helper.console("backpack setup global true")
        helper.console("backpack setup size 2")
        listOf(player, other).forEach { helper.remove(it) }
        helper.succeed()
    }

    @GameTest
    fun backpackIsSaved(helper: GameTestHelper) {
        val ops = helper.level.registryAccess().createSerializationContext(JsonOps.INSTANCE)
        val backpacks = Backpacks()
        check(!backpacks.isDirty, "dirty before a change")
        backpacks["a"].setItem(7, ItemStack(Items.STONE, 3))
        backpacks["a"].setItem(44, ItemStack(Items.DIAMOND_SWORD).apply { damageValue = 10 })
        check(backpacks.isDirty, "not dirty after a change")
        val saved = Backpacks.TYPE.codec().encodeStart(ops, backpacks).getOrThrow()
        // A broken item must not delete the others
        saved.asJsonObject["items"].asJsonObject["a"].asJsonArray.add(com.google.gson.JsonParser.parseString("""{"Slot":1,"id":"minecraft:gone","count":1}"""))
        val loaded = Backpacks.TYPE.codec().parse(ops, saved).getOrThrow()
        checkEquals(3, loaded["a"].getItem(7).count, "stone")
        checkEquals(10, loaded["a"].getItem(44).damageValue, "damage")
        check(loaded["a"].getItem(1).isEmpty && !loaded.isDirty, "broken item")
        helper.succeed()
    }

    @GameTest
    fun invsee(helper: GameTestHelper) {
        val player = helper.player("viewer")
        val target = helper.player("viewed")
        target.inventory.setItem(2, ItemStack(Items.STONE, 4))
        target.inventory.setItem(39, ItemStack(Items.IRON_HELMET))
        target.inventory.setItem(40, ItemStack(Items.SHIELD))
        helper.command(player, "invsee viewer", true)
        check(player.containerMenu === player.inventoryMenu, "opened the own inventory")
        helper.command(player, "invsee viewed")
        check(player.containerMenu === player.inventoryMenu, "opened without permission")
        helper.command(player, "invsee viewed", true)
        val menu = player.containerMenu
        check(menu.getSlot(29).item.`is`(Items.STONE) && menu.getSlot(36).item.`is`(Items.IRON_HELMET) && menu.getSlot(40).item.`is`(Items.SHIELD), "slots")
        player.click(29, ContainerInput.QUICK_MOVE)
        checkEquals(0 to 4, target.inventory.countItem(Items.STONE) to player.inventory.countItem(Items.STONE), "stones after taking them")
        helper.remove(target)
        check(!menu.stillValid(player), "still open after the target left")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun position(helper: GameTestHelper) {
        val player = helper.player("finder")
        val positions = helper.level.server.dataStorage.computeIfAbsent(Positions.TYPE)
        helper.command(player, "pos new base")
        checkEquals(player.blockPosition(), positions.all["base"]?.pos, "position")
        val ops = helper.level.registryAccess().createSerializationContext(JsonOps.INSTANCE)
        val saved = Positions.TYPE.codec().encodeStart(ops, positions).getOrThrow()
        checkEquals(positions.all, Positions.TYPE.codec().parse(ops, saved).getOrThrow().all, "saved")
        helper.command(player, "position reset")
        check("base" in positions.all, "reset without permission")
        helper.command(player, "loc remove base")
        check("base" !in positions.all, "not removed")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun hide(helper: GameTestHelper) {
        val player = helper.player("hidden")
        val other = helper.player("seeker")
        helper.command(player, "hide")
        check(player.broadcastToPlayer(other), "hidden without permission")
        helper.command(player, "hide", true)
        check(!player.broadcastToPlayer(other) && other.broadcastToPlayer(player), "not hidden")
        val uuid = player.uuid
        helper.remove(player)
        val again = helper.player("hidden", uuid)
        check(!again.broadcastToPlayer(other), "visible after rejoin")
        helper.console("show hidden")
        check(again.broadcastToPlayer(other), "still hidden")
        listOf(again, other).forEach { helper.remove(it) }
        helper.succeed()
    }

    @GameTest
    fun rule(helper: GameTestHelper) {
        val server = helper.level.server
        helper.console("rule hearts_in_tab true")
        check(server.scoreboard.getDisplayObjective(DisplaySlot.LIST) != null, "no hearts")
        helper.console("rule hearts_in_tab false")
        check(server.scoreboard.getDisplayObjective(DisplaySlot.LIST) == null, "hearts left")
        helper.console("rule pvp false")
        checkEquals(false, server.gameRules.get(GameRules.PVP), "pvp")
        helper.console("rule pvp true")
        checkEquals(true, server.gameRules.get(GameRules.PVP), "pvp")
        helper.succeed()
    }
}
