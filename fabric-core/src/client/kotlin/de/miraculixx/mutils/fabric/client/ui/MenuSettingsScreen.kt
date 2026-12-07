package de.miraculixx.mutils.fabric.client.ui

import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/** Names and descriptions of the menu settings, every mod passes its own translations */
class MenuTexts(
    val title: Component, val theme: Component, val themeInfo: String, val compact: Component, val compactInfo: String,
    val themeName: (MenuTheme) -> Component
)

/** Settings of the menus of all MUtils mods, only for this client. Same layout as the settings of a challenge */
class MenuSettingsScreen(private val parent: Screen, private val texts: MenuTexts) : Screen(texts.title) {
    private val collapsed = mutableSetOf<String>()

    override fun init() {
        val t = theme
        val left = MARGIN + 7
        val top = MARGIN + 7
        val right = width - MARGIN - 7
        addRenderableOnly(Renderable { graphics, _, _, _ ->
            graphics.sprite(t.panel, MARGIN, MARGIN, width - 2 * MARGIN, height - 2 * MARGIN)
            graphics.sprite(t.slot, left + 24, top + 1)
            graphics.sprite(t.icons.gear, left + 28, top + 5, color = t.colors.text)
            graphics.text(font, title, left + 46, top + 6, t.colors.label, t.colors.labelShadow)
        })
        addRenderableWidget(MenuButton(20, CommonComponents.GUI_BACK, t.icons.back, label = false) { onClose() }).setPosition(left, top)

        val themeButton = MenuButton(SettingCard.CONTROL, texts.themeName(t)) {
            val all = MenuThemes.all
            MenuThemes.select(all[(all.indexOf(MenuThemes.current) + 1) % all.size])
            rebuildWidgets()
        }
        val compactButton = MenuButton(SettingCard.CONTROL, if (compact) CommonComponents.OPTION_ON else CommonComponents.OPTION_OFF,
            color = { if (compact) t.colors.start else t.colors.stop }) {
            MenuThemes.selectCompact(!compact)
            rebuildWidgets()
        }
        val cards = listOf(
            SettingCard(texts.theme, ItemStack(Items.PAINTING), texts.themeInfo, themeButton),
            SettingCard(texts.compact, ItemStack(Items.BUNDLE), texts.compactInfo, compactButton)
        )
        val grid = CardGrid(left, top + 26, right - left, height - MARGIN - 7 - top - 26, SettingCard.width(), SettingCard.height(), collapsed) {}
        addRenderableWidget(grid)
        grid.show(listOf(CardGrid.Group("", null, ItemStack.EMPTY, cards)))
    }

    override fun onClose() = minecraft.gui.setScreen(parent)

    override fun isPauseScreen() = false

    companion object {
        /** Space around the panel of every menu */
        const val MARGIN = 4
    }
}
