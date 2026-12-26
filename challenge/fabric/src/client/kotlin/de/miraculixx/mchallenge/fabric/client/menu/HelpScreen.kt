package de.miraculixx.mchallenge.fabric.client.menu

import de.miraculixx.mutils.fabric.client.ui.*
import com.mojang.blaze3d.platform.InputConstants
import de.miraculixx.mchallenge.fabric.client.iconOf
import de.miraculixx.mchallenge.fabric.client.itemOf
import de.miraculixx.mchallenge.fabric.client.tr
import de.miraculixx.mchallenge.fabric.client.trLines
import de.miraculixx.mchallenge.fabric.command.CommandHelp
import de.miraculixx.mchallenge.fabric.command.HelpEntry
import de.miraculixx.mchallenge.fabric.command.HelpGroup
import de.miraculixx.mchallenge.fabric.network.ChallengeChannels
import de.miraculixx.mutils.fabric.client.ClientNetwork
import de.miraculixx.mutils.fabric.root
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.ChatScreen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.MouseButtonInfo
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import kotlin.math.ceil

/** All commands the player can use, every group starts closed. Left click opens the details of a card, right click writes the command into the chat */
class HelpScreen(private val admin: Boolean) : MenuScreen(tr("fabric.help.title")) {
    private val expanded = mutableSetOf<String>()
    private val collapsed = HelpGroup.entries.mapTo(mutableSetOf()) { it.name }
    private var grid: CardGrid? = null

    override fun init() {
        val t = theme
        val margin = ChallengeScreen.MARGIN
        val left = margin + 7
        val top = margin + 7
        val right = width - margin - 7
        val icon = ItemStack(Items.KNOWLEDGE_BOOK)
        addRenderableOnly(Renderable { graphics ->
            graphics.sprite(t.panel, margin, margin, width - 2 * margin, height - 2 * margin)
            graphics.sprite(t.slot, left, top + 1)
            graphics.item(icon, left + 1, top + 2)
            graphics.text(font, title, left + 22, top + 6, t.colors.label, t.colors.labelShadow)
        })

        val root = minecraft.connection?.commandSuggestions()?.root
        val shown = CommandHelp.entries.filter { (!it.admin || admin) && root != null && it.availableIn(root, null) }.groupBy { it.group }
        val scroll = grid?.scrollAmount() ?: 0.0
        val grid = CardGrid(left, top + 26, right - left, height - margin - 7 - top - 26, right - left, baseHeight(), collapsed) {}
        this.grid = addRenderableWidget(grid)
        grid.show(HelpGroup.entries.mapNotNull { group ->
            val entries = shown[group] ?: return@mapNotNull null
            CardGrid.Group(group.name, tr("fabric.help.group.${group.name}"), itemOf(group.icon), entries.map { HelpCard(it) })
        })
        grid.setScrollAmount(scroll)
    }

    private fun suggest(entry: HelpEntry) = minecraft.gui.setScreen(ChatScreen(entry.suggestion, false))

    override fun isPauseScreen() = false

