package de.miraculixx.mchallenge.fabric.client.display

import de.miraculixx.mchallenge.fabric.display.CueData
import de.miraculixx.mchallenge.fabric.display.DisplayData
import de.miraculixx.mchallenge.fabric.network.ChallengeChannels
import de.miraculixx.mutils.fabric.client.ClientNetwork
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor

/** Plates are top centered, boss bars move below them */
object ClientDisplays {
    private const val TOP = 2
    private val plates = LinkedHashMap<String, Plate>()
    private var height = 0

    val shown get() = plates.values.filter { !it.leaving }.map { it.data }
    var lastCue: CueData? = null
        private set

    internal fun register() {
        ClientNetwork.receive(ChallengeChannels.DISPLAY) { show(it) }
        ClientNetwork.receive(ChallengeChannels.DISPLAY_HIDE) { id ->
            plates[id]?.takeIf { !it.leaving }?.let {
                it.hide()
                HudSound.HIDE.play()
            }
        }
        ClientNetwork.receive(ChallengeChannels.CUE) { cue(it) }
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ -> clear() }
        HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, hudId("border")) { graphics, _ -> ScreenBorder.render(graphics) }
        HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR) { bossBar ->
            HudElement { graphics, delta ->
                graphics.pose().pushMatrix()
                graphics.pose().translate(0f, height.toFloat())
                bossBar.extractRenderState(graphics, delta)
                graphics.pose().popMatrix()
            }
        }
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, hudId("displays")) { graphics, _ -> render(graphics) }
    }

    private fun show(data: DisplayData) {
        val plate = plates[data.id]
        if (plate != null && !plate.leaving) return plate.update(data)
        plates[data.id] = Plate(data)
        HudSound.SHOW.play()
    }

    private fun cue(data: CueData) {
        lastCue = data
        val style = CueStyle.of(data.cue)
        style.sound.play()
        ScreenBorder.flash(style.color, 0.9f, 800)
        plates[data.display]?.hit(data.text, style)
        if (style.hurts) Minecraft.getInstance().player?.animateHurt(0f)
    }

    private fun clear() {
        plates.clear()
        ScreenBorder.clear()
        lastCue = null
        height = 0
    }

    private fun render(graphics: GuiGraphicsExtractor) {
        plates.values.removeIf { it.gone }
        val font = Minecraft.getInstance().font
        var y = TOP
        plates.values.forEach { y += it.render(graphics, font, y) }
        height = if (plates.isEmpty()) 0 else y
    }
}
