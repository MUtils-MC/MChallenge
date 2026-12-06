package de.miraculixx.mchallenge.fabric.client.menu

import de.miraculixx.challenge.api.settings.*
import de.miraculixx.mchallenge.fabric.client.iconOf
import de.miraculixx.mchallenge.fabric.client.itemOf
import de.miraculixx.mchallenge.fabric.client.tr
import de.miraculixx.mchallenge.fabric.client.trLines
import de.miraculixx.mchallenge.fabric.network.MenuActionType
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.modules.challenges.flatten
import de.miraculixx.mchallenge.modules.challenges.setText
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import kotlin.math.roundToInt

/** Settings of one challenge. Back returns to the list, Esc closes the menu and opens this screen again next time */
class SettingsScreen(private val parent: ChallengeScreen, private val challenge: Challenges) : Screen(tr("items.ch.${challenge.name}.n")), MenuView {
    private val defaults = challenge.getDefaultSettings()
    private val settings = defaults.flatten()
    private var shown = emptyMap<String, String>()
    private val memory get() = ClientMenu.memory

    override fun init() {
        if (memory.settings != challenge) {
            memory.settings = challenge
            memory.settingsScroll = 0.0
            memory.settingsCollapsed.clear()
        }
        shown = ClientMenu.get(challenge)?.values ?: emptyMap()
        shown.forEach { (path, value) -> settings[path]?.setText(value) }

        val t = theme
        val margin = ChallengeScreen.MARGIN
        val left = margin + 7
        val top = margin + 7
        val right = width - margin - 7
        val icon = iconOf(challenge.icon)
        addRenderableOnly(Renderable { graphics, _, _, _ ->
            graphics.sprite(t.panel, margin, margin, width - 2 * margin, height - 2 * margin)
            graphics.sprite(t.slot, left + 24, top + 1)
            graphics.item(icon, left + 25, top + 2)
            graphics.text(font, title, left + 46, top + 6, t.colors.label, t.colors.labelShadow)
        })
        addRenderableWidget(MenuButton(20, CommonComponents.GUI_BACK, t.icons.back, label = false) { back() }).setPosition(left, top)
        val reset = tr("fabric.menu.reset")
        addRenderableWidget(MenuButton(font.width(reset) + 16, reset) { ClientMenu.send(MenuActionType.RESET, challenge) }).apply { setPosition(right - width, top) }

        val scroll = memory.settingsScroll
        val grid = CardGrid(left, top + 26, right - left, height - margin - 7 - top - 26, cardWidth(), cardHeight(), memory.settingsCollapsed) {
            memory.settingsScroll = it
        }
        grid.empty = tr("fabric.menu.noSettings")
        addRenderableWidget(grid)
        grid.show(settings.entries.filter { it.value !is ChallengeSectionSetting<*> }.groupBy { it.key.substringBefore('.', "") }.map { (section, entries) ->
            val cards = entries.mapNotNull { (path, setting) ->
                val key = "items.chS.${challenge.name}.${path.substringAfterLast('.')}"
                control(path, setting)?.let { SettingCard(tr("$key.n"), itemOf(setting.materialKey), trLines("$key.l").string, it) }
            }
            if (section.isEmpty()) CardGrid.Group("", null, ItemStack.EMPTY, cards)
            else CardGrid.Group(section, tr("items.chS.${challenge.name}.$section.n"), itemOf(defaults[section]?.materialKey), cards)
        }.filter { it.cards.isNotEmpty() })
        grid.setScrollAmount(scroll)
    }

