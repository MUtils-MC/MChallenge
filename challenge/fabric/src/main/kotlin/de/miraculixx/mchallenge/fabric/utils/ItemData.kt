package de.miraculixx.mchallenge.fabric.utils

import net.minecraft.core.component.DataComponents
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.CustomData

/** Data of challenges on an item, in its custom data below `mchallenge`. The client can read it too */
object ItemData {
    private const val ROOT = "mchallenge"

    fun get(stack: ItemStack, key: String): CompoundTag? =
        stack.get(DataComponents.CUSTOM_DATA)?.copyTag()?.getCompound(ROOT)?.orElse(null)?.getCompound(key)?.orElse(null)

    fun set(stack: ItemStack, key: String, value: CompoundTag) = CustomData.update(DataComponents.CUSTOM_DATA, stack) { tag ->
        tag.put(ROOT, tag.getCompoundOrEmpty(ROOT).also { it.put(key, value) })
    }

    fun remove(stack: ItemStack, key: String) {
        if (get(stack, key) == null) return
        CustomData.update(DataComponents.CUSTOM_DATA, stack) { tag ->
            val root = tag.getCompoundOrEmpty(ROOT)
            root.remove(key)
            if (root.isEmpty) tag.remove(ROOT) else tag.put(ROOT, root)
        }
    }
}
