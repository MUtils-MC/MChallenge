package de.miraculixx.mtimer.fabric.client

import de.miraculixx.mcommons.serializer.miniMessage
import de.miraculixx.mtimer.data.TimerDesign
import de.miraculixx.mtimer.data.TimerDesignPart
import de.miraculixx.mtimer.data.TimerFormat
import de.miraculixx.mtimer.data.TimerPresets
import de.miraculixx.mtimer.fabric.TimerChannels
import de.miraculixx.mtimer.fabric.TimerHudState
import de.miraculixx.mtimer.fabric.native
import de.miraculixx.mutils.fabric.client.ClientNetwork
import de.miraculixx.mutils.fabric.client.ui.uiId
import de.miraculixx.mutils.fabric.client.ui.uiSprite
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents
import net.minecraft.util.Util
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/** The look of a timer on a plate, used by the HUD and by the previews of the menu */
class TimerPlate {
    private var cached = ""
    private var text: Component = Component.empty()
    private var flashAt = 0L
    private var lastSecond = -1L

    fun text(part: TimerDesignPart, time: Long, animator: Float): Component {
        val raw = TimerFormat.miniMessage(part, time.milliseconds, animator)
        if (raw != cached) {
            cached = raw
            text = runCatching { miniMessage.deserialize(raw).native() }.getOrElse { Component.literal(raw) }
        }
        return text
    }

    fun flash() {
        flashAt = Util.getMillis()
    }

    /** A countdown in its last seconds flashes and ticks once per second, like the plates of the challenges */
    fun countdown(time: Long, running: Boolean, countUp: Boolean, sound: Boolean) {
        val second = (time + 999) / 1000
        if (!running || countUp || second > CRITICAL || second == lastSecond) {
            lastSecond = second
            return
        }
        lastSecond = second
        if (second <= 0) return
        flash()
        if (sound) Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT.value(), 1f + 0.08f * (CRITICAL - second), 0.4f))
    }

    fun state(running: Boolean, countUp: Boolean, time: Long) = when {
        !running -> "paused"
        countUp -> "normal"
        time <= CRITICAL * 1000 -> "critical"
        time <= WARN * 1000 -> "warn"
        else -> "normal"
    }

    /** @return the width of the plate */
    fun render(graphics: GuiGraphicsExtractor, font: Font, text: Component, state: String, centerX: Int, y: Int): Int {
        val width = max(MIN_WIDTH, font.width(text) + 14) / 2 * 2
        val x = centerX - width / 2
        graphics.uiSprite("plate/$state", x, y, width, HEIGHT)
        graphics.text(font, text, x + (width - font.width(text) + 1) / 2, y + 5, TEXT, true)
        val flash = Util.getMillis() - flashAt
        if (flash < FLASH) graphics.uiSprite("plate/flash", x, y, width, HEIGHT, ((0.6f * (1 - flash / FLASH.toFloat()) * 255).toInt() shl 24) or FLASH_COLOR[state].let { it ?: 0xFFFFFF })
        return width
    }

    companion object {
        const val HEIGHT = 18
        const val MIN_WIDTH = 40
        const val CRITICAL = 10
        const val WARN = 30
        private const val FLASH = 200L
        private const val TEXT = 0xFFF4EFFA.toInt()
        private val FLASH_COLOR = mapOf("critical" to 0xE8364A, "warn" to 0xFFB02E)
        val sample: TimerDesign get() = TimerPresets.CLASSIC.design
    }
}

/**
 * The timer above the hotbar, where the game shows the action bar. Messages of the action bar move up while it is shown.
 * The server only sends changes, the time counts on here
 */
object TimerHud {
    var state: TimerHudState? = null
        private set
    /** The last visible state, it stays on screen while the plate slides out */
    private var shown: TimerHudState? = null
    var time = 0L
        private set
    private var animator = 0f
    private val plate = TimerPlate()
    private var shownAt = 0L
    private var hiddenAt = 0L

    val visible get() = state?.visible == true

    fun register() {
        ClientNetwork.receive(TimerChannels.HUD) { receive(it) }
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ ->
            state = null
            shown = null
        }
        ClientTickEvents.END_CLIENT_TICK.register { tick(it) }
        // Before the hotbar, so it slides out behind it
        HudElementRegistry.attachElementBefore(VanillaHudElements.HOTBAR, uiId("mtimer_timer")) { graphics, _ -> render(graphics) }
        HudElementRegistry.replaceElement(VanillaHudElements.OVERLAY_MESSAGE) { message ->
            HudElement { graphics, delta ->
                val lift = lift()
                graphics.pose().pushMatrix()
                graphics.pose().translate(0f, -lift.toFloat())
                message.extractRenderState(graphics, delta)
                graphics.pose().popMatrix()
            }
        }
    }

    private fun receive(new: TimerHudState) {
        val old = state
        if (new.visible && old?.visible != true) shownAt = Util.getMillis()
        if (!new.visible && old?.visible == true) hiddenAt = Util.getMillis()
        if (old != null && new.visible && old.running != new.running) plate.flash()
        state = new
        if (!new.visible) return
        shown = new
        time = new.time
        animator = new.animator
    }

    private fun tick(mc: Minecraft) {
        val state = state?.takeIf { it.visible } ?: return
        if (mc.isPaused) return
        val design = state.design ?: return
        animator = TimerFormat.animate(animator, part(design, state.running).animationSpeed)
        if (!state.running) return
        time = (time + if (state.countUp) 50 else -50).coerceAtLeast(0)
        plate.countdown(time, true, state.countUp, state.visible)
    }

    private fun part(design: TimerDesign, running: Boolean) = (if (running) design.running else design.idle) ?: TimerPresets.error.running!!

    /** Pixels the action bar moves up, slides with the plate */
    private fun lift(): Int {
        val slide = slide()
        return if (slide >= 1f) 0 else ((TimerPlate.HEIGHT + 2) * (1 - slide)).roundToInt()
    }

    /** 0 shown, 1 gone below the hotbar */
    private fun slide(): Float {
        val now = Util.getMillis()
        val calm = Minecraft.getInstance().options.screenEffectScale().get() == 0.0
        return if (visible) {
            if (calm) 0f else 1 - ((now - shownAt) / 50 * 50 / SLIDE.toFloat()).coerceIn(0f, 1f)
        } else {
            if (calm || shown == null) 1f else ((now - hiddenAt) / 50 * 50 / SLIDE.toFloat()).coerceIn(0f, 1f)
        }
    }

    private fun render(graphics: GuiGraphicsExtractor) {
        val state = (if (visible) state else shown) ?: return
        val design = state.design ?: return
        val slide = slide()
        if (slide >= 1f) return
        val font = Minecraft.getInstance().font
        val text = plate.text(part(design, state.running), time, animator)
        val y = graphics.guiHeight() - BOTTOM - TimerPlate.HEIGHT + ((BOTTOM - 22 + TimerPlate.HEIGHT) * slide).roundToInt()
        plate.render(graphics, font, text, plate.state(state.running, state.countUp, time), graphics.guiWidth() / 2, y)
    }

    /** Bottom of the plate above the bottom of the screen: like the action bar, above hearts and armor */
    private const val BOTTOM = 59
    private const val SLIDE = 250L
}
