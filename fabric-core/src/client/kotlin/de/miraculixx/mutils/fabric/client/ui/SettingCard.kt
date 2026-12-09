package de.miraculixx.mutils.fabric.client.ui

import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack

/** Card of one setting: icon, name, two lines of [description] and the [control] on the right */
class SettingCard(name: Component, private val icon: ItemStack, private val description: String, private val control: AbstractWidget) :
    AbstractWidget(0, 0, width(), height(), name), WithControls {
    private val font get() = Minecraft.getInstance().font
    private val flat = description.replace('\n', ' ')
    private var wrapped = emptyList<String>()
    private var wrappedWidth = -1
    override val controls = listOf(control)

    override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
        val t = theme
        val controlWidth = CONTROL
        val slot = if (compact) 3 else 4
        graphics.sprite(t.card, x, y, width, height)
        graphics.sprite(t.slot, x + slot, y + slot)
        graphics.item(icon, x + slot + 1, y + slot + 1)
        val textWidth = width - 27 - controlWidth - 8
        graphics.text(font, cut(font, message.string, textWidth), x + slot + 23, if (compact) y + (height - 8) / 2 else y + 6, t.colors.name, t.colors.cardShadow)
        if (!compact) {
            if (wrappedWidth != width) {
                wrapped = Small.wrap(font, flat, textWidth, 2)
                wrappedWidth = width
            }
            wrapped.forEachIndexed { i, line -> Small.text(graphics, font, line, x + 27, y + 17 + i * Small.lineHeight, t.colors.desc, t.colors.cardShadow) }
        }
        control.setPosition(right - controlWidth - (if (compact) 2 else 5), y + (height - control.height) / 2)
        control.extractRenderState(graphics, mouseX, mouseY, a)
        if (isHovered && !control.isHovered) {
            graphics.themeTooltip(font, listOf(message) + description.split('\n').map { Component.literal(it).withStyle(ChatFormatting.GRAY) }, mouseX, mouseY)
        }
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean) = false
    override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)

    companion object {
        const val CONTROL = 90

        fun width() = if (compact) 200 else 220

        /** Name and two lines of description, never lower than the control with a small border. Compact cards only show the name */
        fun height() = if (compact) 24 else maxOf(28, 17 + 2 * Small.lineHeight + 2)
    }
}
