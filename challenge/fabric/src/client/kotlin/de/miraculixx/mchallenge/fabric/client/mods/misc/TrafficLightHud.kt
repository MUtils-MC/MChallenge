package de.miraculixx.mchallenge.fabric.client.mods.misc

import de.miraculixx.mchallenge.fabric.client.display.*
import de.miraculixx.mchallenge.fabric.display.DisplayData
import de.miraculixx.mchallenge.fabric.display.Urgency
import de.miraculixx.mchallenge.fabric.mods.misc.TrafficLight
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import kotlin.math.roundToInt

/** A traffic light instead of the title plate. Red left, green right, the lit lamp flashes when it switches */
class TrafficLightHud(data: DisplayData) : HudPlate(data) {
    private var switchedAt = 0L

    override fun changed(old: DisplayData, new: DisplayData) {
        if (new.urgency != old.urgency) switchedAt = now()
    }

    override fun render(graphics: GuiGraphicsExtractor, font: Font, top: Int): Int {
        val x = (graphics.guiWidth() - WIDTH) / 2 + shake()
        val switched = now() - switchedAt
        val beat = if (!calmMotion && switchedAt != 0L && switched < 2 * FRAME) -1 else 0
        val y = top - ((HEIGHT + top) * slide).roundToInt() + beat
        renderMarker(graphics, font, x + WIDTH + 2, y + 4)
        graphics.sprite("traffic_light/housing", x, y, WIDTH, HEIGHT)
        val (lamp, slot) = when (data.urgency) {
            Urgency.CRITICAL -> "red" to 0
            Urgency.WARN -> "yellow" to 1
            Urgency.CALM -> "green" to 2
        }
        val lampX = x + 4 + slot * 20
        val tint = if (data.paused) argb(HudColors.TEXT_PAUSED) else -1
        graphics.sprite("traffic_light/$lamp", lampX, y + 4, 16, 16, tint)
        if (switchedAt != 0L && switched < 2 * FRAME && !data.paused) graphics.sprite("traffic_light/lamp_flash", lampX, y + 4, 16, 16, argb(HudColors.WHITE, 0.8f * flashStrength))
        hitFlash()?.let { graphics.sprite("traffic_light/flash", x, y, WIDTH, HEIGHT, it) }
        return HEIGHT + 2
    }

    companion object {
        private const val WIDTH = 64
        private const val HEIGHT = 24

        fun register() = ClientDisplays.look(TrafficLight.LOOK, ::TrafficLightHud)
    }
}
