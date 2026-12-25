package de.miraculixx.mutils.fabric.client.render

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.util.ARGB
import net.minecraft.world.item.ItemStack

/** Marks on items in every slot, only for the own player. Call everything on the client thread! */
object ItemMarks {
    /**
     * @param color of the corner mark, null for none
     * @param bar 0 to 1, a bar at the top of the slot in [barColor]
     */
    data class Mark(val color: Int? = null, val bar: Float? = null, val barColor: Int = color ?: -1)

    private const val OUTLINE = 0xFF17121F.toInt()
    private val sources = LinkedHashMap<String, (ItemStack) -> Mark?>()

    fun set(source: String, mark: (ItemStack) -> Mark?) {
        sources[source] = mark
    }

    fun remove(source: String) {
        sources.remove(source)
    }

    internal fun register() = ClientPlayConnectionEvents.DISCONNECT.register { _, client -> client.execute { sources.clear() } }

    @JvmStatic
    fun render(graphics: GuiGraphicsExtractor, stack: ItemStack, x: Int, y: Int) {
        if (sources.isEmpty() || stack.isEmpty) return
        sources.values.forEach { source ->
            val mark = source(stack) ?: return@forEach
            mark.bar?.let { bar(graphics, x, y, it.coerceIn(0f, 1f), ARGB.opaque(mark.barColor)) }
            mark.color?.let { corner(graphics, x, y, ARGB.opaque(it)) }
        }
    }

    // Like the bar of the durability, but at the top
    private fun bar(graphics: GuiGraphicsExtractor, x: Int, y: Int, progress: Float, color: Int) {
        graphics.fill(x + 2, y + 1, x + 15, y + 3, OUTLINE)
        val width = (progress * 13).toInt()
        if (width > 0) graphics.fill(x + 2, y + 1, x + 2 + width, y + 2, color)
    }

    /** A small triangle in the top left corner with an outline */
    private fun corner(graphics: GuiGraphicsExtractor, x: Int, y: Int, color: Int) {
        for (row in 0 until 5) graphics.fill(x, y + row, x + 5 - row, y + row + 1, OUTLINE)
        for (row in 0 until 3) graphics.fill(x, y + row, x + 3 - row, y + row + 1, color)
    }
}
