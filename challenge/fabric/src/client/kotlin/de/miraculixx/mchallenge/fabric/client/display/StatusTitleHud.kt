package de.miraculixx.mchallenge.fabric.client.display

import de.miraculixx.mchallenge.fabric.display.StatusTitle
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.data.AtlasIds

/** The big word in the middle of the screen: white flash, drops in, stays, fades out in steps */
object StatusTitleHud {
    private const val FLASH = 100L
    private const val DROP = 150L
    private const val FADE_AT = 3200L
    private const val DURATION = 4000L
    private const val FADE_STEPS = 6
    private const val GAP = 24
    private var title: StatusTitle? = null
    private var start = 0L

    val shown get() = title?.takeIf { now() - start < DURATION }

    fun show(title: StatusTitle) {
        this.title = title
        start = now()
        ScreenBorder.flash(title.color, 0.6f, 600)
    }

    fun clear() {
        title = null
    }

    internal fun render(graphics: GuiGraphicsExtractor) {
        val title = shown ?: return
        val age = (now() - start) / FRAME * FRAME
        val sprite = Minecraft.getInstance().atlasManager.getAtlasOrThrow(AtlasIds.GUI).getSprite(hudId(title.sprite)).contents()
        val width = sprite.width()
        val height = sprite.height()
        val drop = if (calmMotion || age >= DROP) 0 else ((DROP - age) / FRAME).toInt() * 2
        val x = (graphics.guiWidth() - width) / 2
        val y = graphics.guiHeight() / 2 - GAP - height - drop
        val alpha = if (age < FADE_AT) 1f else 1f - ((age - FADE_AT) * FADE_STEPS / (DURATION - FADE_AT)).toInt() / FADE_STEPS.toFloat()
        val path = if (age < FLASH && !calmFlashes) "${title.sprite}_flash" else title.sprite
        graphics.sprite(path, x, y, width, height, argb(HudColors.WHITE, alpha))
    }
}
