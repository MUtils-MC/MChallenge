package de.miraculixx.mutils.fabric.client.ui

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

/** Screen with panels and texts that are no widgets, drawn behind all widgets */
abstract class MenuScreen(title: Component) : Screen(title) {
    private val decorations = mutableListOf<Renderable>()

    protected fun addRenderableOnly(renderable: Renderable) {
        decorations += renderable
    }

    override fun clearWidgets() {
        super.clearWidgets()
        decorations.clear()
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor) {
        decorations.forEach { it.extractRenderState(graphics) }
        super.extractRenderState(graphics)
    }
}
