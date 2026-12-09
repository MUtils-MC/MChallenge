package de.miraculixx.mchallenge.fabric.mods.force

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mutils.fabric.event.InventoryChangeEvent
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.Item

/** Every change of the inventory counts, also crafting and taking items from chests */
class ItemHunt(ctx: ChallengeContext) : Hunt<Item>(ctx, "item_hunt", "ender_chest") {
    override val all get() = ItemPools.survival

    init {
        ctx.listen<InventoryChangeEvent> { if (it.item.item == target) found(it.player.plainTextName) }
    }

    override fun id(entry: Item) = ItemPools.id(entry)
    override fun name(entry: Item) = "<lang:${entry.descriptionId}>"
    override fun icon(entry: Item) = id(entry)

    // Someone may already carry the new target
    override fun targetChanged() {
        val target = target ?: return
        ctx.players.firstOrNull { it.has(target) }?.let { player -> ctx.session.scope.tasks.run(1) { if (this.target == target) found(player.plainTextName) } }
    }

    private fun ServerPlayer.has(item: Item) = inventory.contains { it.item == item }
}
