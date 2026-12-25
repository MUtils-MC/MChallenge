package de.miraculixx.mchallenge.fabric.client.display

import de.miraculixx.mutils.fabric.client.ui.uiSprite
import de.miraculixx.mchallenge.fabric.display.DisplayData
import de.miraculixx.mchallenge.fabric.utils.native
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import kotlin.math.roundToInt

/** Small plate at the top left with icons and a short text, for rules that are always on. Slides in from the left */
class Badge(data: DisplayData) : HudPlate(data) {
    private var text = data.text.native()
    private var icons = icons(data)

    override val corner = true

    override fun changed(old: DisplayData, new: DisplayData) {
        text = new.text.native()
        if (new.icons != old.icons || new.icon != old.icon) icons = icons(new)
    }

    override fun render(graphics: GuiGraphicsExtractor, font: Font, top: Int): Int {
        val textWidth = font.width(text).let { if (it > 0) it + 5 else 0 }
        // Without text the last socket ends on the inner outline of the plate, so no splitter shows after it
        val width = if (textWidth > 0) 4 + icons.size * 21 + textWidth + 1 else 3 + icons.size * 21
        val x = LEFT - ((width + LEFT) * slide).roundToInt() + shake()
        renderMarker(graphics, font, x + width + 2, top + 4)
        graphics.uiSprite("plate/$state", x, top, width, HEIGHT)
        icons.forEachIndexed { i, icon ->
            val left = x + 2 + i * 21
            graphics.uiSprite("plate/socket", left, top + 2, 20, 20)
            if (textWidth == 0 && i == icons.lastIndex) graphics.fill(left + 19, top + 2, left + 20, top + 22, argb(OUTLINE))
            icon.render(graphics, left + 2, top + 4)
            if (data.crossed) graphics.sprite("icon/cross", left + 10, top + 12, 9, 9)
        }
        if (textWidth > 0) graphics.text(font, text, x + 4 + icons.size * 21, top + 8, textColor)
        hitFlash()?.let { graphics.uiSprite("plate/flash", x, top, width, HEIGHT, it) }
        return HEIGHT + 2
    }

    private companion object {
        const val HEIGHT = 24
        const val LEFT = 2
        const val OUTLINE = 0x17121F
        fun icons(data: DisplayData) = (data.icons.ifEmpty { listOfNotNull(data.icon) }).map { HudIcon(it) }
    }
}
