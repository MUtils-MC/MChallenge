package de.miraculixx.mchallenge.fabric.mods.multiplayer

import de.miraculixx.challenge.api.settings.ComponentSerializer
import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.display.playerIcon
import de.miraculixx.mchallenge.fabric.utils.*
import de.miraculixx.mcommons.serializer.miniMessage
import de.miraculixx.mcommons.text.*
import de.miraculixx.mutils.fabric.event.*
import de.miraculixx.mutils.fabric.network.CoreNetwork
import de.miraculixx.mutils.fabric.world.TempWorlds
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.minecraft.core.BlockPos
import net.minecraft.core.Holder
import net.minecraft.core.component.DataComponents
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.level.levelgen.Heightmap
import net.minecraft.world.level.portal.TeleportTransition
import net.minecraft.world.phys.Vec3
import java.util.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * One task after another for everyone, who does the most of it wins it
 */
class MinuteBattle(ctx: ChallengeContext) : FabricChallenge(ctx) {
    override val deathsCount get() = false

    /**
     * @param score null while only the name is revealed
     * @param points for the ranking of a prompt, null in the final ranking where [score] are the points
     */
    @Serializable
    data class Row(
        val rank: Int, val name: @Serializable(with = ComponentSerializer::class) Component, val icon: String, val score: Int?, val points: Int? = null
    )

    /** What is revealed so far. @param rows best first. @param hidden number of rows that are still secret. @param count ticks the newest score counts up */
    @Serializable
    data class Board(val page: Int, val rows: List<Row>, val hidden: Int, val count: Int = 0)

    /** What comes next for a row */
    private enum class Step { NAME, SCORE, RESULT }

    private class Page(val prompt: MinutePrompt?, val rows: List<Pair<String, Row>>)

    private val time = ctx.int("time") * 60
    val prompts = MinutePrompt.pick(ctx.int("prompts")).toMutableList()
    private val teams get() = ctx.session.teams

    private val players = LinkedHashSet<UUID>()
    private val before = HashMap<UUID, Map<String, Int>>()
    private val tallies = HashMap<UUID, MutableMap<String, Int>>()
    private val results = ArrayList<Map<String, Int>>()
    private var round = 0
    private val prompt get() = prompts.getOrNull(round)
    var timeLeft = time

    private var stage: Pair<ServerLevel, Vec3>? = null
    private var pages = emptyList<Page>()
    private var page = 0
    private var shown = 0
    private var wait = 0
    private var step = Step.NAME
    private val board = ctx.globalState("board", Board.serializer().nullable, null)
    private val display = ctx.display("prompt", "clock")
    private val scoreboard = ctx.display("reveal", "nether_star", LOOK)

