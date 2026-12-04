package de.miraculixx.mchallenge.fabric.client.menu

import de.miraculixx.challenge.api.settings.*
import de.miraculixx.mchallenge.fabric.client.itemOf
import de.miraculixx.mchallenge.fabric.client.tr
import de.miraculixx.mchallenge.fabric.client.trLines
import de.miraculixx.mchallenge.fabric.network.MenuActionType
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.modules.challenges.asText
import de.miraculixx.mchallenge.modules.challenges.flatten
import de.miraculixx.mchallenge.modules.challenges.setText
import net.minecraft.client.gui.components.*
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout
import net.minecraft.client.gui.layouts.LinearLayout
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt

class SettingsScreen(private val parent: ChallengeScreen, private val challenge: Challenges) : Screen(tr("items.ch.${challenge.name}.n")), MenuView {
    private val settings = challenge.getDefaultSettings().flatten()
    private val layout = HeaderAndFooterLayout(this)
    private var shown = emptyMap<String, String>()

    override fun init() {
        shown = ClientMenu.get(challenge)?.values ?: emptyMap()
        shown.forEach { (path, value) -> settings[path]?.setText(value) }

        layout.removeChildren()
        layout.addTitleHeader(title, font)
        val footer = layout.addToFooter(LinearLayout.horizontal().spacing(6))
        footer.addChild(Button.builder(tr("fabric.menu.reset")) { ClientMenu.send(MenuActionType.RESET, challenge) }.width(100).build())
        footer.addChild(Button.builder(CommonComponents.GUI_DONE) { onClose() }.width(100).build())
        layout.arrangeElements()
        layout.visitWidgets { addRenderableWidget(it) }

        val list = addRenderableWidget(WidgetList(minecraft, width, layout.contentHeight, layout.headerHeight))
        list.replaceEntries(settings.mapNotNull { (path, setting) ->
            val key = "items.chS.${challenge.name}.${path.substringAfterLast('.')}"
            val section = path.substringBefore('.', "").takeIf { it.isNotEmpty() }
            val name = if (section == null) tr("$key.n") else tr("items.chS.${challenge.name}.$section.n").copy().append(" → ").append(tr("$key.n"))
            WidgetList.Row(itemOf(setting.materialKey), name, Tooltip.create(trLines("$key.l")), listOf(widget(path, setting) ?: return@mapNotNull null))
        })
        if (settings.isEmpty()) addRenderableWidget(StringWidget(0, height / 2 - 5, width, 10, tr("fabric.menu.noSettings"), font))
    }

    private fun widget(path: String, setting: ChallengeSetting<*>): AbstractWidget? = when (setting) {
        is ChallengeIntSetting -> Slider(setting.getUnit(), setting.getValue().toDouble(), setting.min.toDouble(), setting.max.toDouble(), setting.step.toDouble()) { send(path, it.roundToInt().toString()) }
        is ChallengeDoubleSetting -> Slider(setting.getUnit(), setting.getValue(), setting.min, setting.max, setting.step, 2) { send(path, it.toString()) }
        is ChallengeBoolSetting -> CycleButton.onOffBuilder(setting.getValue()).displayOnlyValue()
            .create(0, 0, 140, 20, Component.literal(path)) { _, value -> send(path, value.toString()) }
        is ChallengeEnumSetting -> CycleButton.builder<String>({ Component.literal(it) }, setting.getValue()).withValues(setting.options).displayOnlyValue()
            .create(0, 0, 140, 20, Component.literal(path)) { _, value -> send(path, value) }
        is ChallengeSectionSetting<*> -> null
    }

    private fun send(path: String, value: String) {
        if (shown[path] == value) return
        shown = shown + (path to value)
        ClientMenu.send(MenuActionType.SET, challenge, path, value)
    }

    // Own changes come back from the server too, the widget must not be rebuilt while it is used
    override fun refresh() {
        if (ClientMenu.get(challenge)?.values != shown) rebuildWidgets()
    }

    override fun onClose() {
        minecraft.gui.setScreen(parent)
        parent.refresh()
    }

    override fun isPauseScreen() = false

    private class Slider(
        private val unit: String, start: Double, private val min: Double, private val max: Double, private val step: Double,
        private val digits: Int = 0, private val onChange: (Double) -> Unit
    ) : AbstractSliderButton(0, 0, 140, 20, Component.empty(), if (max > min) ((start - min) / (max - min)).coerceIn(0.0, 1.0) else 0.0) {
        private var current = start

        init {
            updateMessage()
        }

        override fun updateMessage() {
            message = Component.literal("%.${digits}f$unitText".format(java.util.Locale.ROOT, current))
        }

        private val unitText get() = unit.replace("%", "%%")

        override fun applyValue() {
            val steps = Math.round((max - min) * value / step)
            current = (min + steps * step).coerceIn(min, max)
            current = Math.round(current * 1000) / 1000.0
            updateMessage()
        }

        override fun onRelease(event: MouseButtonEvent) {
            super.onRelease(event)
            onChange(current)
        }

        override fun keyPressed(event: KeyEvent) = super.keyPressed(event).also { if (it) onChange(current) }
    }
}
