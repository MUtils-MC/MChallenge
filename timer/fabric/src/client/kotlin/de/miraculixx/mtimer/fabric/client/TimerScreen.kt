package de.miraculixx.mtimer.fabric.client

import com.mojang.blaze3d.platform.InputConstants
import de.miraculixx.mtimer.data.TimerDisplaySlot
import de.miraculixx.mtimer.data.TimerFormat
import de.miraculixx.mtimer.data.TimerPresets
import de.miraculixx.mtimer.data.TimerStyle
import de.miraculixx.mtimer.fabric.*
import de.miraculixx.mutils.fabric.client.ui.*
import net.minecraft.ChatFormatting
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.MouseButtonInfo
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import java.util.*
import kotlin.time.Duration.Companion.milliseconds

internal fun toggle(on: Boolean, press: () -> Unit) =
    MenuButton(SettingCard.CONTROL, if (on) CommonComponents.OPTION_ON else CommonComponents.OPTION_OFF, color = { if (on) theme.colors.start else theme.colors.stop }, press = press)

internal fun hint(key: String): Component = tr(key).copy().withStyle(ChatFormatting.DARK_GRAY)

/** The timer menu, same look as the challenge menu. Admins switch between the global and their personal timer */
class TimerScreen : Screen(tr("fabric.menu.title")), TimerView {
    private val memory = TimerMenu.memory
    private var grid: CardGrid? = null
    private var timeField: MenuField? = null
    private val preview = TimerPlate()
    private var animator = 0f

    private val personal get() = memory.personal || !TimerMenu.state.admin

    override fun init() {
        val t = theme
        val state = TimerMenu.state
        val personal = personal
        val info = TimerMenu.info(personal)
        val left = MenuSettingsScreen.MARGIN + 7
        val top = MenuSettingsScreen.MARGIN + 7
        val right = width - MenuSettingsScreen.MARGIN - 7
        addRenderableOnly(Renderable { graphics, _, _, _ ->
            graphics.sprite(t.panel, MenuSettingsScreen.MARGIN, MenuSettingsScreen.MARGIN, width - 2 * MenuSettingsScreen.MARGIN, height - 2 * MenuSettingsScreen.MARGIN)
            graphics.text(font, title, left + 1, top + 6, t.colors.label, t.colors.labelShadow)
        })

        val tabs = listOfNotNull(
            if (state.admin) Triple(tr("fabric.menu.global"), t.icons.clock) { select(false) } else null,
            Triple(tr("fabric.menu.personal"), t.icons.star) { select(true) },
            Triple(tr("fabric.menu.settings"), t.icons.gear) { minecraft.gui.setScreen(MenuSettingsScreen(this, TimerMenu.texts)) },
        )
        val sideWidth = maxOf(tabs.maxOf { font.width(it.first) } + 24, font.width(title) + 2)
        val contentX = left + sideWidth + 6
        val contentTop = top + 26
        // MChallenge is installed, so starting and pausing one also does it for the other
        if (state.challenges) addRenderableOnly(Renderable { graphics, _, _, _ ->
            val lines = Small.wrap(font, trPlain("fabric.menu.synced"), sideWidth - 2, 3)
            val bottom = height - MenuSettingsScreen.MARGIN - 7
            lines.forEachIndexed { i, line -> Small.text(graphics, font, line, left + 1, bottom - (lines.size - i) * Small.lineHeight, t.colors.desc, t.colors.labelShadow) }
        })
        tabs.forEachIndexed { i, (name, icon, press) ->
            val button = MenuButton(sideWidth, name, icon, centered = false) { press() }
            if (i < tabs.size - 1) button.selected = { (icon == t.icons.star) == personal }
            addRenderableWidget(button).setPosition(left, contentTop + i * 22)
        }

        val startWidth = listOf("start", "pause").maxOf { font.width(tr("fabric.menu.$it")) } + 22
        val start = if (info.running) MenuButton(startWidth, tr("fabric.menu.pause"), t.icons.pause, color = { t.colors.pause }) { send(TimerAction.PAUSE) }
        else MenuButton(startWidth, tr("fabric.menu.start"), t.icons.play, color = { t.colors.start }) { send(TimerAction.START) }
        if (!info.running && !info.countUp && info.time == 0L) {
            start.active = false
            start.setTooltip(Tooltip.create(tr("fabric.noTime")))
        }
        addRenderableWidget(start).setPosition(contentX, top)
        val resetWidth = font.width(tr("fabric.menu.reset")) + 22
        addRenderableWidget(MenuButton(resetWidth, tr("fabric.menu.reset"), t.icons.stop, color = { t.colors.stop }) { confirmReset() })
            .setPosition(contentX + startWidth + 3, top)
        // The timer as it looks right now, on its plate
        val previewX = contentX + startWidth + resetWidth + 6
        addRenderableOnly(Renderable { graphics, _, _, _ ->
            val design = TimerMenu.design(info.design)?.design ?: TimerPresets.CLASSIC.design
            val part = (if (info.running) design.running else design.idle) ?: return@Renderable
            val time = TimerMenu.time(info)
            val text = preview.text(part, time, animator)
            val center = (previewX + right) / 2
            if (!info.visible) Small.text(graphics, font, trPlain("fabric.menu.hiddenNote"), previewX + 2, top + 6, t.colors.textOff, t.colors.labelShadow)
            else preview.render(graphics, font, text, preview.state(info.running, info.countUp, time), center, top + 1)
        })

        val scroll = memory.scroll
        val grid = CardGrid(contentX, contentTop, right - contentX, height - MenuSettingsScreen.MARGIN - 7 - contentTop, SettingCard.width(), SettingCard.height(),
            memory.collapsed) { memory.scroll = it }
        this.grid = addRenderableWidget(grid)
        val groups = groups(personal, info)
        groups.forEachIndexed { i, group -> if (memory.known.add(group.id) && i > 0) memory.collapsed += group.id }
        grid.show(groups)
        grid.setScrollAmount(scroll)
    }

