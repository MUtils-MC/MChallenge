package de.miraculixx.mchallenge.fabric.client.menu

import de.miraculixx.challenge.api.modules.challenges.ChallengeStatus
import de.miraculixx.challenge.api.modules.challenges.ChallengeTags
import de.miraculixx.mchallenge.fabric.client.itemOf
import de.miraculixx.mchallenge.fabric.client.tr
import de.miraculixx.mchallenge.fabric.client.trLines
import de.miraculixx.mchallenge.fabric.client.trString
import de.miraculixx.mchallenge.fabric.network.MenuActionType
import de.miraculixx.mchallenge.modules.challenges.Challenges
import net.minecraft.ChatFormatting
import net.minecraft.client.gui.components.*
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout
import net.minecraft.client.gui.layouts.LinearLayout
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component

class ChallengeScreen : Screen(tr("fabric.menu.title")), MenuView {
    private enum class Filter(val tag: ChallengeTags? = null) {
        ALL, FAVORITES, HISTORY, FREE(ChallengeTags.FREE), FUN(ChallengeTags.FUN), MEDIUM(ChallengeTags.MEDIUM), HARD(ChallengeTags.HARD),
        RANDOMIZER(ChallengeTags.RANDOMIZER), FORCE(ChallengeTags.FORCE), MULTIPLAYER(ChallengeTags.MULTIPLAYER)
    }

    private val layout = HeaderAndFooterLayout(this, 56, 33)
    private var search = ""
    private var filter = Filter.ALL
    private var list: WidgetList? = null

    override fun init() {
        layout.removeChildren()
        val header = layout.addToHeader(LinearLayout.vertical().spacing(4))
        header.defaultCellSetting().alignHorizontallyCenter()
        val devTitle = Component.empty().append(title).append(Component.literal(" (DEV premium)").withStyle(ChatFormatting.GOLD))
        header.addChild(StringWidget(if (ClientMenu.state.devPremium) devTitle else title, font))
        val tools = header.addChild(LinearLayout.horizontal().spacing(6))
        tools.addChild(EditBox(font, 180, 20, tr("fabric.menu.search")).apply {
            setHint(tr("fabric.menu.search"))
            value = search
            setResponder {
                search = it
                fill()
            }
        })
        tools.addChild(CycleButton.builder<Filter>({ filterName(it) }, filter).withValues(*Filter.entries.toTypedArray())
            .create(0, 0, 150, 20, tr("fabric.menu.filter")) { _, value ->
                filter = value
                fill()
            })

        val footer = layout.addToFooter(LinearLayout.horizontal().spacing(6))
        when (ClientMenu.state.status) {
            ChallengeStatus.STOPPED -> footer.action("start", MenuActionType.START)
            ChallengeStatus.RUNNING -> {
                footer.action("pause", MenuActionType.PAUSE)
                footer.action("stop", MenuActionType.STOP)
            }
            ChallengeStatus.PAUSED -> {
                footer.action("resume", MenuActionType.RESUME)
                footer.action("stop", MenuActionType.STOP)
            }
        }
        footer.addChild(Button.builder(CommonComponents.GUI_DONE) { onClose() }.width(100).build())

        layout.arrangeElements()
        layout.visitWidgets { addRenderableWidget(it) }
        val scroll = list?.scrollAmount() ?: 0.0
        list = addRenderableWidget(WidgetList(minecraft, width, layout.contentHeight, layout.headerHeight))
        fill()
        list?.setScrollAmount(scroll)
    }

    private fun LinearLayout.action(key: String, type: MenuActionType) =
        addChild(Button.builder(tr("fabric.menu.$key")) { ClientMenu.send(type) }.width(100).build())

    private fun filterName(filter: Filter): Component = when (filter) {
        Filter.ALL -> tr("fabric.menu.all")
        Filter.FAVORITES -> tr("fabric.menu.favorites")
        Filter.HISTORY -> tr("fabric.menu.history")
        else -> Component.literal(filter.name.lowercase().replaceFirstChar { it.uppercase() })
    }

    private fun visible(): List<Challenges> {
        val state = ClientMenu.state
        val known = state.challenges.mapNotNull { ch -> Challenges.entries.firstOrNull { it.name == ch.id } }
        val filtered = when (filter) {
            Filter.ALL -> known
            Filter.FAVORITES -> known.filter { ClientMenu.get(it)?.favorite == true }
            Filter.HISTORY -> state.history.mapNotNull { id -> known.firstOrNull { it.name == id } }
            else -> known.filter { filter.tag in it.filter }
        }
        return filtered.filter { search.isBlank() || trString("items.ch.${it.name}.n").contains(search, true) || it.name.contains(search, true) }
    }

    private fun fill() {
        list?.replaceEntries(visible().map { challenge ->
            val state = ClientMenu.get(challenge)!!
            val locked = !ClientMenu.state.premium && ChallengeTags.FREE !in challenge.filter
            val star = Button.builder(Component.literal(if (state.favorite) "★" else "☆")) { ClientMenu.send(MenuActionType.FAVORITE, challenge) }.size(20, 20).build()
            val settings = Button.builder(tr("common.settings")) { minecraft.gui.setScreen(SettingsScreen(this, challenge)) }.size(80, 20).build()
            val toggle = Button.builder(if (state.active) CommonComponents.OPTION_ON else CommonComponents.OPTION_OFF) { ClientMenu.send(MenuActionType.TOGGLE, challenge) }.size(40, 20).build()
            if (locked) {
                toggle.active = state.active
                toggle.setTooltip(Tooltip.create(tr("fabric.menu.premium")))
            }
            WidgetList.Row(itemOf(challenge.icon.material), tr("items.ch.${challenge.name}.n"), Tooltip.create(trLines("items.ch.${challenge.name}.l")), listOf(star, settings, toggle))
        })
    }

    override fun refresh() = rebuildWidgets()
    override fun isPauseScreen() = false
}
