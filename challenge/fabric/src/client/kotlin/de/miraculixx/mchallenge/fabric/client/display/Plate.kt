package de.miraculixx.mchallenge.fabric.client.display

import de.miraculixx.mchallenge.fabric.client.itemOf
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
class Plate(data: DisplayData) {
    private class Marker(val text: String, val style: CueStyle, val start: Long = now())

    var data = data
        private set
    private var text: Component = data.text.native()
    private var note: Component? = data.note?.native()
    private var time = data.seconds?.let { formatTime(it) }
    private val sprite = data.icon?.takeIf { it.startsWith("mchallenge:") }?.substringAfter(':')
    private val item = itemOf(data.icon.takeIf { sprite == null })
    private var marker: Marker? = null

    private val shownAt = now()
    private var hiddenAt = 0L
    private var barFrom = data.progress
    private var barTo = data.progress
    private var barStart = 0L
    private var barDuration = 1L
    private var tickAt = 0L
    private var hitAt = 0L
    private var hitColor = HudColors.WHITE

    val leaving get() = hiddenAt != 0L
    val gone get() = leaving && now() - hiddenAt >= SLIDE
    private val bar get() = barFrom + (barTo - barFrom) * ((now() - barStart) / barDuration.toFloat()).coerceIn(0f, 1f)
    private val state get() = if (data.paused || data.note != null) "paused" else when (data.urgency) {
        Urgency.CALM -> "normal"
        Urgency.WARN -> "warn"
        Urgency.CRITICAL -> "critical"
    }

    init {
        aimBar()
    }

    fun update(new: DisplayData) {
        val old = data
        data = new
        text = new.text.native()
        note = new.note?.native()
        time = new.seconds?.let { formatTime(it) }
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

    fun hit(text: String?, style: CueStyle) {
        hitAt = now()
        hitColor = style.color
        if (text != null) marker = Marker(text, style)
    }

    fun hide() {
        if (!leaving) hiddenAt = now()
    }

    /** @return the used height */
    internal fun render(graphics: GuiGraphicsExtractor, font: Font, top: Int): Int {
        val slide = if (leaving) stepped(hiddenAt, SLIDE) else 1 - stepped(shownAt, SLIDE)
        val timeWidth = time?.let { font.width(it) + 8 } ?: 0
        val content = max(font.width(text) + timeWidth + 8, note?.let { font.width(it) + 17 } ?: 0)
        val width = max(MIN_WIDTH, 28 + content) / 2 * 2
        val x = (graphics.guiWidth() - width) / 2 + shake()
        val y = top - if (calmMotion) 0 else ((HEIGHT + top) * slide).roundToInt()
        renderMarker(graphics, font, (graphics.guiWidth() + width) / 2 + 2, y + 5)

        graphics.sprite("plate/$state", x, y, width, HEIGHT)
        tickFlash()?.let { graphics.sprite("plate/flash", x, y, width, HEIGHT, it) }
        graphics.sprite("plate/socket", x + 4, y + 4, 20, 20)
        val beat = if (!calmMotion && now() - tickAt < 2 * FRAME) -1 else 0
        if (sprite != null) graphics.sprite(sprite, x + 6, y + 6 + beat, 16, 16) else graphics.item(item, x + 6, y + 6 + beat)

        val color = argb(when (state) {
            "warn" -> HudColors.TEXT_WARN
            "critical" -> HudColors.TEXT_CRITICAL
            "paused" -> HudColors.TEXT_PAUSED
            else -> HudColors.TEXT
        })
        graphics.text(font, text, x + 28, y + if (note == null) 6 else 4, argb(HudColors.TEXT))
        time?.let { graphics.text(font, it, x + width - 7 - font.width(it), y + 6 + beat, color) }

        val barWidth = width - 35
        val note = note
        if (note != null) {
            graphics.sprite("bar/track", x + 28, y + 14, barWidth, 11)
            graphics.text(font, note, x + 28 + (barWidth - font.width(note)) / 2, y + 16, argb(HudColors.TEXT_PAUSED))
        } else renderBar(graphics, x, y, barWidth)

        hitFlash()?.let { graphics.sprite("plate/flash", x, y, width, HEIGHT, it) }
        return HEIGHT + 2
    }

    private fun renderBar(graphics: GuiGraphicsExtractor, x: Int, y: Int, barWidth: Int) {
        graphics.sprite("bar/track", x + 28, y + 17, barWidth, 7)
        val filled = ((barWidth - 2) * bar).roundToInt()
        if (filled > 0) graphics.sprite("bar/$state", x + 29, y + 18, filled, 5)
        if (filled > 1 && !data.paused) graphics.sprite("bar/tip", x + 27 + filled, y + 18, 2, 5)
    }

    private fun tickFlash(): Int? {
        val tick = now() - tickAt
        if (tickAt == 0L || tick >= 4 * FRAME) return null
        return argb(if (state == "warn") HudColors.TEXT_WARN else HudColors.RED, 0.6f * flashStrength * (1 - tick / FRAME / 4f))
    }

    private fun hitFlash(): Int? {
        val hit = now() - hitAt
        return when {
            hitAt == 0L || hit >= 8 * FRAME -> null
            hit < 2 * FRAME -> argb(HudColors.WHITE, 0.9f * flashStrength)
            else -> argb(hitColor, 0.7f * flashStrength * (1 - hit / FRAME / 8f))
        }
    }

    private val flashStrength get() = if (calmFlashes) 0.3f else 1f

    private fun shake() = if (hitAt == 0L || calmMotion) 0 else SHAKE.getOrElse(((now() - hitAt) / FRAME).toInt()) { 0 }

    private fun renderMarker(graphics: GuiGraphicsExtractor, font: Font, left: Int, y: Int) {
        val marker = marker ?: return
        val age = now() - marker.start
        val remaining = MARKER - age
        if (remaining <= 0) return
        // Blinks before it disappears
        if (remaining < 6 * FRAME && remaining / FRAME % 2 == 0L && !calmFlashes) return
        val x = left + if (calmMotion) 0 else POP.getOrElse((age / FRAME).toInt()) { 0 }
        graphics.sprite("plate/marker", x, y, font.width(marker.text) + 24, 17)
        graphics.sprite(marker.style.markerIcon, x + 6, y + 4, 9, 9)
        graphics.text(font, marker.text, x + 18, y + 5, argb(HudColors.TEXT))
    }

    companion object {
        const val HEIGHT = 28
        private const val MIN_WIDTH = 150
        private const val SLIDE = 250L
        private const val REFILL = 450L
        private const val MARKER = 2000L
        private const val LAST = 3
        private val SHAKE = intArrayOf(3, -3, 2, -2, 1, -1)
        private val POP = intArrayOf(-12, -6, 1, 3, 2, 1)
    }
}
