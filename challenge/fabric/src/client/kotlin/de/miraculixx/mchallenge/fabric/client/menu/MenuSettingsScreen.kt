package de.miraculixx.mchallenge.fabric.client.menu

import de.miraculixx.mchallenge.fabric.client.tr
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/** Settings of the menu itself, only for this client. Same layout as the settings of a challenge */
class MenuSettingsScreen(private val parent: ChallengeScreen) : Screen(tr("fabric.menu.settings")) {
    private val collapsed = mutableSetOf<String>()

    override fun init() {
        val t = theme
        val margin = ChallengeScreen.MARGIN
        val left = margin + 7
        val top = margin + 7
        val right = width - margin - 7
        addRenderableOnly(Renderable { graphics, _, _, _ ->
            graphics.sprite(t.panel, margin, margin, width - 2 * margin, height - 2 * margin)
            graphics.sprite(t.slot, left + 24, top + 1)
            graphics.sprite(t.icons.gear, left + 28, top + 5, color = t.colors.text)
            graphics.text(font, title, left + 46, top + 6, t.colors.label, t.colors.labelShadow)
        })
        addRenderableWidget(MenuButton(20, CommonComponents.GUI_BACK, t.icons.back, label = false) { minecraft.gui.setScreen(parent) }).setPosition(left, top)

        val themeButton = MenuButton(SettingsScreen.CONTROL, tr("fabric.menu.themes.${t.id}")) {
            val all = MenuThemes.all
            MenuThemes.select(all[(all.indexOf(MenuThemes.current) + 1) % all.size])
            rebuildWidgets()
        }
        val compactButton = MenuButton(SettingsScreen.CONTROL, if (compact) CommonComponents.OPTION_ON else CommonComponents.OPTION_OFF,
            color = { if (compact) t.colors.start else t.colors.stop }) {
            MenuThemes.selectCompact(!compact)
            rebuildWidgets()
        }
        val cards = listOf(
            SettingCard(tr("fabric.menu.theme"), ItemStack(Items.PAINTING), tr("fabric.menu.themeInfo").string, themeButton),
            SettingCard(tr("fabric.menu.compact"), ItemStack(Items.BUNDLE), tr("fabric.menu.compactInfo").string, compactButton)
        )
        val grid = CardGrid(left, top + 26, right - left, height - margin - 7 - top - 26, SettingsScreen.cardWidth(), SettingsScreen.cardHeight(), collapsed) {}
        addRenderableWidget(grid)
        grid.show(listOf(CardGrid.Group("", null, ItemStack.EMPTY, cards)))
    }

    override fun onClose() = minecraft.gui.setScreen(parent)

    override fun isPauseScreen() = false
}
