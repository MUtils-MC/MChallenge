package de.miraculixx.mtimer.fabric.client

import de.miraculixx.mcommons.serializer.jsonPretty
import de.miraculixx.mtimer.data.*
import de.miraculixx.mtimer.fabric.TimerAction
import de.miraculixx.mutils.fabric.client.ui.*
import net.kyori.adventure.bossbar.BossBar
import net.minecraft.ChatFormatting
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.core.Holder
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.sounds.SoundEvent
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

private fun TimerDesignPart.deep() = copy(days = days.copy(), hours = hours.copy(), minutes = minutes.copy(), seconds = seconds.copy(), millis = millis.copy())

/**
 * Editor of one design. The simple mode builds the look from a few choices ([TimerStyle]), the advanced mode edits the raw MiniMessage parts.
 * Both save the same format, so old designs keep working. A change in the advanced mode makes the design hand-written
 */
class DesignScreen(private val parent: TimerScreen, private val id: String, start: TimerDesign, private val existing: Boolean) :
    MenuScreen(tr("fabric.editor.title")), TimerView {
    private var name = start.name
    private var barColor = start.barColor
    private var sound = start.stopSound.copy()
    private var style = start.style?.let { TimerStyle(it.running.copy(), it.idle.copy()) }
    private var running = (start.running ?: TimerPresets.CLASSIC.design.running!!).deep()
    private var idle = (start.idle ?: TimerPresets.CLASSIC.design.idle!!).deep()
    private var advanced = style == null
    private var idleTab = false
    private val collapsed = mutableSetOf("unit.d", "unit.h", "unit.m", "unit.s", "unit.ms")
    private var scroll = 0.0
    private val plate = TimerPlate()
    private var animator = 0f

    private fun part() = if (idleTab) idle else running
    private fun partStyle() = style?.let { if (idleTab) it.idle else it.running }
    private fun shownPart() = if (!advanced) partStyle()?.build() ?: part() else part()

    override fun init() {
        val t = theme
        val margin = MenuSettingsScreen.MARGIN
        val left = margin + 7
        val top = margin + 7
        val right = width - margin - 7
        addRenderableOnly(Renderable { graphics -> graphics.sprite(t.panel, margin, margin, width - 2 * margin, height - 2 * margin) })
        addRenderableWidget(MenuButton(20, CommonComponents.GUI_BACK, t.icons.back, label = false) { onClose() }).setPosition(left, top)
        val nameField = MenuField(font, 120, tr("fabric.editor.name"), name, 30) { name = it }
        addRenderableWidget(nameField).setPosition(left + 24, top)

        val saveWidth = font.width(tr("fabric.editor.save")) + 12
        val save = addRenderableWidget(MenuButton(saveWidth, tr("fabric.editor.save"), color = { t.colors.start }) { save() })
        save.setPosition(right - saveWidth, top)
        var buttonsLeft = save.x - 3
        if (existing) {
            val deleteWidth = font.width(tr("fabric.editor.delete")) + 12
            val delete = addRenderableWidget(MenuButton(deleteWidth, tr("fabric.editor.delete"), color = { t.colors.stop }) { confirmDelete() })
            delete.setPosition(buttonsLeft - deleteWidth, top)
            buttonsLeft = delete.x - 3
        }
        val modeWidth = font.width(tr("fabric.editor.advanced")) + 12
        val mode = MenuButton(modeWidth, tr("fabric.editor.advanced")) { switchMode() }
        mode.selected = { advanced }
        mode.setTooltip(Tooltip.create(tr("fabric.editor.advancedInfo")))
        addRenderableWidget(mode).setPosition(buttonsLeft - modeWidth, top)

        // The two looks of a design, while the timer runs and while it is paused
        var tabX = left + 24 + 120 + 8
        listOf(false to "fabric.editor.running", true to "fabric.editor.paused").forEach { (idle, key) ->
            val radio = addRenderableWidget(MenuRadio(tr(key), { idleTab == idle }) {
                idleTab = idle
                rebuild()
            })
            radio.setPosition(tabX, top + 5)
            tabX += radio.width + 8
        }

        val previewTop = top + 24
        addRenderableOnly(Renderable { graphics ->
            graphics.sprite(t.inset, left, previewTop, right - left, PREVIEW)
            val text = plate.text(shownPart(), TimerScreen.SAMPLE, animator)
            plate.render(graphics, font, text, if (idleTab) "paused" else "normal", (left + right) / 2, previewTop + (PREVIEW - TimerPlate.HEIGHT) / 2)
        })

        val gridTop = previewTop + PREVIEW + 4
        val start = scroll
        val grid = CardGrid(left, gridTop, right - left, height - margin - 7 - gridTop, SettingCard.width(), SettingCard.height(), collapsed) { scroll = it }
        addRenderableWidget(grid)
        grid.show(if (advanced) advancedGroups() else simpleGroups())
        grid.setScrollAmount(start)
    }

    private fun rebuild() = rebuildWidgets()

    private fun card(key: String, icon: net.minecraft.world.item.Item, control: AbstractWidget) =
        SettingCard(tr("fabric.editor.$key"), ItemStack(icon), trPlain("fabric.editor.${key}Info"), control)

    private fun field(start: String, length: Int = 40, change: (String) -> Unit) = MenuField(font, SettingCard.CONTROL, Component.empty(), start, length, onChange = change)

    private fun simpleGroups(): List<CardGrid.Group> {
        val ps = partStyle() ?: return emptyList()
        val t = theme
        val cards = mutableListOf(
            card("format", Items.CLOCK, MenuButton(SettingCard.CONTROL, Component.literal(ps.format.example)) {
                ps.format = TimeFormat.entries[(ps.format.ordinal + 1) % TimeFormat.entries.size]
                rebuild()
            }),
            card("millis", Items.REPEATER, toggle(ps.millis) { ps.millis = !ps.millis; rebuild() }),
            PaletteCard(ps),
            card("hex", Items.NAME_TAG, field(ps.colors.joinToString(" "), 60) { input ->
                val colors = input.split(' ', ',').filter { it.isNotBlank() }.map { if (it.startsWith("#")) it else "#$it" }
                if (colors.isNotEmpty() && colors.size <= MAX_COLORS && colors.all { PartStyle.HEX.matches(it) }) ps.colors = colors.map { it.uppercase() }
            }),
            card("animated", Items.FIREWORK_ROCKET, toggle(ps.animated) { ps.animated = !ps.animated; rebuild() }.apply {
                active = ps.colors.size > 1
                if (!active) setTooltip(Tooltip.create(tr("fabric.editor.animatedOff")))
            }),
            card("bold", Items.ANVIL, toggle(ps.bold) { ps.bold = !ps.bold; rebuild() }),
            card("italic", Items.FEATHER, toggle(ps.italic) { ps.italic = !ps.italic; rebuild() }),
            card("before", Items.OAK_SIGN, field(ps.before) { ps.before = it }),
            card("after", Items.SPRUCE_SIGN, field(ps.after) { ps.after = it }),
        )
        if (idleTab) {
            val style = style!!
            cards += card("copyRunning", Items.PAPER, MenuButton(SettingCard.CONTROL, tr("fabric.editor.copy")) {
                style.idle.apply(style.running.copy())
                rebuild()
            })
            cards += card("pausedLook", Items.GUNPOWDER, MenuButton(SettingCard.CONTROL, tr("fabric.editor.apply")) {
                style.idle.apply(PartStyle.paused(style.running))
                rebuild()
            })
        }
        return listOf(CardGrid.Group("look", tr(if (idleTab) "fabric.editor.paused" else "fabric.editor.running"), ItemStack(Items.PAINTING), cards)) +
            generalGroup(t)
    }

    private fun PartStyle.apply(from: PartStyle) {
        format = from.format
        millis = from.millis
        colors = from.colors
        animated = from.animated
        bold = from.bold
        italic = from.italic
        before = from.before
        after = from.after
    }

    /** Things of the whole design, for players without the mod and the end of a countdown */
    private fun generalGroup(t: MenuTheme): CardGrid.Group {
        val bar = MenuButton(SettingCard.CONTROL, tr("fabric.editor.bar.${barColor.name}"), color = { BAR_COLORS[barColor] ?: t.colors.text }) {
            barColor = BossBar.Color.entries[(barColor.ordinal + 1) % BossBar.Color.entries.size]
            rebuild()
        }
        val index = SOUNDS.indexOf(sound.key)
        val soundName = if (sound.key.isBlank()) tr("fabric.editor.noSound") else Component.literal(sound.key.substringAfter(':').substringAfterLast('.').replace('_', ' '))
        val soundButton = MenuButton(SettingCard.CONTROL, soundName) {
            sound.key = SOUNDS[(index + 1) % SOUNDS.size]
            playSound()
            rebuild()
        }
        soundButton.setTooltip(Tooltip.create(Component.literal(sound.key.ifBlank { "-" })))
        val pitch = MenuSlider(SettingCard.CONTROL, "", sound.pitch.toDouble(), 0.5, 2.0, 0.05, 2) {
            sound.pitch = it.toFloat()
            playSound()
        }
        return CardGrid.Group("general", tr("fabric.editor.general"), ItemStack(Items.COMPARATOR), listOf(
            card("barColor", Items.DRAGON_HEAD, bar), card("sound", Items.NOTE_BLOCK, soundButton), card("pitch", Items.AMETHYST_SHARD, pitch)
        ))
    }

    private fun playSound() {
        val id = Identifier.tryParse(sound.key)?.takeIf { sound.key.isNotBlank() } ?: return
        minecraft.soundManager.play(SimpleSoundInstance.forUI(Holder.direct(SoundEvent.createVariableRangeEvent(id)), sound.pitch, 0.6f))
    }

    private fun advancedGroups(): List<CardGrid.Group> {
        val p = part()
        val raw = listOf(
            card("syntax", Items.WRITABLE_BOOK, field(p.syntax, 200) { edit { p.syntax = it } }),
            card("prefix", Items.OAK_SIGN, field(p.prefix, 200) { edit { p.prefix = it } }),
            card("suffix", Items.SPRUCE_SIGN, field(p.suffix, 200) { edit { p.suffix = it } }),
            card("speed", Items.FIREWORK_ROCKET, MenuSlider(SettingCard.CONTROL, "", p.animationSpeed.toDouble(), 0.0, 0.1, 0.005, 3) { edit { p.animationSpeed = it.toFloat() } }),
        )
        val units = listOf("d" to p.days, "h" to p.hours, "m" to p.minutes, "s" to p.seconds, "ms" to p.millis).map { (unit, value) ->
            CardGrid.Group("unit.$unit", tr("fabric.editor.unit.$unit"), ItemStack(Items.CLOCK), listOf(
                card("unitPrefix", Items.OAK_SIGN, field(value.prefix) { edit { value.prefix = it } }),
                card("unitSuffix", Items.SPRUCE_SIGN, field(value.suffix) { edit { value.suffix = it } }),
                card("twoDigits", Items.REPEATER, toggle(value.forcedTwoDigits) { edit { value.forcedTwoDigits = !value.forcedTwoDigits }; rebuild() }),
                card("always", Items.SPYGLASS, toggle(value.visibleOnNull) { edit { value.visibleOnNull = !value.visibleOnNull }; rebuild() }),
            ))
        }
        return buildList {
            addAll(listOf(CardGrid.Group("raw", tr(if (this@DesignScreen.idleTab) "fabric.editor.paused" else "fabric.editor.running"), ItemStack(Items.WRITABLE_BOOK), raw)))
            addAll(units)
            add(this@DesignScreen.generalGroup(theme))
        }
    }

    /** A change by hand, the simple style no longer describes the design */
    private inline fun edit(change: () -> Unit) {
        change()
        style = null
    }

    fun switchMode() {
        if (advanced) {
            if (style != null) {
                advanced = false
                return rebuild()
            }
            // The simple mode can not read a design written by hand
            minecraft.gui.setScreen(ConfirmScreen({ ok ->
                if (ok) {
                    style = TimerStyle()
                    advanced = false
                }
                minecraft.gui.setScreen(this)
            }, tr("fabric.editor.simpleTitle"), tr("fabric.editor.simpleText")))
            return
        }
        style?.let {
            running = it.running.build()
            idle = it.idle.build()
        }
        advanced = true
        rebuild()
    }

    private fun build(): TimerDesign {
        val base = TimerDesign(running, idle, name.ifBlank { trPlain("fabric.editor.newName") }, barColor = barColor, stopSound = sound)
        return style?.apply(base) ?: base
    }

    fun save() {
        TimerMenu.send(TimerAction.SAVE_DESIGN, false, id, jsonPretty.encodeToString(TimerDesign.serializer(), build()))
        // A new design is used right away by the timer of the open tab
        if (!existing) TimerMenu.send(TimerAction.DESIGN, TimerMenu.memory.personal || !TimerMenu.state.admin, id)
        onClose()
    }

    private fun confirmDelete() = minecraft.gui.setScreen(ConfirmScreen({ delete ->
        if (delete) {
            TimerMenu.send(TimerAction.DELETE_DESIGN, false, id)
            onClose()
        } else minecraft.gui.setScreen(this)
    }, tr("fabric.editor.deleteTitle"), tr("fabric.editor.deleteText", name)))

    override fun tick() {
        animator = TimerFormat.animate(animator, shownPart().animationSpeed)
    }

    override fun refresh() {}

    override fun onClose() = minecraft.gui.setScreen(parent)

    override fun isPauseScreen() = false

    /** Colors to click: a click picks one color, shift and click adds it to a gradient. Chosen colors are shown below and removed by a click */
    private inner class PaletteCard(private val ps: PartStyle) : AbstractWidget(0, 0, SettingCard.width(), 0, tr("fabric.editor.colors")), FlexCard {
        private fun perRow(width: Int) = ((width - 10 + GAP) / (SWATCH + GAP)).coerceAtLeast(1)
        private fun rows(width: Int) = (PALETTE.size + perRow(width) - 1) / perRow(width)
        private fun chipsTop() = y + 17 + rows(width) * (SWATCH + GAP) + 3

        override fun heightFor(width: Int) = 17 + rows(width) * (SWATCH + GAP) + 3 + SWATCH + 6

        private fun swatchAt(mouseX: Double, mouseY: Double): Int? {
            val column = ((mouseX - x - 5) / (SWATCH + GAP)).toInt()
            val row = ((mouseY - y - 17) / (SWATCH + GAP)).toInt()
            if (mouseX < x + 5 || mouseY < y + 17 || column >= perRow(width) || row >= rows(width)) return null
            return (row * perRow(width) + column).takeIf { it < PALETTE.size }
        }

        private fun chipAt(mouseX: Double, mouseY: Double): Int? {
            if (mouseY < chipsTop() || mouseY >= chipsTop() + SWATCH || mouseX < x + 5) return null
            return ((mouseX - x - 5) / (CHIP + GAP)).toInt().takeIf { it < ps.colors.size }
        }

        override fun extractWidgetRenderState(graphics: GuiGraphicsExtractor) {
            val t = theme
            graphics.sprite(t.card, x, y, width, height)
            graphics.text(font, message, x + 6, y + 5, t.colors.name, t.colors.cardShadow)
            val hoverSwatch = if (isHovered) swatchAt(graphics.mouseX().toDouble(), graphics.mouseY().toDouble()) else null
            PALETTE.forEachIndexed { i, color ->
                val sx = x + 5 + i % perRow(width) * (SWATCH + GAP)
                val sy = y + 17 + i / perRow(width) * (SWATCH + GAP)
                graphics.fill(sx, sy, sx + SWATCH, sy + SWATCH, if (hoverSwatch == i) -1 else 0xFF000000.toInt())
                graphics.fill(sx + 1, sy + 1, sx + SWATCH - 1, sy + SWATCH - 1, 0xFF000000.toInt() or color)
            }
            val hoverChip = if (isHovered) chipAt(graphics.mouseX().toDouble(), graphics.mouseY().toDouble()) else null
            val top = chipsTop()
            ps.colors.forEachIndexed { i, hex ->
                val cx = x + 5 + i * (CHIP + GAP)
                graphics.fill(cx, top, cx + CHIP, top + SWATCH, 0xFF000000.toInt())
                graphics.fill(cx + 1, top + 1, cx + CHIP - 1, top + SWATCH - 1, 0xFF000000.toInt() or hex.removePrefix("#").toInt(16))
                if (hoverChip == i && ps.colors.size > 1) graphics.text(font, "x", cx + (CHIP - font.width("x")) / 2, top + 1, -1, true)
            }
            val hintX = x + 5 + ps.colors.size * (CHIP + GAP) + 3
            Small.text(graphics, font, cut(font, trPlain(if (ps.colors.size > 1) "fabric.editor.colorsHint" else "fabric.editor.colorsHintAdd"), right - 4 - hintX), hintX, top + 2, t.colors.desc, t.colors.cardShadow)
            if (hoverSwatch != null) graphics.themeTooltip(font, listOf(Component.literal(hex(PALETTE[hoverSwatch])).withColor(PALETTE[hoverSwatch]),
                hint("fabric.editor.hintPick"), hint("fabric.editor.hintAdd")), graphics.mouseX(), graphics.mouseY())
            else if (hoverChip != null && ps.colors.size > 1) graphics.themeTooltip(font, listOf(hint("fabric.editor.hintRemove")), graphics.mouseX(), graphics.mouseY())
        }

        override fun onClick(event: MouseButtonEvent, doubleClick: Boolean) {
            swatchAt(event.x(), event.y())?.let { i ->
                val color = hex(PALETTE[i])
                ps.colors = if (event.hasShiftDown() && ps.colors.size < MAX_COLORS) ps.colors + color else listOf(color)
                return rebuild()
            }
            chipAt(event.x(), event.y())?.let { i ->
                if (ps.colors.size < 2) return
                ps.colors = ps.colors.filterIndexed { index, _ -> index != i }
                rebuild()
            }
        }

        override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)
    }

    companion object {
        private const val PREVIEW = 30
        private const val SWATCH = 10
        private const val CHIP = 16
        private const val GAP = 2
        private const val MAX_COLORS = 6
        private fun hex(color: Int) = "#%06X".format(color and 0xFFFFFF)

        /** The 16 colors of the game, then a few warmer and softer ones */
        private val PALETTE = listOf(
            0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
            0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF,
            0xFF7A00, 0xFFD27F, 0xE8364A, 0xFF9AC8, 0x9B5CFF, 0x4CC9F0, 0x7BE495, 0xC8A27A,
        )
        private val SOUNDS = listOf(
            "minecraft:entity.ender_dragon.growl", "minecraft:block.note_block.pling", "minecraft:entity.player.levelup", "minecraft:block.bell.use",
            "minecraft:ui.toast.challenge_complete", "minecraft:entity.wither.spawn", "minecraft:block.beacon.deactivate", "",
        )
        private val BAR_COLORS = mapOf(
            BossBar.Color.PINK to 0xFFFF77C6.toInt(), BossBar.Color.BLUE to 0xFF5FA8FF.toInt(), BossBar.Color.RED to 0xFFFF5555.toInt(),
            BossBar.Color.GREEN to 0xFF55FF55.toInt(), BossBar.Color.YELLOW to 0xFFFFFF55.toInt(), BossBar.Color.PURPLE to 0xFFAA55FF.toInt(),
        )
    }
}
