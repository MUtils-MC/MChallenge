package de.miraculixx.mchallenge.fabric.client.menu

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractContainerWidget
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack

/** Card that draws further widgets on top of itself, like the control of a setting */
interface WithControls {
    val controls: List<AbstractWidget>
}

/** Card whose height depends on its width or state, like an opened help card */
interface FlexCard {
    fun heightFor(width: Int): Int
}

/**
 * Collapsible groups of cards in a grid with a scrollbar. Cards are as wide as possible, at least [minWidth].
 * [collapsed] holds the ids of closed groups and is changed by clicks on the headers
 */
class CardGrid(
    x: Int, y: Int, width: Int, height: Int, private val minWidth: Int, private val cardHeight: Int,
    private val collapsed: MutableSet<String>, private val onScroll: (Double) -> Unit
) : AbstractContainerWidget(x, y, width, height, Component.empty(), ScrollbarSettings(theme.scroller.id, theme.scrollerOff.id, theme.inset.id, 14, 15, 20, false)) {
    /** @param name null shows the cards without a header */
    class Group(val id: String, val name: Component?, val icon: ItemStack, val cards: List<AbstractWidget>)

    private class Placed(val widget: AbstractWidget, val left: Int, val top: Int)

    private var groups = emptyList<Group>()
    private var placed = emptyList<Placed>()
    private var total = 0
    private val gap = if (compact) 3 else GAP
    private val header = if (compact) 16 else HEADER
    var empty: Component = Component.empty()

    fun show(groups: List<Group>) {
        this.groups = groups
        arrange()
    }

    /** Places the cards again, for cards that changed their height */
    fun arrange() {
        val inner = width - 2 - scrollbarWidth() - 2 * PAD
        val columns = ((inner + gap) / (minWidth + gap)).coerceAtLeast(1)
        val cardWidth = (inner - gap * (columns - 1)) / columns
        val rowWidth = columns * cardWidth + gap * (columns - 1)
        val result = mutableListOf<Placed>()
        var top = PAD
        for (group in groups) {
            if (group.name != null) {
                result += Placed(Header(group).apply { setSize(rowWidth, header) }, PAD, top)
                top += header
            }
            if (group.name == null || group.id !in collapsed) {
                group.cards.chunked(columns).forEach { row ->
                    val heights = row.map { (it as? FlexCard)?.heightFor(cardWidth) ?: cardHeight }
                    row.forEachIndexed { i, card ->
                        card.setSize(cardWidth, heights[i])
                        result += Placed(card, PAD + i * (cardWidth + gap), top)
                    }
                    top += heights.max() + gap
                }
            }
            top += 2
        }
        placed = result
        total = top + PAD
        refreshScrollAmount()
        place()
    }

    private fun place() = placed.forEach { it.widget.setPosition(x + 1 + it.left, y + 1 + it.top - scrollAmount().toInt()) }

    /** Opens the group of [card] and scrolls until it is in the middle */
    fun scrollTo(card: AbstractWidget, group: String) {
        if (collapsed.remove(group)) arrange()
        val top = placed.firstOrNull { it.widget === card }?.top ?: return
        setScrollAmount(top - (height - cardHeight) / 2.0)
    }

    override fun setScrollAmount(scrollAmount: Double) {
        super.setScrollAmount(scrollAmount)
        onScroll(scrollAmount())
    }

    override fun contentHeight() = total + 2
    override fun scrollerHeight() = theme.scroller.height
    override fun scrollRate() = 20.0

    override fun children(): List<GuiEventListener> = placed.flatMap { p -> (p.widget as? WithControls)?.controls.orEmpty() + p.widget }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean) = isMouseOver(event.x(), event.y()) && super.mouseClicked(event, doubleClick)

    override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
        val t = theme
        graphics.sprite(t.inset, x, y, width, height)
        place()
        graphics.enableScissor(x + 1, y + 1, right - scrollbarWidth(), bottom - 1)
        for (p in placed) {
            if (p.widget.bottom >= y && p.widget.y <= bottom) p.widget.extractRenderState(graphics, mouseX, mouseY, a)
        }
        if (placed.isEmpty()) {
            val font = Minecraft.getInstance().font
            graphics.text(font, empty, x + (width - scrollbarWidth() - font.width(empty)) / 2, y + 20, t.colors.label, t.colors.labelShadow)
        }
        graphics.disableScissor()
        extractScrollbar(graphics, mouseX, mouseY)
    }

    override fun extractScrollbar(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        val t = theme
        val left = right - scrollbarWidth()
        graphics.fill(left, y + 1, left + 1, bottom - 1, t.colors.separator)
        val max = maxScrollAmount()
        val top = if (max == 0) y + 1 else y + 1 + ((height - 2 - t.scroller.height) * scrollAmount() / max).toInt()
        graphics.sprite(if (max == 0) t.scrollerOff else t.scroller, left + 1, top)
    }

    override fun updateWidgetNarration(output: NarrationElementOutput) {}

    private inner class Header(private val group: Group) : AbstractWidget(0, 0, 0, header, group.name ?: Component.empty()) {
        override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
            val t = theme
            val font = Minecraft.getInstance().font
            val open = group.id !in collapsed
            val arrow = if (open) t.icons.down else t.icons.right
            val middle = y + height / 2
            graphics.sprite(arrow, x + 1 + (9 - arrow.width) / 2, middle - arrow.height / 2, color = if (isHovered) t.colors.selected else t.colors.arrow)
            graphics.item(group.icon, x + 11, middle - 8)
            graphics.text(font, message, x + 30, middle - 4, if (isHovered) t.colors.selected else t.colors.header, true)
            var left = x + 30 + font.width(message) + 4
            val count = group.cards.size.toString()
            graphics.text(font, count, left, middle - 4, t.colors.count, true)
            left += font.width(count) + 5
            left += left % 2
            if (left < right - 1) graphics.sprite(t.divider, left, middle, right - 1 - left, 1)
        }

        override fun onClick(event: MouseButtonEvent, doubleClick: Boolean) {
            if (!collapsed.remove(group.id)) collapsed += group.id
            arrange()
        }

        override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)
    }

    companion object {
        const val PAD = 5
        const val GAP = 5
        const val HEADER = 20
    }
}
