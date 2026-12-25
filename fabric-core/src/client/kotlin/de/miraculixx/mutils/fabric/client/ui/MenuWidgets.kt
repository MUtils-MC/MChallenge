package de.miraculixx.mutils.fabric.client.ui

import com.mojang.blaze3d.platform.cursor.CursorTypes
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.components.AbstractSliderButton
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.input.InputWithModifiers
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.sounds.SoundManager
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt

private val font get() = Minecraft.getInstance().font

/** Button of the theme. [centered] false puts icon and text on the left, like the buttons of the sidebar */
class MenuButton(
    width: Int, message: Component, var icon: Sprite? = null, private val centered: Boolean = true, private val label: Boolean = true,
    var color: () -> Int = { theme.colors.text }, press: () -> Unit
) : Button(0, 0, width, 20, message, { press() }, { it.get() }) {
    var selected: () -> Boolean = { false }

    override fun extractContents(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
        val t = theme
        graphics.sprite(if (!active) t.buttonOff else if (selected() || isHoveredOrFocused) t.buttonHover else t.button, x, y, width, height)
        val color = if (!active) t.colors.textOff else if (selected()) t.colors.selected else color()
        val icon = icon
        val iconWidth = icon?.let { it.width + 3 } ?: 0
        val text = if (label) cut(font, message.string, width - 12 - iconWidth) else ""
        var left = if (!label && icon != null) x + (width - icon.width) / 2 else if (centered) x + (width - iconWidth - font.width(text)) / 2 else x + 5
        if (icon != null) {
            graphics.sprite(icon, left, y + (height - icon.height) / 2, color = color)
            left += iconWidth
        }
        if (label) graphics.text(font, text, left, y + 6, color, true)
    }

    override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)
}

/** One choice of a group, only one can be selected */
class MenuRadio(message: Component, private val selected: () -> Boolean, private val pick: () -> Unit) :
    AbstractButton(0, 0, 14 + font.width(message), 11, message) {
    override fun onPress(input: InputWithModifiers) = pick()

    override fun extractContents(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
        val t = theme
        graphics.sprite(if (selected()) t.radioOn else if (isHoveredOrFocused) t.radioHover else t.radio, x, y)
        graphics.text(font, message, x + 13, y + 1, t.colors.label, t.colors.labelShadow)
    }

    override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)
}

/** Text field with a search icon. Position and size are the ones of the whole field */
class SearchField(font: Font, x: Int, y: Int, width: Int, hint: Component) : EditBox(font, x + 19, y + 6, width - 23, 10, hint) {
    init {
        isBordered = false
        setHint(hint)
    }

    override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
        val t = theme
        graphics.sprite(if (isFocused) t.fieldFocus else t.field, x - 19, y - 6, width + 23, 20)
        graphics.sprite(t.icons.search, x - 15, y - 2)
        super.extractWidgetRenderState(graphics, mouseX, mouseY, a)
    }

    override fun isMouseOver(mouseX: Double, mouseY: Double) = visible && mouseX >= x - 19 && mouseX < x + width + 4 && mouseY >= y - 6 && mouseY < y + 14
}

/** Slider of the theme. Sends the value when the mouse is released or a key moved it */
class MenuSlider(
    width: Int, private val unit: String, start: Double, private val min: Double, private val max: Double, private val step: Double,
    private val digits: Int = 0, private val onChange: (Double) -> Unit
) : AbstractSliderButton(0, 0, width, 20, Component.empty(), if (max > min) ((start - min) / (max - min)).coerceIn(0.0, 1.0) else 0.0) {
    private var current = start

    init {
        updateMessage()
    }

    override fun updateMessage() {
        message = Component.literal("%.${digits}f".format(java.util.Locale.ROOT, current) + unit)
    }

    override fun applyValue() {
        val steps = ((max - min) * value / step).roundToInt()
        current = ((min + steps * step).coerceIn(min, max) * 1000).roundToInt() / 1000.0
        updateMessage()
    }

    override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
        val t = theme
        graphics.sprite(if (isActive && isFocused && !canChangeValue) t.sliderFocus else t.slider, x, y, width, height)
        val handle = if (isActive && (isHovered || canChangeValue)) t.handleHover else t.handle
        graphics.sprite(handle, x + (value * (width - handle.width)).toInt(), y, handle.width, height)
        val text = message.string
        graphics.text(font, text, x + (width - font.width(text)) / 2, y + 6, if (active) t.colors.text else t.colors.textOff, true)
    }

    override fun onRelease(event: MouseButtonEvent) {
        super.onRelease(event)
        onChange(current)
    }

    override fun keyPressed(event: KeyEvent) = super.keyPressed(event).also { if (it) onChange(current) }
}

