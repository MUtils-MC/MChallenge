package de.miraculixx.mchallenge.fabric.client.menu

import de.miraculixx.mutils.fabric.client.ui.*
import com.mojang.blaze3d.platform.InputConstants
import de.miraculixx.challenge.api.modules.challenges.ChallengeStatus
import de.miraculixx.challenge.api.modules.challenges.ChallengeTags
import de.miraculixx.challenge.api.utils.Icon
import de.miraculixx.mchallenge.fabric.client.iconOf
import de.miraculixx.mchallenge.fabric.client.tr
import de.miraculixx.mchallenge.fabric.client.trLines
import de.miraculixx.mchallenge.fabric.network.MenuActionType
import de.miraculixx.mchallenge.modules.challenges.ChallengeCategory
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mcommons.serializer.miniMessage
import net.minecraft.ChatFormatting
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.ConfirmLinkScreen
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.MouseButtonInfo
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import java.net.URI

class ChallengeScreen : Screen(tr("fabric.menu.title")), MenuView {
    private val memory get() = ClientMenu.memory
    private var grid: CardGrid? = null
    private var search: SearchField? = null
    private val cards = mutableMapOf<Challenges, ChallengeCard>()

    override fun init() {
        val t = theme
        val state = ClientMenu.state
        val left = MARGIN + 7
        val top = MARGIN + 7
        val right = width - MARGIN - 7
        addRenderableOnly(Renderable { graphics, _, _, _ ->
            graphics.sprite(t.panel, MARGIN, MARGIN, width - 2 * MARGIN, height - 2 * MARGIN)
            graphics.text(font, title, left + 1, top + 6, t.colors.label, t.colors.labelShadow)
            if (state.devPremium) Small.text(graphics, font, "DEV premium", left + 1, top + 16, t.colors.premium, t.colors.labelShadow)
        })

        val sideButtons = listOfNotNull(
            Triple(tr("fabric.menu.favorites"), t.icons.star) { memory.favorites = !memory.favorites; filtersChanged() },
            Triple(tr("fabric.menu.history"), t.icons.clock) { memory.history = !memory.history; filtersChanged() },
            Triple(tr("fabric.menu.settings"), t.icons.gear) { minecraft.gui.setScreen(MenuSettingsScreen(this, menuTexts())) },
            if (state.premium) null else Triple(tr("fabric.menu.premiumShop"), t.icons.gem) { openShop() },
        )
        val tagNames = FILTERS.map { tr("tags.${it.name}.n") }
        val sideWidth = maxOf(sideButtons.maxOf { font.width(it.first) } + 24, tagNames.maxOf { font.width(it) } + 16, font.width(title) + 2)

        val searchX = left + sideWidth + 6
        val searchWidth = (width / 4).coerceIn(110, 170)
        search = addRenderableWidget(SearchField(font, searchX, top, searchWidth, tr("fabric.menu.search")).apply {
            value = memory.search
            setResponder {
                memory.search = it
                filtersChanged()
            }
        })

        val running = state.status != ChallengeStatus.STOPPED
        val startWidth = listOf("start", "stop").maxOf { font.width(tr("fabric.menu.$it")) } + 22
        val start = if (running) MenuButton(startWidth, tr("fabric.menu.stop"), t.icons.stop, color = { t.colors.stop }) { confirmStop() }
        else MenuButton(startWidth, tr("fabric.menu.start"), t.icons.play, color = { t.colors.start }) { ClientMenu.send(MenuActionType.START) }
        addRenderableWidget(start).setPosition(searchX + searchWidth + 6, top)
        val pauseWidth = listOf("pause", "resume").maxOf { font.width(tr("fabric.menu.$it")) } + 22
        val pause = if (state.status == ChallengeStatus.PAUSED) MenuButton(pauseWidth, tr("fabric.menu.resume"), t.icons.play, color = { t.colors.start }) {
            ClientMenu.send(MenuActionType.RESUME)
        } else MenuButton(pauseWidth, tr("fabric.menu.pause"), t.icons.pause, color = { t.colors.pause }) { ClientMenu.send(MenuActionType.PAUSE) }
        pause.active = running
        // Problems of the last start stay under the info until the next try
        val errors = state.startErrors.map { miniMessage.deserialize(it).native() }
        val startInfo = tr(if (running) "fabric.menu.stopInfo" else "fabric.menu.startInfo").copy()
        start.setTooltip(Tooltip.create(errors.fold(startInfo) { all, line -> all.append(CommonComponents.NEW_LINE).append(line) }))
        pause.setTooltip(Tooltip.create(tr(when (state.status) {
            ChallengeStatus.STOPPED -> "fabric.menu.pauseOff"
            ChallengeStatus.PAUSED -> "fabric.menu.resumeInfo"
            ChallengeStatus.RUNNING -> "fabric.menu.pauseInfo"
        })))
        addRenderableWidget(pause).setPosition(start.right + 3, top)
        val barX = pause.right + 8
        addRenderableWidget(ActiveBar(barX, top + 1, right - barX))

        val contentTop = top + 26
        sideButtons.forEachIndexed { i, (name, icon, action) ->
            val button = MenuButton(sideWidth, name, icon, centered = false, color = { if (icon == t.icons.gem) t.colors.premium else t.colors.text }) { action() }
            button.selected = { (i == 0 && memory.favorites) || (i == 1 && memory.history) }
            if (icon == t.icons.gem) button.setTooltip(Tooltip.create(tr("fabric.menu.premiumInfo")))
            addRenderableWidget(button).setPosition(left, contentTop + i * 22)
        }
        // Tags stand at the bottom. Clicking the selected one again shows all challenges
        val tagsTop = height - MARGIN - 7 - FILTERS.size * 12 - 12
        addRenderableOnly(Renderable { graphics, _, _, _ ->
            graphics.text(font, tr("fabric.menu.tags"), left + 1, tagsTop, t.colors.label, t.colors.labelShadow)
        })
        FILTERS.forEachIndexed { i, tag ->
            addRenderableWidget(MenuRadio(tagNames[i], { memory.tag == tag }) {
                memory.tag = if (memory.tag == tag) null else tag
                filtersChanged()
            }).setPosition(left + 1, tagsTop + 12 + i * 12)
        }

        val scroll = memory.scroll
        cards.clear()
        val grid = CardGrid(searchX, contentTop, right - searchX, height - MARGIN - 7 - contentTop, if (compact) COMPACT_WIDTH else CARD_WIDTH, cardHeight(),
            memory.collapsed) { memory.scroll = it }
        grid.empty = tr("fabric.menu.noResults")
        this.grid = addRenderableWidget(grid)
        fill()
        grid.setScrollAmount(scroll)
    }

