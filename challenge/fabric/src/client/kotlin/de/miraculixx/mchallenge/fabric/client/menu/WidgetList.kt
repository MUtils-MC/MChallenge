package de.miraculixx.mchallenge.fabric.client.menu

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.ContainerObjectSelectionList
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack

/** Rows with an icon, a name and widgets on the right side */
class WidgetList(mc: Minecraft, width: Int, height: Int, y: Int) : ContainerObjectSelectionList<WidgetList.Row>(mc, width, height, y, 25) {
    class Row(private val icon: ItemStack, private val name: Component, private val tooltip: Tooltip?, private val widgets: List<AbstractWidget>) : Entry<Row>() {
        override fun extractContent(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, hovered: Boolean, a: Float) {
            val mc = Minecraft.getInstance()
            graphics.item(icon, contentX, contentYMiddle - 8)
            graphics.text(mc.font, name, contentX + 22, contentYMiddle - 4, -1)
            var x = contentX + contentWidth
            widgets.asReversed().forEach {
                x -= it.width
                it.setPosition(x, contentYMiddle - it.height / 2)
                it.extractRenderState(graphics, mouseX, mouseY, a)
                x -= 4
            }
            if (hovered && tooltip != null && mouseX < x) graphics.setTooltipForNextFrame(tooltip.toCharSequence(mc), mouseX, mouseY)
        }

        override fun children() = widgets
        override fun narratables() = widgets
    }

    override fun getRowWidth() = minOf(400, width - 30)
}