    private fun groups(personal: Boolean, info: TimerInfo): List<CardGrid.Group> {
        val state = TimerMenu.state
        val t = theme
        val field = MenuField(font, SettingCard.CONTROL, Component.literal("1h 30m"), TimerFormat.simple(info.time.milliseconds), 20, onSubmit = { input ->
            val time = parseTime(input)
            if (time == null || time.isNegative()) timeField?.setTextColor(t.colors.stop) else send(TimerAction.SET_TIME, value = time.inWholeMilliseconds.toString())
        }) { timeField?.setTextColor(t.colors.text) }
        timeField = field
        val timer = mutableListOf<AbstractWidget>(
            SettingCard(tr("fabric.menu.time"), ItemStack(Items.CLOCK), trPlain("fabric.menu.timeInfo"), field),
            SettingCard(tr("items.direction.n"), ItemStack(if (info.countUp) Items.GLOWSTONE_DUST else Items.REDSTONE), trPlain("items.direction.l"),
                MenuButton(SettingCard.CONTROL, tr(if (info.countUp) "fabric.menu.up" else "fabric.menu.down")) { send(TimerAction.DIRECTION, value = (!info.countUp).toString()) }),
            SettingCard(tr("items.isActive.n"), ItemStack(Items.SPYGLASS), trPlain("items.isActive.l"), toggle(info.visible) { send(TimerAction.VISIBLE, value = (!info.visible).toString()) }),
        )
        if (!personal) timer += SettingCard(tr("items.changeDisplay.n"), ItemStack(Items.ITEM_FRAME), trPlain("fabric.menu.slotInfo"),
            MenuButton(SettingCard.CONTROL, tr("fabric.menu.slot.${state.slot.name}")) {
                val next = TimerDisplaySlot.entries[(state.slot.ordinal + 1) % TimerDisplaySlot.entries.size]
                send(TimerAction.SLOT, value = next.name)
            })
        val designs = state.designs.sortedWith(compareBy({ !it.preset }, { it.design.name.lowercase() })).map { DesignCard(it, info.design == it.id) } + NewDesignCard()
        val groups = mutableListOf(
            CardGrid.Group("timer", tr("fabric.menu.timer"), ItemStack(Items.CLOCK), timer),
            CardGrid.Group("designs", tr("items.design.n"), ItemStack(Items.PAINTING), designs),
        )
        if (personal) return groups
        val rules = state.rules
        val ruleCards = listOf(
            Triple("freezeWorld", Items.ICE, rules.freezeWorld), Triple("announce", Items.BELL, rules.announce),
            Triple("announceSeed", Items.WHEAT_SEEDS, rules.announceSeed), Triple("announceLocation", Items.COMPASS, rules.announceLocation),
            Triple("specOnDeath", Items.SKELETON_SKULL, rules.specOnDeath), Triple("specOnJoin", Items.ENDER_EYE, rules.specOnJoin),
        ).map { (key, icon, on) ->
            SettingCard(tr("items.$key.n"), ItemStack(icon), trPlain("items.$key.l"), toggle(on) { send(TimerAction.RULE, key, (!on).toString()) })
        }
        val punish = rules.punishmentSetting
        val punishName = if (punish.active) punish.type.name else "OFF"
        val punishCard = SettingCard(tr("items.punishment.n"), ItemStack(Items.IRON_SWORD), trPlain("items.punishment.l"),
            MenuButton(SettingCard.CONTROL, tr("fabric.menu.punishment.$punishName"), color = { if (punish.active) t.colors.stop else t.colors.text }) {
                send(TimerAction.RULE, "punishment", when (punishName) {
                    "OFF" -> "KICK"
                    "KICK" -> "BAN"
                    else -> "OFF"
                })
            })
        val goals = state.goals
        val goalCards = listOf(
            Triple("enderDragon", "dragonDeath" to Items.DRAGON_HEAD, goals.enderDragon), Triple("wither", "witherDeath" to Items.WITHER_SKELETON_SKULL, goals.wither),
            Triple("elderGuardian", "elderDeath" to Items.PRISMARINE_SHARD, goals.elderGuardian), Triple("warden", "wardenDeath" to Items.SCULK_SHRIEKER, goals.warden),
            Triple("playerDeath", "playerDeath" to Items.PLAYER_HEAD, goals.playerDeath), Triple("emptyServer", "lastPlayer" to Items.OAK_DOOR, goals.emptyServer),
        ).map { (key, look, on) ->
            SettingCard(tr("items.${look.first}.n"), ItemStack(look.second), trPlain("items.${look.first}.l"), toggle(on) { send(TimerAction.GOAL, key, (!on).toString()) })
        }
        groups += CardGrid.Group("rules", tr("items.rules.n"), ItemStack(Items.WRITABLE_BOOK), ruleCards + punishCard)
        groups += CardGrid.Group("goals", tr("items.goals.n"), ItemStack(Items.DRAGON_EGG), goalCards)
        return groups
    }