    private fun known() = ClientMenu.state.challenges.mapNotNull { state -> Challenges.entries.firstOrNull { it.name == state.id } }

    private fun visible(): List<Challenges> {
        val m = memory
        val history = ClientMenu.state.history
        return known().filter { challenge ->
            (m.tag == null || m.tag in challenge.filter) && (!m.favorites || ClientMenu.get(challenge)?.favorite == true) && (!m.history || challenge.name in history) &&
                (m.search.isBlank() || name(challenge).string.contains(m.search, true) || challenge.name.contains(m.search, true))
        }
    }

    private fun fill() {
        val shown = visible().groupBy { group(it) }
        val groups = listOf(FEATURED to Icon("NETHER_STAR")) + ChallengeCategory.entries.map { it.name to it.icon } + (LOCKED to Icon("TRIAL_KEY"))
        grid?.show(groups.mapNotNull { (id, icon) ->
            val challenges = shown[id] ?: return@mapNotNull null
            CardGrid.Group(id, tr("fabric.menu.category.$id"), iconOf(icon),
                challenges.sortedBy { name(it).string }.map { cards.getOrPut(it) { ChallengeCard(it) } })
        })
    }

    /** Every challenge is shown once. New ones stay at the top, even when they are locked */
    private fun group(challenge: Challenges) = when {
        challenge in FeaturedChallenges.current -> FEATURED
        locked(challenge) -> LOCKED
        else -> challenge.category.name
    }

    private fun filtersChanged() {
        fill()
        grid?.setScrollAmount(0.0)
    }

    private fun jump(challenge: Challenges) {
        if (challenge !in visible()) {
            memory.favorites = false
            memory.history = false
            memory.tag = null
            search?.value = ""
            filtersChanged()
        }
        val card = cards[challenge] ?: return
        grid?.scrollTo(card, group(challenge))
        card.flashAt = System.currentTimeMillis()
    }

    private fun confirmStop() = minecraft.gui.setScreen(ConfirmScreen({ stop ->
        if (stop) ClientMenu.send(MenuActionType.STOP)
        minecraft.gui.setScreen(this)
    }, tr("fabric.menu.stopTitle"), tr("fabric.menu.stopText")))

    private fun openShop() = ConfirmLinkScreen.confirmLinkNow(this, URI(SHOP), true)

    internal fun openSettings(challenge: Challenges) = minecraft.gui.setScreen(SettingsScreen(this, challenge))

    private fun locked(challenge: Challenges) = !ClientMenu.state.premium && ChallengeTags.FREE !in challenge.filter

    override fun refresh() {
        val searching = search?.isFocused == true
        rebuildWidgets()
        if (searching) setFocused(search)
    }

    override fun isPauseScreen() = false

