package de.miraculixx.mchallenge.fabric.client.display

import net.minecraft.client.gui.GuiGraphicsExtractor

/** Colored pixel border around the screen that fades out */
object ScreenBorder {
    private const val LEVELS = 5
    private var color = 0
    private var strength = 0f
    private var start = 0L
    private var duration = 1L

    val visible get() = strength > 0 && now() - start < duration

    fun flash(color: Int, strength: Float, duration: Long) {
        if (visible && this.strength > strength) return
        this.color = color
        this.strength = if (calmFlashes) strength * 0.4f else strength
        this.duration = duration
        start = now()
    }

    fun clear() {
        strength = 0f
    }

    internal fun render(graphics: GuiGraphicsExtractor) {
        if (!visible) return
        val level = LEVELS - (stepped(start, duration) * LEVELS).toInt()
        if (level > 0) graphics.sprite("overlay/border", 0, 0, graphics.guiWidth(), graphics.guiHeight(), argb(color, strength * level / LEVELS))
    }
}
