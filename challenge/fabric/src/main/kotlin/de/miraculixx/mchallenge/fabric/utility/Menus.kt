package de.miraculixx.mchallenge.fabric.utility

import de.miraculixx.mchallenge.fabric.utils.play
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.Container
import net.minecraft.world.SimpleMenuProvider
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.ChestMenu
import net.minecraft.world.inventory.MenuType
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.TooltipDisplay

internal fun filler() = ItemStack(Items.STAINED_GLASS_PANE.pick(DyeColor.GRAY)).apply {
    set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay(true, true, TooltipDisplay.DEFAULT.hiddenComponents()))
}

/** Shows slots of another container in a different order. Slots that are not in [slots] show [fixed] and can not be changed */
internal class ViewContainer(
    private val source: Container, private val size: Int, private val slots: Map<Int, Int>,
    private val valid: () -> Boolean = { true }, private val fixed: (Int) -> ItemStack = { filler() }
) : Container {
    private val fixedItems = (0 until size).filter { it !in slots }.associateWith { fixed(it) }

    fun isFixed(slot: Int) = slot in fixedItems

    override fun getContainerSize() = size
    override fun isEmpty() = slots.values.all { source.getItem(it).isEmpty }
    override fun getItem(slot: Int): ItemStack = slots[slot]?.let { source.getItem(it) } ?: fixedItems[slot] ?: ItemStack.EMPTY
    override fun removeItem(slot: Int, count: Int): ItemStack = slots[slot]?.let { source.removeItem(it, count) } ?: ItemStack.EMPTY
    override fun removeItemNoUpdate(slot: Int): ItemStack = slots[slot]?.let { source.removeItemNoUpdate(it) } ?: ItemStack.EMPTY
    override fun setItem(slot: Int, item: ItemStack) {
        slots[slot]?.let { source.setItem(it, item) }
    }
    override fun setChanged() = source.setChanged()
    override fun stillValid(player: Player) = valid()
    override fun clearContent() = slots.values.forEach { source.setItem(it, ItemStack.EMPTY) }
}

private class ViewMenu(id: Int, inventory: Inventory, view: ViewContainer, rows: Int) : ChestMenu(TYPES[rows - 1], id, inventory, view, rows) {
    init {
        for (i in 0 until rows * 9) if (view.isFixed(i)) slots[i] = FixedSlot(view, slots[i])
    }

    private class FixedSlot(view: ViewContainer, old: Slot) : Slot(view, old.containerSlot, old.x, old.y, old.section) {
        init {
            index = old.index
        }

        override fun mayPickup(player: Player) = false
        override fun mayPlace(item: ItemStack) = false
    }

    companion object {
        private val TYPES = listOf(
            MenuType.GENERIC_9x1, MenuType.GENERIC_9x2, MenuType.GENERIC_9x3, MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6
        )
    }
}

internal fun ServerPlayer.open(view: ViewContainer, title: Component) {
    openMenu(SimpleMenuProvider({ id, inventory, _ -> ViewMenu(id, inventory, view, view.containerSize / 9) }, title))
    play(SoundEvents.ENDER_CHEST_OPEN, 0.6f)
}