    private fun tooltip(graphics: GuiGraphicsExtractor, lines: List<Component>, mouseX: Int, mouseY: Int) = graphics.themeTooltip(font, lines, mouseX, mouseY)

    private fun hint(key: String): Component = tr(key).copy().withStyle(ChatFormatting.DARK_GRAY)

    private fun name(challenge: Challenges) = tr("items.ch.${challenge.name}.n")

    /** Card of one challenge. Left click turns it on and off, right click opens the settings */
    private inner class ChallengeCard(private val challenge: Challenges) : AbstractWidget(0, 0, CARD_WIDTH, cardHeight(), name(challenge)) {
        private val icon = iconOf(challenge.icon)
        private val description = trLines("items.ch.${challenge.name}.l").string.replace('\n', ' ')
        private val tags = CARD_TAGS.filter { it in challenge.filter }.map { it to tr("tags.${it.name}.n").string }
        private var wrapped = emptyList<String>()
        private var wrappedWidth = -1
        var flashAt = 0L

        private fun overStar(mouseX: Double, mouseY: Double) = mouseX >= right - 14 && mouseX < right - 1 && mouseY >= y + 3 && mouseY < y + 17

        override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
            val t = theme
            val state = ClientMenu.get(challenge) ?: return
            val locked = locked(challenge)
            val flash = System.currentTimeMillis() - flashAt < 1000 && (System.currentTimeMillis() - flashAt) / 200 % 2 == 0L
            val small = compact
            val slot = if (small) 2 else 4
            val bright = (isHovered && !locked) || flash
            graphics.sprite(if (challenge in FeaturedChallenges.current) { if (bright) t.cardFeaturedHover else t.cardFeatured } else if (bright) t.cardHover else t.card,
                x, y, width, height)
            graphics.sprite(t.slot, x + slot, y + slot)
            graphics.item(icon, x + slot + 1, y + slot + 1)

            val nameX = x + slot + 23
            val nameY = if (small) y + (height - 8) / 2 else y + 6
            var nameRight = right - if (small) 4 else 6
            if (state.favorite || (isHovered && !locked)) {
                val star = if (state.favorite) t.icons.star else t.icons.starEmpty
                graphics.sprite(star, right - 12, nameY - 1, color = if (state.favorite) t.colors.star else t.colors.starEmpty)
                nameRight -= 11
            }
            if (small) {
                if (!locked) nameRight -= graphics.dots(tags.map { t.colors.tags[it.first.name] ?: -1 }, nameRight, y + (height - 5) / 2) + 3
                graphics.text(font, cut(font, message.string, nameRight - nameX), nameX, nameY, t.colors.name, t.colors.cardShadow)
                if (state.active) {
                    graphics.sprite(t.cardOn, x - 1, y - 1, width + 2, height + 2)
                    graphics.sprite(t.check, x + slot + 11, y + slot + 11)
                }
                if (locked) graphics.smallLock(x, y, width, height)
                if (isHovered) tooltip(graphics, tooltipLines(state.active, locked), mouseX, mouseY)
                return
            }
            graphics.text(font, cut(font, message.string, nameRight - nameX), nameX, nameY, t.colors.name, t.colors.cardShadow)

            val scale = Small.scale
            var tagX = x + 27
            for ((tag, text) in tags) {
                if (tagX + Small.pillWidth(font, text) > right - 4) break
                tagX += Small.pill(graphics, font, text, tagX, y + 16, t.colors.tags[tag.name] ?: -1) + 2
            }
            if (wrappedWidth != width) {
                wrapped = Small.wrap(font, description, width - 10, if (scale < 1) 3 else 2)
                wrappedWidth = width
            }
            val descTop = y + descriptionTop()
            wrapped.forEachIndexed { i, line -> Small.text(graphics, font, line, x + 5, descTop + i * Small.lineHeight, t.colors.desc, t.colors.cardShadow) }

            if (state.active) {
                graphics.sprite(t.cardOn, x - 1, y - 1, width + 2, height + 2)
                graphics.sprite(t.check, x + 15, y + 15)
            }
            if (locked) graphics.chains(x, y, width, height)
            if (isHovered) tooltip(graphics, tooltipLines(state.active, locked), mouseX, mouseY)
        }