    init {
        ctx.listen<PlayerConsumeEvent> { event ->
            if (event.cancelled || prompt?.source != MinutePrompt.Source.FOOD || !event.item.has(DataComponents.FOOD) || event.player.uuid !in players) return@listen
            scoring(event.player) { tally(event.player).merge(ItemPools.id(event.item.item), 1, Int::plus) }
        }
        ctx.listen<PlayerQuitEvent> { collect(it.player) }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) {
            begin(it.player)
            display.show(it.player)
        }
        // A new player object can not be moved before the respawn or join is finished
        ctx.listen<PlayerJoinEvent> { event -> if (stage != null) ctx.task(1) { gather(event.player) } }
        ctx.listen<PlayerRespawnEvent> { event -> if (stage != null) ctx.task(1) { gather(event.player) } }
        ctx.listen<EntityDamageEvent> { if (prompt == null && it.entity is ServerPlayer) it.cancelled = true }
        ctx.task(20, 20) { second() }
        // Statistics have no event
        ctx.task(5, 5) { if (prompt?.source == MinutePrompt.Source.STATS) ctx.players.forEach { scoring(it) { collect(it) } } }
        ctx.task(1, 1) { reveal() }
        display.updateEach { player -> if (board.value == null) promptContent(player.locale) else null }
        scoreboard.updateEach { player -> if (board.value == null) null else revealContent(player.locale) }
    }

    override fun start(): Boolean {
        if (ctx.playing.map { teams.groupOf(it.uuid) }.distinct().size >= 2) return true
        ctx.server.broadcast("event.minuteBattle.players")
        return false
    }

    // What happens while paused must not count
    override fun register() {
        ctx.players.forEach { begin(it) }
        syncTimer()
        if (round == 0 && timeLeft == time) announce()
    }

    override fun unregister() = ctx.players.forEach { collect(it) }

    private fun title(prompt: MinutePrompt, index: Int, locale: Locale) = prompt.text(locale) + cmp(" ${index + 1}/${prompts.size}", NamedTextColor.GRAY)

    private fun promptContent(locale: Locale): DisplayContent {
        val prompt = prompt ?: return DisplayContent(locale.msg("event.minuteBattle.done"), 0f)
        return DisplayContent(title(prompt, round, locale), timeLeft / time.toFloat(), timeLeft, icon = prompt.icon)
    }

    private fun revealContent(locale: Locale): DisplayContent? {
        val current = pages.getOrNull(page) ?: return null
        val text = current.prompt?.let { title(it, page, locale) } ?: locale.msg("event.minuteBattle.final")
        return DisplayContent(text, shown / current.rows.size.toFloat(), icon = current.prompt?.icon)
    }

    // Prompts

    private fun tally(player: ServerPlayer) = tallies.getOrPut(player.uuid) { HashMap() }

    private fun begin(player: ServerPlayer) {
        val prompt = prompt ?: return
        if (player.playing) players.add(player.uuid)
        before[player.uuid] = prompt.measure(player)
    }

    private fun collect(player: ServerPlayer) {
        val prompt = prompt ?: return
        if (player.uuid !in players) return
        val now = prompt.measure(player)
        when (prompt.source) {
            MinutePrompt.Source.STATS -> {
                val old = before.put(player.uuid, now).orEmpty()
                now.forEach { (thing, amount) -> (amount - (old[thing] ?: 0)).takeIf { it > 0 }?.let { tally(player).merge(thing, it, Int::plus) } }
            }
            MinutePrompt.Source.INVENTORY -> tallies[player.uuid] = now.toMutableMap()
            MinutePrompt.Source.FOOD -> Unit
        }
    }

    /** Faint pling when [count] raises the score of the own team, not for prompts that go up all the time */
    private fun scoring(player: ServerPlayer, count: () -> Unit) {
        val prompt = prompt ?: return
        fun score() = prompt.score(teams.membersOf(teams.groupOf(player.uuid)).mapNotNull { tallies[it] })
        val old = score()
        count()
        if (score() > old && !prompt.constant) player.play(SoundEvents.NOTE_BLOCK_PLING, 0.15f, 2f, SoundSource.UI)
    }

    private fun announce() = ctx.players.forEach { player ->
        val prompt = prompt ?: return
        player.sendVanilla(player.locale.msg("event.minuteBattle.next", listOf("${round + 1}", "${prompts.size}")) + prompt.text(player.locale))
        display.cue(player, Cue.NEWS)
    }

    private fun second() {
        val prompt = prompt ?: return
        if (--timeLeft <= 0) {
            ctx.players.forEach { collect(it) }
            results += players.groupBy { teams.groupOf(it) }.mapValues { (_, members) -> prompt.score(members.mapNotNull { tallies[it] }) }
            tallies.clear()
            before.clear()
            round++
            timeLeft = time
            if (this.prompt == null) meet() else {
                ctx.players.forEach { begin(it) }
                announce()
            }
        }
        syncTimer()
        update()
    }

    private fun syncTimer() = ctx.syncTimer(if (prompt == null) 0 else timeLeft)

    private fun update() = ctx.players.forEach {
        display.show(it)
        scoreboard.show(it)
    }

    // Reveal

    private fun meet() {
        ctx.players.forEach { display.cue(it, Cue.NEWS) }
        val level = ctx.session.worlds[TempWorlds.Kind.OVERWORLD] ?: ctx.server.overworld()
        ctx.session.scope.worlds.findSpawn(level).handle { pos, _ -> pos ?: Vec3.atBottomCenterOf(level.respawnData.pos()) }.thenAccept { pos ->
            ctx.server.execute {
                if (ctx.closed) return@execute
                stage = level to pos
                ctx.players.forEach { gather(it) }
                pages = prompts.indices.map { page(prompts[it], results[it]) } + page(null, total(results))
                wait = OPENING
            }
        }
    }

    private fun gather(player: ServerPlayer) {
        val (level, pos) = stage ?: return
        if (!player.isAlive || player.hasDisconnected()) return
        if (player.isSleeping) player.stopSleepInBed(true, true)
        player.stopRiding()
        player.fallDistance = 0.0
        val (spot, yaw) = spot(level, pos, ctx.players.indexOf(player), ctx.players.size)
        player.teleport(TeleportTransition(level, spot, Vec3.ZERO, yaw, 0f, TeleportTransition.DO_NOTHING))
        player.play(SoundEvents.ENDERMAN_TELEPORT)
    }

    /** In a circle around [center] looking inwards, or in the middle where the ground is too uneven */
    private fun spot(level: ServerLevel, center: Vec3, index: Int, amount: Int): Pair<Vec3, Float> {
        val angle = 2 * PI * index / amount
        val radius = maxOf(2.5, amount * 0.25)
        val column = BlockPos.containing(center.x - sin(angle) * radius, center.y, center.z + cos(angle) * radius)
        // Without the chunk the height is the bottom of the world
        level.getChunk(column)
        val ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column)
        val spot = if (abs(ground.y - center.y) <= 3) Vec3.atBottomCenterOf(ground) else center
        return spot to Math.toDegrees(angle).toFloat() + 180
    }

    private fun page(prompt: MinutePrompt?, scores: Map<String, Int>): Page {
        val points = points(scores)
        return Page(prompt, scores.entries.sortedBy { it.value }.map { (group, score) ->
            group to Row(rank(scores, score), miniMessage.deserialize(teams.tagOf(group)), playerIcon(teams.membersOf(group).first()), score, prompt?.let { points[group] })
        })
    }

    private fun reveal() {
        val current = pages.getOrNull(page) ?: return
        val hidden = current.rows.size - shown
        if (--wait > 0) return if (board.value?.page == page) suspense(hidden) else Unit
        when {
            board.value?.page != page -> open(current)
            step == Step.SCORE -> score(current)
            step == Step.RESULT -> result(current)
            hidden > 0 -> name(current)
            else -> {
                shown = 0
                page++
                wait = 1
                if (page > pages.lastIndex) finish(current)
            }
        }
    }

    private fun open(current: Page) {
        board.value = Board(page, emptyList(), current.rows.size)
        wait = OPENING + delay(current)
        update()
        ctx.players.forEach { player ->
            player.sendVanilla(current.prompt?.text(player.locale) ?: player.locale.msg("event.minuteBattle.final"))
            scoreboard.cue(player, Cue.NEWS)
        }
    }

    private fun name(current: Page) {
        shown++
        val rows = current.rows.take(shown).map { it.second }.reversed()
        board.value = Board(page, listOf(rows.first().copy(score = null, points = null)) + rows.drop(1), current.rows.size - shown)
        step = Step.SCORE
        wait = pause(current, 30, 40)
        update()
        sound(SoundEvents.NOTE_BLOCK_PLING, 0.8f, 0.6f + 0.6f * shown / current.rows.size)
    }

    private fun score(current: Page) {
        step = Step.RESULT
        wait = pause(current, 40, 60)
        board.value = Board(page, current.rows.take(shown).map { it.second }.reversed(), current.rows.size - shown, wait)
    }

    private fun result(current: Page) {
        val row = current.rows[shown - 1].second
        val final = current.prompt == null
        step = Step.NAME
        wait = delay(current)
        ctx.players.forEach { it.sendVanilla(line(row)) }
        if (shown < current.rows.size) return sound(SoundEvents.NOTE_BLOCK_BELL, 0.6f)

        sound(Holder.direct(if (final) SoundEvents.UI_TOAST_CHALLENGE_COMPLETE else SoundEvents.PLAYER_LEVELUP))
        if (row.score != 0) current.rows.filter { it.second.rank == 1 }.forEach { (winner, first) -> celebrate(winner, first, final) }
    }

    /** The chat would cover the ranking, so it only gets it at the end */
    private fun finish(last: Page) {
        ctx.players.filter { CoreNetwork.hasMod(it) }.forEach { player ->
            player.send(player.locale.msg("event.minuteBattle.final"))
            last.rows.reversed().forEach { player.sendSystemMessage(line(it.second).native()) }
        }
        // Not while the task that called this is still running
        ctx.session.scope.tasks.run(1) { if (!ctx.closed) ctx.session.stop() }
    }

    private fun celebrate(group: String, row: Row, final: Boolean) = teams.membersOf(group).mapNotNull { ctx.server.playerList.getPlayer(it) }.forEach { player ->
        scoreboard.cue(player, Cue.GAIN, row.points?.let { "+$it" })
        player.level().sendParticles(if (final) ParticleTypes.TOTEM_OF_UNDYING else ParticleTypes.HAPPY_VILLAGER, player.x, player.y + 1, player.z, if (final) 150 else 20, 0.4, 0.6, 0.4, 0.4)
    }

    /** Ticks until the next row, longer for the best ones */
    private fun delay(current: Page): Int {
        val final = current.prompt == null
        return when (current.rows.size - shown) {
            0 -> if (final) 240 else 100
            1 -> if (final) 120 else 70
            2 -> if (final) 60 else 40
            else -> short(current)
        }
    }

    /** Ticks between the name and the score, and for counting up. [best] and [final] are for the first place */
    private fun pause(current: Page, best: Int, final: Int) = when (current.rows.size - shown) {
        0 -> if (current.prompt == null) final else best
        else -> short(current)
    }

    /** Fast with many teams */
    private fun short(current: Page) = (130 / current.rows.size).coerceIn(4, 15)

    // The score ticks up. Heartbeats, then a drum roll before the best one
    private fun suspense(hidden: Int) = when {
        step == Step.RESULT -> if (wait % 2 == 0) sound(SoundEvents.NOTE_BLOCK_HAT, 0.4f, 2f - wait / 60f) else Unit
        step == Step.SCORE || hidden != 1 -> Unit
        wait > DRUMS -> if (wait % 20 == 0) sound(Holder.direct(SoundEvents.WARDEN_HEARTBEAT)) else Unit
        wait % 2 == 0 -> sound(SoundEvents.NOTE_BLOCK_SNARE, 0.7f - 0.5f * wait / DRUMS, 1.5f - 0.7f * wait / DRUMS)
        else -> Unit
    }

    private fun sound(sound: Holder<SoundEvent>, volume: Float = 1f, pitch: Float = 1f) = ctx.players.forEach { it.play(sound, volume, pitch, SoundSource.UI) }

    private fun line(row: Row) = cmp("#${row.rank} ", if (row.rank == 1) NamedTextColor.GOLD else NamedTextColor.GRAY, bold = true) + row.name +
        cmp(" ${row.score}", NamedTextColor.WHITE) + cmp(row.points?.let { " (+$it)" } ?: "", NamedTextColor.GREEN)

    companion object {
        const val LOOK = "minute_battle"
        private const val OPENING = 40
        private const val DRUMS = 40
        private const val STEP = 5

        /** Same scores share the better rank */
        fun rank(scores: Map<String, Int>, score: Int) = 1 + scores.values.count { it > score }

        /** The last team gets 5 points, every better rank 5 more. Nothing for a score of 0 */
        fun points(scores: Map<String, Int>) = scores.mapValues { (_, score) -> if (score <= 0) 0 else (scores.size + 1 - rank(scores, score)) * STEP }

        fun total(results: List<Map<String, Int>>): Map<String, Int> {
            val points = results.map { points(it) }
            return results.flatMap { it.keys }.distinct().associateWith { group -> points.sumOf { it[group] ?: 0 } }
        }
    }
}