/** Text field of the theme. [onChange] gets every change, [onSubmit] the value when Enter is pressed */
class MenuField(
    font: Font, width: Int, hint: Component, start: String, maxLength: Int = 64, private val onSubmit: (String) -> Unit = {}, onChange: (String) -> Unit = {}
) : EditBox(font, 0, 0, width - 8, 10, hint) {
    init {
        isBordered = false
        setMaxLength(maxLength)
        setHint(hint)
        value = start
        moveCursorToStart(false)
        setResponder(onChange)
    }

    // Position and height are the ones of the whole field, the text inside has a border of 4 and 6 pixels
    override fun setPosition(x: Int, y: Int) = super.setPosition(x + 4, y + 6)
    override fun getHeight() = 20

    override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
        val t = theme
        graphics.sprite(if (isFocused) t.fieldFocus else t.field, x - 4, y - 6, width + 8, 20)
        super.extractWidgetRenderState(graphics, mouseX, mouseY, a)
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        if (event.isConfirmation) {
            onSubmit(value)
            return true
        }
        return super.keyPressed(event)
    }

    override fun isMouseOver(mouseX: Double, mouseY: Double) = visible && mouseX >= x - 4 && mouseX < x + width + 4 && mouseY >= y - 6 && mouseY < y + 14
}

/**
 * Slider with two handles for a range. A handle moves one end, the middle moves both, a click outside jumps the nearest end there.
 * Each end stays in its own limits and [low] never gets above [high]. Sends both values when the mouse is released
 */
class MenuRangeSlider(
    width: Int, private val unit: String, private var low: Double, private var high: Double,
    private val lowLimits: ClosedFloatingPointRange<Double>, private val highLimits: ClosedFloatingPointRange<Double>, private val step: Double,
    private val digits: Int = 0, private val onChange: (Double, Double) -> Unit
) : AbstractWidget(0, 0, width, 20, Component.empty()) {
    private enum class Part { LOW, HIGH, BOTH }

    private val from = minOf(lowLimits.start, highLimits.start)
    private val to = maxOf(lowLimits.endInclusive, highLimits.endInclusive)
    private var part: Part? = null
    private var anchor = 0.0
    private var startLow = 0.0
    private var startHigh = 0.0

    init {
        updateMessage()
    }

    private fun updateMessage() {
        message = Component.literal("${format(low)} - ${format(high)}")
    }

    private fun format(v: Double) = "%.${digits}f".format(java.util.Locale.ROOT, v) + unit

    private fun pos(v: Double) = x + (if (to > from) (v - from) / (to - from) * (width - HANDLE) else 0.0).toInt()

    private fun valueAt(mouseX: Double) = from + ((mouseX - x - HANDLE / 2) / (width - HANDLE)).coerceIn(0.0, 1.0) * (to - from)

    private fun snap(v: Double, limits: ClosedFloatingPointRange<Double>) =
        round((limits.start + ((v - limits.start) / step).roundToInt() * step).coerceIn(limits))

    private fun round(v: Double) = (v * 1000).roundToInt() / 1000.0

    private fun partAt(mouseX: Double): Part {
        val l = pos(low)
        val h = pos(high)
        val onLow = mouseX >= l && mouseX < l + HANDLE
        val onHigh = mouseX >= h && mouseX < h + HANDLE
        return when {
            onLow && onHigh -> if (mouseX < (l + h + HANDLE) / 2.0) Part.LOW else Part.HIGH
            onLow || mouseX < l -> Part.LOW
            onHigh || mouseX >= h + HANDLE -> Part.HIGH
            else -> Part.BOTH
        }
    }

    private fun drag(mouseX: Double) {
        val v = valueAt(mouseX)
        when (part) {
            Part.LOW -> low = snap(v, lowLimits).coerceAtMost(high)
            Part.HIGH -> high = snap(v, highLimits).coerceAtLeast(low)
            Part.BOTH -> {
                val min = maxOf(lowLimits.start - startLow, highLimits.start - startHigh)
                val max = minOf(lowLimits.endInclusive - startLow, highLimits.endInclusive - startHigh)
                val delta = (((v - anchor) / step).roundToInt() * step).coerceIn(min, max.coerceAtLeast(min))
                low = round(startLow + delta)
                high = round(startHigh + delta)
            }
            null -> return
        }
        updateMessage()
    }

    override fun onClick(event: MouseButtonEvent, doubleClick: Boolean) {
        part = partAt(event.x())
        anchor = valueAt(event.x())
        startLow = low
        startHigh = high
        if (part != Part.BOTH) drag(event.x())
    }

    override fun onDrag(event: MouseButtonEvent, dragX: Double, dragY: Double) = drag(event.x())

    override fun onRelease(event: MouseButtonEvent) {
        if (part == null) return
        part = null
        super.playDownSound(Minecraft.getInstance().soundManager)
        onChange(low, high)
    }

    override fun playDownSound(soundManager: SoundManager) {}

    override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
        val t = theme
        val l = pos(low)
        val h = pos(high)
        val hover = part ?: if (isHovered) partAt(mouseX.toDouble()) else null
        graphics.sprite(t.slider, x, y, width, height)
        graphics.sprite(t.button, l, y, maxOf(h + HANDLE - l, HANDLE), height)
        graphics.sprite(if (hover == Part.LOW || hover == Part.BOTH) t.handleHover else t.handle, l, y, HANDLE, height)
        graphics.sprite(if (hover == Part.HIGH || hover == Part.BOTH) t.handleHover else t.handle, h, y, HANDLE, height)
        val text = message.string
        graphics.text(font, text, x + (width - font.width(text)) / 2, y + 6, if (active) t.colors.text else t.colors.textOff, true)
        if (isHovered) graphics.requestCursor(if (part != null) CursorTypes.RESIZE_EW else CursorTypes.POINTING_HAND)
    }

    override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)

    private companion object {
        const val HANDLE = 8
    }
}