    private fun select(personal: Boolean) {
        if (memory.personal == personal) return
        memory.personal = personal
        memory.scroll = 0.0
        rebuildWidgets()
    }

    private fun send(action: TimerAction, key: String = "", value: String = "") = TimerMenu.send(action, personal, key, value)

    private fun confirmReset() = minecraft.gui.setScreen(ConfirmScreen({ reset ->
        if (reset) send(TimerAction.RESET)
        minecraft.gui.setScreen(this)
    }, tr("fabric.menu.resetTitle"), tr(if (personal) "fabric.menu.resetPersonal" else "fabric.menu.resetText")))

    fun edit(entry: DesignEntry?) {
        // A new design starts in the simple editor
        val design = entry?.design ?: TimerStyle().apply(TimerPresets.CLASSIC.design.copy(name = trPlain("fabric.editor.newName")))
        // Presets and designs of others can only be copied, the copy gets a new id
        val own = entry != null && entry.editable
        val id = if (own) entry.id else UUID.randomUUID().toString()
        val copy = if (own) design else design.copy(name = if (entry == null) design.name else trPlain("fabric.editor.copyName", design.name).take(30))
        minecraft.gui.setScreen(DesignScreen(this, id, copy, own))
    }

    override fun tick() {
        animator = TimerFormat.animate(animator, (TimerMenu.design(TimerMenu.info(personal).design)?.design?.running?.animationSpeed ?: 0f))
    }