    /** Usage and short description, the details of complex commands open below on a left click */
    private inner class HelpCard(private val entry: HelpEntry) : AbstractWidget(0, 0, 0, baseHeight(), Component.literal("/" + entry.usage)), FlexCard {
        private val icon = iconOf(entry.icon)
        private val description = tr("fabric.help.cmd.${entry.key}.n").string
        private val details = if (entry.details) trLines("fabric.help.cmd.${entry.key}.l").string.split('\n') else emptyList()
        private var wrappedWidth = -1
        private var wrapped = emptyList<String>()
        private var wrappedDetails = emptyList<Pair<String, Boolean>>()
        private val open get() = entry.key in expanded

        private fun wrap(width: Int) {
            if (wrappedWidth == width) return
            wrappedWidth = width
            val text = width - 27 - 18
            wrapped = if (compact) emptyList() else Small.wrap(font, description, text, 3)
            // Lines of the details keep their own start, so the name of an argument can get its color
            val all = if (compact) listOf(description) + details else details
            wrappedDetails = all.flatMap { line -> Small.wrap(font, line, width - 10, 4).mapIndexed { i, part -> part to (i == 0) } }
        }

        override fun heightFor(width: Int): Int {
            wrap(width)
            val closed = if (compact) baseHeight() else maxOf(baseHeight(), 17 + wrapped.size * Small.lineHeight + 4)
            return if (open) closed + 3 + wrappedDetails.size * Small.lineHeight + 4 else closed
        }

        override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor) {
            val t = theme
            wrap(width)
            val small = compact
            val slot = if (small) 2 else 4
            val closed = if (small) baseHeight() else maxOf(baseHeight(), 17 + wrapped.size * Small.lineHeight + 4)
            graphics.sprite(if (isHovered) t.cardHover else t.card, x, y, width, height)
            graphics.sprite(t.slot, x + slot, y + slot)
            graphics.item(icon, x + slot + 1, y + slot + 1)

            var textX = x + slot + 23
            val textY = if (small) y + (closed - 8) / 2 else y + 6
            graphics.text(font, "/", textX, textY, t.colors.name, t.colors.cardShadow)
            textX += font.width("/")
            for (token in entry.usage.split(' ')) {
                graphics.text(font, token, textX, textY, if (entry.isArgument(token)) t.colors.argument else t.colors.name, t.colors.cardShadow)
                textX += font.width("$token ")
            }
            if (entry.details) {
                val arrow = if (open) t.icons.down else t.icons.right
                graphics.sprite(arrow, right - 8 - (arrow.width + 1) / 2, textY + 4 - arrow.height / 2, color = if (isHovered) t.colors.selected else t.colors.arrow)
            }
            wrapped.forEachIndexed { i, line -> Small.text(graphics, font, line, x + 27, y + 17 + i * Small.lineHeight, t.colors.desc, t.colors.cardShadow) }

            if (open) {
                graphics.sprite(t.divider, x + 5, y + closed, width - 10, 1)
                wrappedDetails.forEachIndexed { i, (line, first) -> detail(graphics, line, first, y + closed + 4 + i * Small.lineHeight) }
            }
            if (isHovered) tooltip(graphics, graphics.mouseX(), graphics.mouseY())
        }

        /** The argument before ": " in the color of arguments */
        private fun detail(graphics: GuiGraphicsExtractor, line: String, first: Boolean, lineY: Int) {
            val t = theme
            val split = line.indexOf(": ")
            if (!first || split < 0) return Small.text(graphics, font, line, x + 5, lineY, t.colors.desc, t.colors.cardShadow)
            val name = line.substring(0, split + 1)
            Small.text(graphics, font, name, x + 5, lineY, t.colors.argument, t.colors.cardShadow)
            Small.text(graphics, font, line.substring(split + 1), x + 5 + ceil(font.width(name) * Small.scale).toInt(), lineY, t.colors.desc, t.colors.cardShadow)
        }

        private fun tooltip(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
            val lines = mutableListOf(message)
            lines += font.splitter.splitLines(description, 200, Style.EMPTY).map { Component.literal(it.getString(Int.MAX_VALUE)).withStyle(ChatFormatting.GRAY) }
            if (entry.details) lines += hint(if (open) "fabric.help.hintLess" else "fabric.help.hintMore")
            lines += hint("fabric.help.hintSuggest")
            val style = theme.tooltip
            if (style == null) graphics.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY)
            else graphics.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY, style)
        }

        private fun hint(key: String): Component = tr(key).copy().withStyle(ChatFormatting.DARK_GRAY)

        override fun isValidClickButton(buttonInfo: MouseButtonInfo) =
            buttonInfo.button() == InputConstants.MOUSE_BUTTON_LEFT || buttonInfo.button() == InputConstants.MOUSE_BUTTON_RIGHT

        override fun onClick(event: MouseButtonEvent, doubleClick: Boolean) {
            when {
                event.button() == InputConstants.MOUSE_BUTTON_RIGHT -> suggest(entry)
                entry.details -> {
                    if (!expanded.remove(entry.key)) expanded += entry.key
                    grid?.arrange()
                }
            }
        }

        override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)
    }

    companion object {
        fun baseHeight() = if (compact) 22 else maxOf(26, 17 + Small.lineHeight + 4)

        internal fun register() = ClientNetwork.receive(ChallengeChannels.HELP) { admin ->
            Minecraft.getInstance().gui.setScreen(HelpScreen(admin))
        }
    }
}
