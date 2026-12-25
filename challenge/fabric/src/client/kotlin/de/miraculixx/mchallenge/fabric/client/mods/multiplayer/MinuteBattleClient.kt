package de.miraculixx.mchallenge.fabric.client.mods.multiplayer

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.client.display.*
import de.miraculixx.mchallenge.fabric.display.DisplayData
import de.miraculixx.mchallenge.fabric.mods.multiplayer.MinuteBattle
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mutils.fabric.client.ui.uiSprite
import kotlinx.serialization.builtins.nullable
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Remembers when each part of the ranking was revealed, [MinuteBattleHud] draws it */
class MinuteBattleClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    class Line(var row: MinuteBattle.Row) {
        val name = row.name.native()
        val icon = HudIcon(row.icon)
        val since = now()
        var countAt = 0L
        var count = 0L

        /** The score is there and stands still */
        val done get() = row.score != null && now() - countAt >= count
    }

    private val board = ctx.state("board", MinuteBattle.Board.serializer().nullable, null) { update(it) }
    private var page = -1

    /** Revealed teams, best first */
    val lines = ArrayList<Line>()
    val hidden get() = board.value?.hidden ?: 0
    var pageAt = 0L
        private set

    override fun start() {
        update(board.value)
        current = this
    }

    private fun update(board: MinuteBattle.Board?) {
        if (board == null) return
        if (board.page != page) {
            lines.clear()
            page = board.page
            pageAt = now()
        }
        board.rows.take(board.rows.size - lines.size).reversed().forEach { lines.add(0, Line(it)) }
        val newest = lines.firstOrNull() ?: return
        if (newest.row.score == null && board.rows.first().score != null) {
            newest.countAt = now()
            newest.count = board.count * 50L
        }
        newest.row = board.rows.first()
    }

    companion object {
        /** Stays after the stop, so the ranking can leave the screen */
        var current: MinuteBattleClient? = null
            private set
    }
}

/** The ranking in the middle of a dark screen. Every place has its row from the start, they are revealed from the last to the best */
class MinuteBattleHud(data: DisplayData) : HudPlate(data) {
    private var title: Component = data.text.native()
    private var icon = HudIcon(data.icon)

    override fun changed(old: DisplayData, new: DisplayData) {
        title = new.text.native()
        if (new.icon != icon.id) icon = HudIcon(new.icon)
    }