    override fun refresh() {
        val typing = timeField?.isFocused == true
        val text = timeField?.value
        rebuildWidgets()
        if (typing && text != null) {
            timeField?.value = text
            setFocused(timeField)
        }
    }

    override fun isPauseScreen() = false

    /** One design: its look on a plate and its name. Left click uses it, right click edits it or a copy */
    private inner class DesignCard(private val entry: DesignEntry, private val selected: Boolean) :
        AbstractWidget(0, 0, SettingCard.width(), SettingCard.height(), Component.literal(entry.design.name)) {
        private val plate = TimerPlate()
        private var animator = 0f
        private var last = 0L

        override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
            val t = theme
            graphics.sprite(if (isHovered) t.cardHover else t.card, x, y, width, height)
            val part = entry.design.running ?: return
            val now = System.currentTimeMillis()
            if (now - last >= 50) {
                animator = TimerFormat.animate(animator, part.animationSpeed)
                last = now
            }
            val text = plate.text(part, SAMPLE, animator)
            val plateWidth = maxOf(TimerPlate.MIN_WIDTH, font.width(text) + 14)
            val nameX = x + 6
            val nameWidth = width - plateWidth - 18
            val middle = y + height / 2
            plate.render(graphics, font, text, "normal", right - 6 - plateWidth / 2, middle - TimerPlate.HEIGHT / 2)
            if (compact) graphics.text(font, cut(font, message.string, nameWidth), nameX, middle - 4, t.colors.name, t.colors.cardShadow)
            else {
                graphics.text(font, cut(font, message.string, nameWidth), nameX, middle - 8, t.colors.name, t.colors.cardShadow)
                val owner = if (entry.preset) trPlain("fabric.menu.preset") else entry.design.owner
                Small.text(graphics, font, cut(font, owner, nameWidth), nameX, middle + 2, t.colors.desc, t.colors.cardShadow)
            }
            if (selected) graphics.sprite(t.cardOn, x - 1, y - 1, width + 2, height + 2)
            if (isHovered) graphics.themeTooltip(font, listOf(message, hint("fabric.menu.hintUse"), hint(if (entry.editable) "fabric.menu.hintEdit" else "fabric.menu.hintCopy")), mouseX, mouseY)
        }

        override fun isValidClickButton(buttonInfo: MouseButtonInfo) =
            buttonInfo.button() == InputConstants.MOUSE_BUTTON_LEFT || buttonInfo.button() == InputConstants.MOUSE_BUTTON_RIGHT

        override fun onClick(event: MouseButtonEvent, doubleClick: Boolean) {
            if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) edit(entry) else if (!selected) send(TimerAction.DESIGN, entry.id)
        }

        override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)
    }

    private inner class NewDesignCard : AbstractWidget(0, 0, SettingCard.width(), SettingCard.height(), tr("items.createDesign.n")) {
        override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
            val t = theme
            graphics.sprite(if (isHovered) t.cardHover else t.card, x, y, width, height)
            val text = "+ " + message.string
            graphics.text(font, text, x + (width - font.width(text)) / 2, y + (height - 8) / 2, if (isHovered) t.colors.selected else t.colors.name, t.colors.cardShadow)
            if (isHovered) graphics.themeTooltip(font, listOf(message) + trPlain("items.createDesign.l").split('\n').map { Component.literal(it).withStyle(ChatFormatting.GRAY) }, mouseX, mouseY)
        }

        override fun onClick(event: MouseButtonEvent, doubleClick: Boolean) = edit(null)
        override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)
    }

    companion object {
        /** 1 day, 2 hours, 5 minutes and 20 seconds, like the examples of the formats */
        const val SAMPLE = 93_920_450L
    }
}
