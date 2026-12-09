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
import de.miraculixx.mutils.fabric.client.ui.*
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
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
        val grid = CardGrid(left, top + 26, right - left, height - margin - 7 - top - 26, SettingCard.width(), SettingCard.height(), memory.settingsCollapsed) {
            memory.settingsScroll = it
        }
        grid.empty = tr("fabric.menu.noSettings")
        addRenderableWidget(grid)
        grid.show(settings.entries.filter { it.value !is ChallengeSectionSetting<*> }.groupBy { it.key.substringBefore('.', "") }.map { (section, entries) ->
            val partners = entries.mapNotNull { partnerOf(it.key) }.toSet()
            val cards = entries.filter { it.key !in partners }.mapNotNull { (path, setting) ->
                partnerOf(path)?.let { return@mapNotNull rangeCard(path, it) }
                val key = "items.chS.${challenge.name}.${path.substringAfterLast('.')}"
                control(path, setting)?.let { SettingCard(tr("$key.n"), itemOf(setting.materialKey), trLines("$key.l").string, it) }
            }
            if (section.isEmpty()) CardGrid.Group("", tr("fabric.menu.general"), ItemStack(Items.BOOK), cards)
            else CardGrid.Group(section, tr("items.chS.${challenge.name}.$section.n"), itemOf(defaults[section]?.materialKey), cards)
        }.filter { it.cards.isNotEmpty() }.sortedBy { it.id.isEmpty() })
        grid.setScrollAmount(scroll)
    }

    /** Path of `maxX` next to [path] `minX` of the same type, both are shown as one range */
    private fun partnerOf(path: String): String? {
        val key = path.substringAfterLast('.')
        val rest = key.removePrefix("min")
        if (rest == key || rest.firstOrNull()?.isLowerCase() == true) return null
        val partner = path.dropLast(key.length) + "max" + rest
        return partner.takeIf { settings[it]?.javaClass == settings[path]?.javaClass }
    }

    // A pair named `min`/`max` takes name and icon of its section, `minDelay`/`maxDelay` the ones of `delay`
    private fun rangeCard(minPath: String, maxPath: String): SettingCard? {
        val section = minPath.substringBeforeLast('.', "")
        val name = minPath.substringAfterLast('.').removePrefix("min").replaceFirstChar { it.lowercase() }.ifEmpty { section.substringAfterLast('.') }
        val key = "items.chS.${challenge.name}.$name"
        val icon = (if (name == section.substringAfterLast('.')) defaults[section] else null) ?: settings[minPath]
        val control = when (val min = settings[minPath]) {
            is ChallengeIntSetting -> {
                val max = settings[maxPath] as ChallengeIntSetting
                MenuRangeSlider(SettingCard.CONTROL, min.getUnit(), min.getValue().toDouble(), max.getValue().toDouble(), min.min.toDouble()..min.max.toDouble(),
                    max.min.toDouble()..max.max.toDouble(), min.step.toDouble()) { low, high ->
                    send(minPath, low.roundToInt().toString())
                    send(maxPath, high.roundToInt().toString())
                }
            }
            is ChallengeDoubleSetting -> {
                val max = settings[maxPath] as ChallengeDoubleSetting
                MenuRangeSlider(SettingCard.CONTROL, min.getUnit(), min.getValue(), max.getValue(), min.min..min.max, max.min..max.max, min.step, 2) { low, high ->
                    send(minPath, low.toString())
                    send(maxPath, high.toString())
                }
            }
            else -> return null
        }
        return SettingCard(tr("$key.n"), itemOf(icon?.materialKey), trLines("$key.l").string, control)
    }

    private fun control(path: String, setting: ChallengeSetting<*>): AbstractWidget? = when (setting) {
        is ChallengeIntSetting -> MenuSlider(SettingCard.CONTROL, setting.getUnit(), setting.getValue().toDouble(), setting.min.toDouble(), setting.max.toDouble(), setting.step.toDouble()) {
            send(path, it.roundToInt().toString())
        }
        is ChallengeDoubleSetting -> MenuSlider(SettingCard.CONTROL, setting.getUnit(), setting.getValue(), setting.min, setting.max, setting.step, 2) { send(path, it.toString()) }
        is ChallengeBoolSetting -> {
            var on = setting.getValue()
            lateinit var button: MenuButton
            button = MenuButton(SettingCard.CONTROL, onOff(on), color = { if (on) theme.colors.start else theme.colors.stop }) {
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
            button = MenuButton(SettingCard.CONTROL, Component.literal(value)) {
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

}
