package de.miraculixx.mchallenge.fabric.mods.force

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.display.formatTime
import de.miraculixx.mchallenge.fabric.utils.ItemData
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mcommons.text.*
import de.miraculixx.mutils.fabric.event.InventoryChangeEvent
import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.serialization.builtins.serializer
import net.kyori.adventure.text.format.NamedTextColor
import net.minecraft.core.component.DataComponents
import net.minecraft.nbt.CompoundTag
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.ItemLore
import kotlin.random.Random

/**
 * Every item disappears some time after a player got it
 */
class ItemDecay(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val total = ctx.int("time") * 20
    private val startId = Random.nextInt()
    private val clock = ctx.globalState("clock", Int.serializer(), 0)
    private val display = ctx.display("next", "comparator")
    private var ticks = 0
    private val changed = HashSet<ServerPlayer>()

    init {
        ctx.globalState("total", Int.serializer(), total)
        ctx.globalState("id", Int.serializer(), startId)
        ctx.listen<InventoryChangeEvent> { changed.add(it.player) }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) { display.show(it.player) }
        ctx.task(1, 1) {
            changed.forEach { player -> player.containerMenu.slots.forEach { tag(it.item) } }
            changed.clear()
            if (++ticks % 20 != 0) return@task
            clock.value = ticks
            ctx.players.forEach { check(it) }
            ctx.server.allLevels.forEach { level -> level.allEntities.filterIsInstance<ItemEntity>().filter { (end(it.item) ?: Int.MAX_VALUE) <= ticks }.forEach { it.discard() } }
            update()
        }
        display.updateEach { player ->
            val (stack, end) = items(player).mapNotNull { stack -> end(stack)?.let { stack to it } }.minByOrNull { it.second } ?: return@updateEach null
            val left = (end - ticks).coerceAtLeast(0)
            DisplayContent(player.locale.msg("event.itemDecay.time"), left / total.toFloat(), (left + 19) / 20, icon = ItemPools.id(stack.item))
        }
    }

    override fun stop() = ctx.players.forEach { player ->
        items(player).forEach { stack ->
            if (ItemData.get(stack, KEY)?.getBooleanOr("lore", false) == true) stack.remove(DataComponents.LORE)
            ItemData.remove(stack, KEY)
        }
    }

    private fun update() = ctx.players.forEach { display.show(it) }

    private fun items(player: ServerPlayer) = player.containerMenu.slots.map { it.item } + player.containerMenu.carried

    /** The tick it disappears, null if it has no time of this start */
    private fun end(stack: ItemStack) = ItemData.get(stack, KEY)?.takeIf { it.getIntOr("id", 0) == startId }?.getIntOr("end", 0)

    private fun tag(stack: ItemStack) {
        if (stack.isEmpty || end(stack) != null) return
        ItemData.set(stack, KEY, CompoundTag().apply {
            putInt("id", startId)
            putInt("end", ticks + total)
        })
    }

    private fun check(player: ServerPlayer) {
        val menu = player.containerMenu
        val held = player.inventory.selectedItem
        var lost = 0
        menu.slots.forEach { slot ->
            val stack = slot.item
            if (stack.isEmpty) return@forEach
            val end = end(stack) ?: return@forEach tag(stack)
            if (end <= ticks) {
                lost += stack.count
                slot.set(ItemStack.EMPTY)
            } else lore(player, stack, end, stack === held)
        }
        if (!menu.carried.isEmpty && (end(menu.carried) ?: Int.MAX_VALUE) <= ticks) {
            lost += menu.carried.count
            menu.carried = ItemStack.EMPTY
        }
        if (lost > 0) display.cue(player, Cue.LOSS, "-$lost", SoundEvents.ITEM_BREAK)
    }

    // Players with the mod see a bar instead. A changed held item would play the equip animation every second
    private fun lore(player: ServerPlayer, stack: ItemStack, end: Int, held: Boolean) {
        val data = ItemData.get(stack, KEY) ?: return
        val ours = data.getBooleanOr("lore", false)
        if (CoreNetwork.hasMod(player)) {
            if (ours) {
                stack.remove(DataComponents.LORE)
                ItemData.set(stack, KEY, data.apply { remove("lore") })
            }
            return
        }
        if (!ours && stack.has(DataComponents.LORE)) return
        val locale = player.locale
        val left = (end - ticks) / 20
        val time = if (held) cmp(locale.msgString("event.itemDecay.paused"), cError, italic = true)
        else cmp(formatTime(left), if (left <= 30) NamedTextColor.RED else if (left <= 120) NamedTextColor.YELLOW else NamedTextColor.GREEN)
        if (held && ours && data.getBooleanOr("held", false)) return
        stack.set(DataComponents.LORE, ItemLore(listOf((cmp(locale.msgString("event.itemDecay.time"), cHighlight) + cmp(" » ") + time).native())))
        ItemData.set(stack, KEY, data.apply {
            putBoolean("lore", true)
            putBoolean("held", held)
        })
    }

    companion object {
        const val KEY = "decay"
    }
}
