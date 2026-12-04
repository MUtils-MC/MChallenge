package de.miraculixx.mchallenge.fabric.client.mods.worldChanging

import de.miraculixx.mchallenge.fabric.client.tr
import de.miraculixx.mchallenge.fabric.mods.worldChanging.BlockChoices
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.*
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout
import net.minecraft.client.gui.layouts.LinearLayout
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack

/** Esc opens the pause menu, this screen comes back afterwards */
class LowVisionScreen(private val challenge: LowVisionClient) : Screen(tr("fabric.lowVision.title", challenge.amount.value.toString())) {
    private val layout = HeaderAndFooterLayout(this, 60, 33)
    private val stacks = BlockChoices.all.keys.map { ItemStack(it) }
    private var search = ""
    private var grid: Grid? = null
    private lateinit var count: StringWidget
    private lateinit var confirm: Button

    override fun init() {
        layout.removeChildren()
        val header = layout.addToHeader(LinearLayout.vertical().spacing(4))
        header.defaultCellSetting().alignHorizontallyCenter()
        header.addChild(StringWidget(title, font))
        header.addChild(StringWidget(tr("fabric.lowVision.hint").copy().withStyle(ChatFormatting.GRAY), font))
        header.addChild(EditBox(font, 200, 20, tr("fabric.menu.search")).apply {
            setHint(tr("fabric.menu.search"))
            value = search
            setResponder {
                search = it
                fill()
            }
        })

        val footer = layout.addToFooter(LinearLayout.horizontal().spacing(8))
        footer.defaultCellSetting().alignVerticallyMiddle()
        count = footer.addChild(StringWidget(40, 20, Component.empty(), font))
        confirm = footer.addChild(Button.builder(tr("fabric.lowVision.confirm")) { challenge.confirm() }.width(100).build())

        layout.arrangeElements()
        layout.visitWidgets { addRenderableWidget(it) }
        grid = addRenderableWidget(Grid(minecraft, width, layout.contentHeight, layout.headerHeight))
        fill()
        updateFooter()
    }

    private fun fill() {
        val grid = grid ?: return
        val shown = stacks.filter { search.isBlank() || it.hoverName.string.contains(search, true) || BlockChoices.id(it.item).contains(search, true) }
        grid.replaceEntries(shown.chunked(grid.columns).map { row -> Row(row.map { Cell(it) }) })
        grid.setScrollAmount(0.0)
    }

    private fun toggle(item: Item) {
        if (!challenge.selected.remove(item) && challenge.selected.size < challenge.amount.value) challenge.selected.add(item)
        updateFooter()
    }

    private fun updateFooter() {
        val amount = challenge.amount.value
        count.message = Component.literal("${challenge.selected.size}/$amount")
        confirm.active = challenge.selected.size == amount && !challenge.paused
        confirm.setTooltip(if (challenge.paused) Tooltip.create(tr("fabric.lowVision.paused")) else null)
    }

    override fun tick() = updateFooter()
    override fun onClose() = minecraft.gui.setScreen(PauseScreen(true))
    override fun isPauseScreen() = false

    private class Grid(mc: Minecraft, width: Int, height: Int, y: Int) : ContainerObjectSelectionList<Row>(mc, width, height, y, CELL) {
        val columns = ((width - 40) / CELL).coerceIn(1, 18)
        override fun getRowWidth() = columns * CELL
    }

    private class Row(private val cells: List<Cell>) : ContainerObjectSelectionList.Entry<Row>() {
        override fun extractContent(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, hovered: Boolean, a: Float) {
            cells.forEachIndexed { i, cell ->
                cell.setPosition(contentX + i * CELL, contentY)
                cell.extractRenderState(graphics, mouseX, mouseY, a)
            }
        }

        override fun children() = cells
        override fun narratables() = cells
    }

    private inner class Cell(private val stack: ItemStack) : AbstractWidget(0, 0, CELL, CELL, stack.hoverName) {
        init {
            setTooltip(Tooltip.create(stack.hoverName))
        }

        override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
            val selected = stack.item in challenge.selected
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT, x + 1, y + 1, 18, 18)
            if (selected) graphics.fill(x + 2, y + 2, x + 18, y + 18, SELECTED_FILL)
            graphics.item(stack, x + 2, y + 2)
            if (isHovered) graphics.fill(x + 2, y + 2, x + 18, y + 18, HOVER)
            if (selected) graphics.outline(x, y, CELL, CELL, SELECTED)
        }

        override fun onClick(event: MouseButtonEvent, doubleClick: Boolean) = toggle(stack.item)
        override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)
    }

    private companion object {
        const val CELL = 20
        val SLOT: Identifier = Identifier.withDefaultNamespace("container/slot")
        const val HOVER = 0x80FFFFFF.toInt()
        const val SELECTED = 0xFF3FCF7A.toInt()
        const val SELECTED_FILL = 0x603FCF7A
    }
}
