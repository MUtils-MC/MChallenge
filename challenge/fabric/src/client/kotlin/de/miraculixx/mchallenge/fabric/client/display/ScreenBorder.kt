package de.miraculixx.mchallenge.fabric.client.display

import net.minecraft.client.gui.GuiGraphicsExtractor

/** Colored pixel border around the screen that fades out, or stays while it is held */
object ScreenBorder {
    private const val LEVELS = 5
    private const val HOLD = 150L
    private var color = 0
    private var strength = 0f
    private var start = 0L
    private var duration = 1L
    private var heldColor = 0
    private var heldStrength = 0f
    private var heldUntil = 0L

    val visible get() = strength > 0 && now() - start < duration
    val held get() = heldStrength > 0 && now() < heldUntil

    fun flash(color: Int, strength: Float, duration: Long) {
        if (visible && this.strength > strength) return
        this.color = color
        this.strength = if (calmFlashes) strength * 0.4f else strength
        this.duration = duration
        start = now()
    }

    /** Call every tick to keep it, it goes away by itself shortly after the last call. [strength] snaps to whole steps */
    fun hold(color: Int, strength: Float) {
        heldColor = color
        heldStrength = (strength * LEVELS).toInt() / LEVELS.toFloat() * if (calmFlashes) 0.4f else 1f
        heldUntil = now() + HOLD
    }

    fun clear() {
        strength = 0f
        heldStrength = 0f
    }

    internal fun render(graphics: GuiGraphicsExtractor) {
        if (held) graphics.sprite("overlay/border", 0, 0, graphics.guiWidth(), graphics.guiHeight(), argb(heldColor, heldStrength))
        if (!visible) return
        val level = LEVELS - (stepped(start, duration) * LEVELS).toInt()
        if (level > 0) graphics.sprite("overlay/border", 0, 0, graphics.guiWidth(), graphics.guiHeight(), argb(color, strength * level / LEVELS))
    }
}
