package de.miraculixx.mchallenge.fabric.client.display

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.resources.Identifier
import net.minecraft.util.Util

object HudColors {
    const val RED = 0xE8364A
    const val AMBER = 0xFFB02E
    const val GREEN = 0x3FCF7A
    const val BLUE = 0x3FA7FF
    const val WHITE = 0xFFFFFF
    const val TEXT = 0xF4EFFA
    const val TEXT_WARN = 0xFFE08A
    const val TEXT_CRITICAL = 0xFF8A8F
    const val TEXT_PAUSED = 0xB5AEC6
}

/** Length of one animation frame in ms. Everything moves in whole pixels and 20 times per second */
const val FRAME = 50L

fun hudId(path: String): Identifier = Identifier.fromNamespaceAndPath("mchallenge", path)
fun now() = Util.getMillis()

/** 0 to 1, in steps of [FRAME] */
fun stepped(since: Long, duration: Long) = ((now() - since) / FRAME * FRAME / duration.toFloat()).coerceIn(0f, 1f)
fun argb(color: Int, alpha: Float = 1f) = ((alpha * 255).toInt().coerceIn(0, 255) shl 24) or color

fun GuiGraphicsExtractor.sprite(path: String, x: Int, y: Int, width: Int, height: Int, color: Int = -1) =
    blitSprite(RenderPipelines.GUI_TEXTURED, hudId(path), x, y, width, height, color)

/** The accessibility options of the game also count for our effects */
val calmFlashes: Boolean get() = Minecraft.getInstance().options.hideLightningFlash().get()
val calmMotion: Boolean get() = Minecraft.getInstance().options.screenEffectScale().get() == 0.0
