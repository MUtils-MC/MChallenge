package de.miraculixx.mchallenge.fabric.client.display

import de.miraculixx.mutils.fabric.client.ui.uiSprite
import de.miraculixx.mchallenge.fabric.client.itemOf
import de.miraculixx.mchallenge.fabric.display.DisplayData
import de.miraculixx.mchallenge.fabric.display.Urgency
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.PlayerFaceExtractor
import net.minecraft.client.resources.DefaultPlayerSkin
import java.util.*

/** One display on the HUD. Slides in and out, reacts to cues with a shake, a flash and a marker */
abstract class HudPlate(data: DisplayData) {
    private class Marker(val text: String, val style: CueStyle, val start: Long = now())

    var data = data
        private set
    private val shownAt = now()
    private var hiddenAt = 0L
    private var marker: Marker? = null
    protected var hitAt = 0L
        private set
    protected var hitColor = HudColors.WHITE
        private set

    /** Stacks at the top left instead of the top center */
    open val corner = false
    val leaving get() = hiddenAt != 0L
    val gone get() = leaving && now() - hiddenAt >= SLIDE

    /** 0 when fully shown, 1 when outside the screen */
    protected val slide get() = if (calmMotion) (if (gone) 1f else 0f) else if (leaving) stepped(hiddenAt, SLIDE) else 1 - stepped(shownAt, SLIDE)
    protected val state get() = if (data.paused || data.note != null) "paused" else when (data.urgency) {
        Urgency.CALM -> "normal"
        Urgency.WARN -> "warn"
        Urgency.CRITICAL -> "critical"
    }
    protected val textColor get() = argb(when (state) {
        "warn" -> HudColors.TEXT_WARN
        "critical" -> HudColors.TEXT_CRITICAL
        "paused" -> HudColors.TEXT_PAUSED
        else -> HudColors.TEXT
    })
    protected val flashStrength get() = if (calmFlashes) 0.3f else 1f

    fun update(new: DisplayData) {
        val old = data
        data = new
        changed(old, new)
    }

    protected open fun changed(old: DisplayData, new: DisplayData) = Unit

    open fun hit(text: String?, style: CueStyle) {
        hitAt = now()
        hitColor = style.color
        if (text != null) marker = Marker(text, style)
    }

    fun hide() {
        if (!leaving) hiddenAt = now()
    }

    /** @return the used height */
    abstract fun render(graphics: GuiGraphicsExtractor, font: Font, top: Int): Int

    protected fun shake() = if (hitAt == 0L || calmMotion) 0 else SHAKE.getOrElse(((now() - hitAt) / FRAME).toInt()) { 0 }

    /** White first, then the color of the cue */
    protected fun hitFlash(): Int? {
        val hit = now() - hitAt
        return when {
            hitAt == 0L || hit >= 8 * FRAME -> null
            hit < 2 * FRAME -> argb(HudColors.WHITE, 0.9f * flashStrength)
            else -> argb(hitColor, 0.7f * flashStrength * (1 - hit / FRAME / 8f))
        }
    }

    /** Pops out to the right of [left], stays, blinks and disappears */
    protected fun renderMarker(graphics: GuiGraphicsExtractor, font: Font, left: Int, y: Int) {
        val marker = marker ?: return
        val age = now() - marker.start
        val remaining = MARKER - age
        if (remaining <= 0) return
        if (remaining < 6 * FRAME && remaining / FRAME % 2 == 0L && !calmFlashes) return
        val x = left + if (calmMotion) 0 else POP.getOrElse((age / FRAME).toInt()) { 0 }
        graphics.uiSprite("plate/marker", x, y, font.width(marker.text) + 24, 17)
        graphics.sprite(marker.style.markerIcon, x + 6, y + 4, 9, 9)
        graphics.text(font, marker.text, x + 18, y + 5, argb(HudColors.TEXT))
    }

    companion object {
        const val SLIDE = 250L
        private const val MARKER = 2000L
        private val SHAKE = intArrayOf(3, -3, 2, -2, 1, -1)
        private val POP = intArrayOf(-12, -6, 1, 3, 2, 1)
    }
}

/** A 16x16 icon: `mchallenge:<sprite>`, `player:<uuid>` for a face, or an item */
class HudIcon(val id: String?) {
    private val sprite = id?.takeIf { it.startsWith("mchallenge:") }?.substringAfter(':')
    private val player = id?.takeIf { it.startsWith("player:") }?.let { runCatching { UUID.fromString(it.substringAfter(':')) }.getOrNull() }
    private val item = itemOf(id.takeIf { sprite == null && player == null })

    fun render(graphics: GuiGraphicsExtractor, x: Int, y: Int) = when {
        sprite != null -> graphics.sprite(sprite, x, y, 16, 16)
        player != null -> PlayerFaceExtractor.extractRenderState(graphics, skin(player), x, y, 16)
        else -> graphics.item(item, x, y)
    }

    private fun skin(uuid: UUID) = Minecraft.getInstance().connection?.getPlayerInfo(uuid)?.skin ?: DefaultPlayerSkin.get(uuid)
}
