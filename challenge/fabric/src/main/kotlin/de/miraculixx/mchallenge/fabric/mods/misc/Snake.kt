package de.miraculixx.mchallenge.fabric.mods.misc

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.utils.Trails
import de.miraculixx.mutils.fabric.event.*
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.block.Blocks
import java.util.*

/**
 * A snake runs ahead of every player in the direction they look, the player has to stay on it. It gets longer with levels.
 * The snake lies on the world, only over air it places real blocks for the time it is there and goes down one block each step
 */
class Snake(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private class Body(val level: ServerLevel, val tiles: ArrayDeque<BlockPos> = ArrayDeque(), var progress: Int = 0)

    private val speed = ctx.int("speed")
    private val length = ctx.int("length")
    private val snakes = HashMap<UUID, Body>()
    private val placed = HashMap<ServerLevel, MutableSet<BlockPos>>()
    private val trails = Trails(ctx) { if (it == HEAD) Blocks.GLAZED_TERRACOTTA.lime().defaultBlockState() else Blocks.GLAZED_TERRACOTTA.red().defaultBlockState() }

    init {
        ctx.task(1, 1) {
            ctx.playing.forEach { player ->
                val body = snakes[player.uuid]?.takeIf { it.level == player.level() } ?: return@forEach begin(player)
                body.progress += speed
                while (body.progress >= 20) {
                    body.progress -= 20
                    if (!step(player, body)) return@forEach
                }
                check(player, body)
            }
        }
        ctx.task(40, 40) { trails.refresh() }
        ctx.listen<BlockBreakEvent> { if (it.pos in placed[it.player.level()].orEmpty()) it.cancelled = true }
        ctx.listen<ExplosionEvent> { event -> placed[event.level]?.let { set -> event.blocks.removeIf { it in set } } }
        ctx.listen<EntityDiedEvent> { (it.entity as? ServerPlayer)?.let { player -> end(player) } }
        ctx.listen<PlayerQuitEvent>(whilePaused = true) { end(it.player) }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) { trails.sync(it.player) }
    }

    override fun start(): Boolean {
        ctx.players.forEach { trails.sync(it) }
        return true
    }

    override fun stop() {
        snakes.keys.toList().forEach { uuid -> snakes.remove(uuid)?.let { remove(it) } }
        trails.clear()
    }

    private fun begin(player: ServerPlayer) {
        snakes.remove(player.uuid)?.let { remove(it) }
        if (!player.onGround()) return
        val body = Body(player.level())
        snakes[player.uuid] = body
        add(body, player.onPos.immutable())
    }

    private fun end(player: ServerPlayer) = snakes.remove(player.uuid)?.let { remove(it) }

    /** @return false when the snake bit itself */
    private fun step(player: ServerPlayer, body: Body): Boolean {
        val head = body.tiles.last()
        val forward = head.relative(player.direction)
        val level = body.level
        val next = when {
            solid(level, forward) && solid(level, forward.above()) && !solid(level, forward.above(2)) -> forward.above()
            solid(level, forward) -> forward
            forward.below().y < level.minY -> forward
            else -> forward.below()
        }
        if (trails[level, next] != null) {
            end(player)
            ctx.kill(player, "snake.hit")
            return false
        }
        trails.set(level, head, BODY)
        add(body, next)
        while (body.tiles.size > length + player.experienceLevel / 2) free(level, body.tiles.removeFirst())
        return true
    }

    // Who stands next to the snake loses. While sleeping or in the air the snake does not care
    private fun check(player: ServerPlayer, body: Body) {
        if (!player.onGround() || player.isSleeping || player.isPassenger) return
        if (trails[body.level, player.onPos] != null) return
        end(player)
        ctx.kill(player, "snake.leave")
    }

    private fun add(body: Body, pos: BlockPos) {
        val level = body.level
        if (level.getBlockState(pos).canBeReplaced()) {
            level.setBlockAndUpdate(pos, Blocks.GLAZED_TERRACOTTA.lime().defaultBlockState())
            placed.getOrPut(level) { HashSet() }.add(pos)
        }
        body.tiles.addLast(pos)
        trails.set(level, pos, HEAD)
    }

    private fun free(level: ServerLevel, pos: BlockPos) {
        trails.set(level, pos, 0)
        if (placed[level]?.remove(pos) == true) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())
    }

    private fun remove(body: Body) = body.tiles.forEach { free(body.level, it) }

    private fun solid(level: ServerLevel, pos: BlockPos) = !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty

    private companion object {
        const val HEAD = 0xFF55FF55.toInt()
        const val BODY = 0xFFE8364A.toInt()
    }
}