        private fun tooltipLines(active: Boolean, locked: Boolean): List<Component> {
            val lines = mutableListOf<Component>(message)
            if (locked) {
                lines += tr("fabric.menu.locked").copy().withStyle(ChatFormatting.GOLD)
                lines += hint(if (active) "fabric.menu.hintToggle" else "fabric.menu.hintShop")
                return lines
            }
            lines += font.splitter.splitLines(description, 200, Style.EMPTY).map { Component.literal(it.string).withStyle(ChatFormatting.GRAY) }
            // Compact cards only show the tags as dots, so the tooltip names them
            if (compact && tags.isNotEmpty()) lines += tags.map { (tag, text) -> Component.literal(text).withColor(theme.colors.tags[tag.name] ?: -1) }
                .reduce { all, tag -> all.append(Component.literal(", ").withStyle(ChatFormatting.GRAY)).append(tag) }
            lines += hint("fabric.menu.hintToggle")
            lines += hint("fabric.menu.hintSettings")
            return lines
        }

        override fun isValidClickButton(buttonInfo: MouseButtonInfo) =
            buttonInfo.button() == InputConstants.MOUSE_BUTTON_LEFT || buttonInfo.button() == InputConstants.MOUSE_BUTTON_RIGHT

        override fun onClick(event: MouseButtonEvent, doubleClick: Boolean) {
            val active = ClientMenu.get(challenge)?.active == true
            when {
                event.button() == InputConstants.MOUSE_BUTTON_RIGHT -> openSettings(challenge)
                locked(challenge) && !active -> openShop()
                overStar(event.x(), event.y()) -> ClientMenu.send(MenuActionType.FAVORITE, challenge)
                else -> ClientMenu.send(MenuActionType.TOGGLE, challenge)
            }
        }

        override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)
    }

    /** Slots with the challenges that are on. A click shows the challenge in the list */
    private inner class ActiveBar(x: Int, y: Int, width: Int) : AbstractWidget(x, y, width, 18, Component.empty()) {
        private fun active() = known().filter { ClientMenu.get(it)?.active == true }.sortedBy { name(it).string }

        /** Challenges with their own slot, the rest is counted in the last slot */
        private fun slots(): Pair<List<Challenges>, Int> {
            val all = active()
            val fit = width / 18
            return if (all.size <= fit) all to 0 else all.take((fit - 1).coerceAtLeast(0)) to all.size - (fit - 1).coerceAtLeast(0)
        }

        private fun at(mouseX: Double) = ((mouseX - x) / 18).toInt()

        override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
            val t = theme
            val (shown, rest) = slots()
            shown.forEachIndexed { i, challenge ->
                graphics.sprite(t.slot, x + i * 18, y)
                graphics.item(iconOf(challenge.icon), x + i * 18 + 1, y + 1)
            }
            if (rest > 0) {
                val left = x + shown.size * 18
                graphics.sprite(t.slot, left, y)
                val text = "+$rest"
                graphics.text(font, text, left + 17 - font.width(text), y + 9, t.colors.text, true)
            }
            if (!isHovered) return
            val index = at(mouseX.toDouble())
            val challenge = shown.getOrNull(index)
            if (challenge != null) {
                graphics.fill(x + index * 18 + 1, y + 1, x + index * 18 + 17, y + 17, 0x80FFFFFF.toInt())
                tooltip(graphics, listOf(name(challenge), hint("fabric.menu.hintJump")), mouseX, mouseY)
            } else if (rest > 0 && index == shown.size) {
                tooltip(graphics, active().drop(shown.size).map { name(it) }, mouseX, mouseY)
            }
        }

        override fun onClick(event: MouseButtonEvent, doubleClick: Boolean) {
            slots().first.getOrNull(at(event.x()))?.let { jump(it) }
        }

        override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)
    }

    companion object {
        const val MARGIN = MenuSettingsScreen.MARGIN
        const val CARD_WIDTH = 160
        const val COMPACT_WIDTH = 128
        const val FEATURED = "FEATURED"
        const val LOCKED = "LOCKED"
        const val SHOP = "https://mutils.net/premium"
        val FILTERS = listOf(ChallengeTags.FUN, ChallengeTags.MEDIUM, ChallengeTags.HARD, ChallengeTags.RANDOMIZER, ChallengeTags.FORCE,
            ChallengeTags.MULTIPLAYER, ChallengeTags.FREE)
        val CARD_TAGS = listOf(ChallengeTags.BETA, ChallengeTags.FUN, ChallengeTags.MEDIUM, ChallengeTags.HARD, ChallengeTags.RANDOMIZER,
            ChallengeTags.FORCE, ChallengeTags.MULTIPLAYER)

        fun menuTexts() = MenuTexts(tr("fabric.menu.settings"), tr("fabric.menu.theme"), tr("fabric.menu.themeInfo").string, tr("fabric.menu.compact"),
            tr("fabric.menu.compactInfo").string) { tr("fabric.menu.themes.${it.id}") }

        fun descriptionTop() = 19 + Small.pillHeight
        fun cardHeight() = if (compact) 22 else descriptionTop() + (if (Small.scale < 1) 3 else 2) * Small.lineHeight + 3
    }
}
