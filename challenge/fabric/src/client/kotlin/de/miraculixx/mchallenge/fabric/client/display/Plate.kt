package de.miraculixx.mchallenge.fabric.client.display

import de.miraculixx.mutils.fabric.client.ui.uiSprite
import de.miraculixx.mchallenge.fabric.display.DisplayData
import de.miraculixx.mchallenge.fabric.display.Urgency
import de.miraculixx.mchallenge.fabric.display.formatTime
import de.miraculixx.mchallenge.fabric.utils.native
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import kotlin.math.max
import kotlin.math.roundToInt

/** Title plate with icon, text, time and bar. A marker pops out on its right side */
class Plate(data: DisplayData) : HudPlate(data) {
    private var text: Component = data.text.native()
    private var note: Component? = data.note?.native()
    private var time = data.seconds?.let { formatTime(it) }
    private var icon = HudIcon(data.icon)

    private var barFrom = data.progress
    private var barTo = data.progress
    private var barStart = 0L
    private var barDuration = 1L
    private var tickAt = 0L

    private val bar get() = barFrom + (barTo - barFrom) * ((now() - barStart) / barDuration.toFloat()).coerceIn(0f, 1f)

    init {
        aimBar()
    }

    override fun changed(old: DisplayData, new: DisplayData) {
        text = new.text.native()
        note = new.note?.native()
        time = new.seconds?.let { formatTime(it) }
        if (new.icon != icon.id) icon = HudIcon(new.icon)
        aimBar()
        if (!new.paused && new.seconds != old.seconds) react(old, new)
    }

    private fun react(old: DisplayData, new: DisplayData) {
        val seconds = new.seconds ?: return
        if (new.urgency == Urgency.WARN && old.urgency == Urgency.CALM) {
            tickAt = now()
            HudSound.WARN.play()
        }
        if (new.urgency != Urgency.CRITICAL || seconds <= 0) return
        tickAt = now()
        if (seconds > LAST) return HudSound.TICK.play(1f + 0.5f * (1 - seconds / 10f))
        HudSound.TICK_LAST.play(1f + 0.15f * (LAST - seconds))
        ScreenBorder.flash(HudColors.RED, 0.35f, 500)
    }

    // A countdown already moves to the next second, so the bar is empty exactly when the time is up
    private fun aimBar() {
        val current = bar
        val seconds = data.seconds
        val target = if (seconds == null || seconds <= 0 || data.paused) data.progress else data.progress * (seconds - 1) / seconds
        barFrom = current
        barTo = if (data.paused && seconds != null) current else target
        barDuration = if (target > current) REFILL else if (seconds != null) 1000 else 250
        barStart = now()
    }

    override fun render(graphics: GuiGraphicsExtractor, font: Font, top: Int): Int {
        val timeWidth = time?.let { font.width(it) + 8 } ?: 0
        val content = max(font.width(text) + timeWidth + 8, note?.let { font.width(it) + 17 } ?: 0)
        val width = max(MIN_WIDTH, 28 + content) / 2 * 2
        val x = (graphics.guiWidth() - width) / 2 + shake()
        val y = top - ((HEIGHT + top) * slide).roundToInt()
        renderMarker(graphics, font, (graphics.guiWidth() + width) / 2 + 2, y + 5)

        graphics.uiSprite("plate/$state", x, y, width, HEIGHT)
        tickFlash()?.let { graphics.uiSprite("plate/flash", x, y, width, HEIGHT, it) }
        graphics.uiSprite("plate/socket", x + 4, y + 4, 20, 20)
        val beat = if (!calmMotion && now() - tickAt < 2 * FRAME) -1 else 0
        icon.render(graphics, x + 6, y + 6 + beat)

        graphics.text(font, text, x + 28, y + if (note == null) 6 else 4, argb(HudColors.TEXT))
        time?.let { graphics.text(font, it, x + width - 7 - font.width(it), y + 6 + beat, textColor) }

        val barWidth = width - 35
        val note = note
        if (note != null) {
            graphics.uiSprite("bar/track", x + 28, y + 14, barWidth, 11)
            graphics.text(font, note, x + 28 + (barWidth - font.width(note)) / 2, y + 16, argb(HudColors.TEXT_PAUSED))
        } else renderBar(graphics, x, y, barWidth)

        hitFlash()?.let { graphics.uiSprite("plate/flash", x, y, width, HEIGHT, it) }
        return HEIGHT + 2
    }

    private fun renderBar(graphics: GuiGraphicsExtractor, x: Int, y: Int, barWidth: Int) {
        graphics.uiSprite("bar/track", x + 28, y + 17, barWidth, 7)
        val filled = ((barWidth - 2) * bar).roundToInt()
        if (filled > 0) graphics.uiSprite("bar/$state", x + 29, y + 18, filled, 5)
        if (filled > 1 && !data.paused) graphics.uiSprite("bar/tip", x + 27 + filled, y + 18, 2, 5)
    }

    private fun tickFlash(): Int? {
        val tick = now() - tickAt
        if (tickAt == 0L || tick >= 4 * FRAME) return null
        return argb(if (state == "warn") HudColors.TEXT_WARN else HudColors.RED, 0.6f * flashStrength * (1 - tick / FRAME / 4f))
    }

    companion object {
        const val HEIGHT = 28
        private const val MIN_WIDTH = 150
        private const val REFILL = 450L
        private const val LAST = 3
    }
}