    private fun control(path: String, setting: ChallengeSetting<*>): AbstractWidget? = when (setting) {
        is ChallengeIntSetting -> MenuSlider(CONTROL, setting.getUnit(), setting.getValue().toDouble(), setting.min.toDouble(), setting.max.toDouble(), setting.step.toDouble()) {
            send(path, it.roundToInt().toString())
        }
        is ChallengeDoubleSetting -> MenuSlider(CONTROL, setting.getUnit(), setting.getValue(), setting.min, setting.max, setting.step, 2) { send(path, it.toString()) }
        is ChallengeBoolSetting -> {
            var on = setting.getValue()
            lateinit var button: MenuButton
            button = MenuButton(CONTROL, onOff(on), color = { if (on) theme.colors.start else theme.colors.stop }) {
                on = !on
                button.message = onOff(on)
                send(path, on.toString())
            }
            button
        }
        is ChallengeEnumSetting -> {
            val options = setting.options
            var value = setting.getValue()
            lateinit var button: MenuButton
            button = MenuButton(CONTROL, Component.literal(value)) {
                value = options[(options.indexOf(value) + 1) % options.size]
                button.message = Component.literal(value)
                send(path, value)
            }
            button
        }
        is ChallengeSectionSetting<*> -> null
    }

    private fun send(path: String, value: String) {
        if (shown[path] == value) return
        shown = shown + (path to value)
        settings[path]?.setText(value)
        ClientMenu.send(MenuActionType.SET, challenge, path, value)
    }

    private fun onOff(on: Boolean) = if (on) CommonComponents.OPTION_ON else CommonComponents.OPTION_OFF

    private fun back() {
        memory.settings = null
        minecraft.gui.setScreen(parent)
        parent.refresh()
    }

    // Own changes come back from the server too, the widget must not be rebuilt while it is used
    override fun refresh() {
        if (ClientMenu.get(challenge)?.values != shown) rebuildWidgets()
    }

    override fun onClose() = back()

    override fun isPauseScreen() = false

    companion object {
        const val CONTROL = 90

        fun cardWidth() = if (compact) 200 else 220

        /** Name and two lines of description, never lower than the control with a small border. Compact cards only show the name */
        fun cardHeight() = if (compact) 24 else maxOf(28, 17 + 2 * Small.lineHeight + 2)
    }
}

/** Card of one setting: icon, name, two lines of [description] and the [control] on the right */
class SettingCard(name: Component, private val icon: ItemStack, private val description: String, private val control: AbstractWidget) :
    AbstractWidget(0, 0, SettingsScreen.cardWidth(), SettingsScreen.cardHeight(), name), WithControls {
    private val font get() = Minecraft.getInstance().font
    private val flat = description.replace('\n', ' ')
    private var wrapped = emptyList<String>()
    private var wrappedWidth = -1
    override val controls = listOf(control)

    override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
        val t = theme
        val controlWidth = SettingsScreen.CONTROL
        val slot = if (compact) 3 else 4
        graphics.sprite(t.card, x, y, width, height)
        graphics.sprite(t.slot, x + slot, y + slot)
        graphics.item(icon, x + slot + 1, y + slot + 1)
        val textWidth = width - 27 - controlWidth - 8
        graphics.text(font, cut(font, message.string, textWidth), x + slot + 23, if (compact) y + (height - 8) / 2 else y + 6, t.colors.name, t.colors.cardShadow)
        if (!compact) {
            if (wrappedWidth != width) {
                wrapped = Small.wrap(font, flat, textWidth, 2)
                wrappedWidth = width
            }
            wrapped.forEachIndexed { i, line -> Small.text(graphics, font, line, x + 27, y + 17 + i * Small.lineHeight, t.colors.desc, t.colors.cardShadow) }
        }
        control.setPosition(right - controlWidth - (if (compact) 2 else 5), y + (height - control.height) / 2)
        control.extractRenderState(graphics, mouseX, mouseY, a)
        if (isHovered && !control.isHovered) {
            val lines = listOf(message) + description.split('\n').map { Component.literal(it).withStyle(ChatFormatting.GRAY) }
            val style = t.tooltip
            if (style == null) graphics.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY)
            else graphics.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY, style)
        }
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean) = false
    override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)
}