    override fun render(graphics: GuiGraphicsExtractor, font: Font, top: Int): Int {
        val battle = MinuteBattleClient.current ?: return 0
        val places = battle.lines.size + battle.hidden
        val rows = min(places, (graphics.guiHeight() - 2 * MARGIN - HEADER) / ROW)
        val width = min(MAX_WIDTH, graphics.guiWidth() - 2 * MARGIN)
        val height = HEADER + rows * ROW
        val x = (graphics.guiWidth() - width) / 2
        val y = (graphics.guiHeight() - height) / 2
        val slid = y - ((y + height) * slide).roundToInt()

        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), argb(DARK, 0.7f * (1 - slide)))
        header(graphics, font, x + shake(), slid, width)
        val scroll = (scroll(battle, places - rows) * ROW).roundToInt()
        val list = slid + HEADER
        graphics.enableScissor(0, list, graphics.guiWidth(), list + rows * ROW)
        for (place in 0 until places) {
            val rowY = list + place * ROW - scroll
            // The places appear from top to bottom
            if (rowY <= list - ROW || rowY >= list + rows * ROW || !calmMotion && now() - battle.pageAt < (rowY - list) / ROW * 2 * FRAME) continue
            val line = battle.lines.getOrNull(place - battle.hidden)
            if (line != null) row(graphics, font, line, x, rowY, width) else secret(graphics, font, place, battle.hidden, x, rowY, width)
        }
        graphics.disableScissor()
        return 0
    }

    /** Places above the visible ones. The next secret place stays in view */
    private fun scroll(battle: MinuteBattleClient, most: Int): Float {
        fun at(hidden: Int) = (hidden - 1).coerceIn(0, most).toFloat()
        val newest = battle.lines.firstOrNull() ?: return at(battle.hidden)
        val moved = if (calmMotion) 1f else stepped(newest.since, SLIDE)
        return at(battle.hidden + 1) + (at(battle.hidden) - at(battle.hidden + 1)) * moved
    }

    private fun header(graphics: GuiGraphicsExtractor, font: Font, x: Int, y: Int, width: Int) {
        graphics.uiSprite("plate/$state", x, y, width, Plate.HEIGHT)
        hitFlash()?.let { graphics.uiSprite("plate/flash", x, y, width, Plate.HEIGHT, it) }
        val left = x + (width - font.width(title) - 26) / 2
        graphics.uiSprite("plate/socket", left, y + 4, 20, 20)
        icon.render(graphics, left + 2, y + 6)
        graphics.text(font, title, left + 26, y + 10, argb(HudColors.TEXT))
    }

    private fun secret(graphics: GuiGraphicsExtractor, font: Font, place: Int, hidden: Int, x: Int, y: Int, width: Int) {
        val next = place == hidden - 1 && !data.paused
        val best = next && hidden == 1
        val frame = now() / FRAME
        val left = x - if (best && !calmMotion) (frame / 2 % 2).toInt() else 0
        graphics.uiSprite(if (best) "plate/warn" else "plate/paused", left, y, width, HEIGHT)
        val dots = if (next) "? ".repeat((frame / 6 % 3).toInt() + 1).trim() else "?"
        graphics.text(font, dots, left + (width - font.width(if (next) "? ? ?" else "?")) / 2, y + 7, argb(if (best) HudColors.TEXT_WARN else HudColors.TEXT_PAUSED))
    }

    private fun row(graphics: GuiGraphicsExtractor, font: Font, line: MinuteBattleClient.Line, x: Int, y: Int, width: Int) {
        val row = line.row
        val score = row.score
        val first = line.done && row.rank == 1 && score != 0
        graphics.uiSprite(if (first) "plate/success" else if (line.done) "plate/normal" else "plate/warn", x, y, width, HEIGHT)
        line.icon.render(graphics, x + 4, y + 3)

        var right = x + width - 8
        fun number(text: String, space: Int, color: Int) {
            graphics.text(font, text, right - font.width(text), y + 7, argb(color))
            right -= max(space, font.width(text)) + 6
        }
        if (row.points != null && line.done) number("+${row.points}", 18, if (row.points!! > 0) HudColors.GREEN else HudColors.TEXT_PAUSED) else if (!line.done) right -= 24
        if (score != null) {
            val counted = if (calmMotion || line.done) score else (score * stepped(line.countAt, line.count)).roundToInt()
            number("$counted", 0, if (line.done) HudColors.TEXT else HudColors.TEXT_WARN)
        }

        val rank = "#${row.rank}"
        graphics.text(font, rank, x + 24, y + 7, argb(if (first) HudColors.TEXT_WARN else HudColors.TEXT_PAUSED))
        val name = x + 28 + font.width(rank)
        graphics.enableScissor(name, y, max(name, right), y + HEIGHT)
        graphics.text(font, line.name, name, y + 7, argb(HudColors.TEXT))
        graphics.disableScissor()

        flash(line.since, HudColors.AMBER)?.let { graphics.uiSprite("plate/flash", x, y, width, HEIGHT, it) }
        if (line.done && line.count > 0) flash(line.countAt + line.count, if (first) HudColors.GREEN else HudColors.BLUE)?.let { graphics.uiSprite("plate/flash", x, y, width, HEIGHT, it) }
    }

    private fun flash(since: Long, color: Int): Int? {
        val age = now() - since
        return when {
            age < 2 * FRAME -> argb(HudColors.WHITE, 0.9f * flashStrength)
            age < 8 * FRAME -> argb(color, 0.7f * flashStrength * (1 - age / FRAME / 8f))
            else -> null
        }
    }

    companion object {
        private const val DARK = 0x17121F
        private const val MARGIN = 12
        private const val HEADER = Plate.HEIGHT + 4
        private const val HEIGHT = 22
        private const val ROW = HEIGHT + 2
        private const val MAX_WIDTH = 260

        fun register() = ClientDisplays.look(MinuteBattle.LOOK, ::MinuteBattleHud)
    }
}
