package de.miraculixx.mchallenge.fabric.utils

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.serialization.Serializable
import net.minecraft.core.BlockPos
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.block.state.BlockState

/**
 * Tiles on top of blocks that only exist for the players: the world stays as it is. Players with the mod draw them,
 * others get fake blocks nearby. [color] of a tile is its color for the mod and [look] its block for the others
 */
class Trails(private val ctx: ChallengeContext, private val look: (Int) -> BlockState) {
    /** @param tiles position to color, 0 removes the tile */
    @Serializable
    data class Update(val dimension: String, val tiles: Map<Long, Int>, val reset: Boolean = false)

    private val tiles = HashMap<ServerLevel, HashMap<Long, Int>>()
    private val sent = HashMap<ServerPlayer, MutableSet<Long>>()
    private val event = ctx.event("trail", Update.serializer())
    var visible = true

    operator fun get(level: ServerLevel, pos: BlockPos) = tiles[level]?.get(pos.asLong())

    fun all(level: ServerLevel): Map<Long, Int> = tiles[level].orEmpty()

    fun set(level: ServerLevel, pos: BlockPos, color: Int) {
        val map = tiles.getOrPut(level) { HashMap() }
        if (color == 0) {
            if (map.remove(pos.asLong()) == null) return
        } else if (map.put(pos.asLong(), color) == color) return
        if (visible) send(level, mapOf(pos.asLong() to color))
    }

    fun clear() {
        tiles.forEach { (level, map) -> send(level, map.keys.associateWith { 0 }) }
        tiles.clear()
    }

    /** Everything for one player, after joining or a start */
    fun sync(player: ServerPlayer) {
        if (!visible || !CoreNetwork.hasMod(player)) return
        tiles.forEach { (level, map) -> event.send(player, Update(level.dimension().identifier().toString(), map, true)) }
    }

    /** Fake blocks of vanilla players come again after chunks were sent new, so this runs every few seconds */
    fun refresh() {
        if (!visible) return
        ctx.players.filterNot { CoreNetwork.hasMod(it) }.forEach { player ->
            val shown = sent.getOrPut(player) { HashSet() }
            val near = tiles[player.level()].orEmpty().filterKeys { BlockPos.of(it).distManhattan(player.blockPosition()) <= RANGE }
            shown.removeIf { it !in near }
            near.forEach { (pos, color) ->
                player.connection.send(ClientboundBlockUpdatePacket(BlockPos.of(pos), look(color)))
                shown.add(pos)
            }
        }
    }

    private fun send(level: ServerLevel, changes: Map<Long, Int>) {
        if (changes.isEmpty()) return
        val update = Update(level.dimension().identifier().toString(), changes)
        ctx.players.forEach { player ->
            if (CoreNetwork.hasMod(player)) return@forEach event.send(player, update)
            if (player.level() != level) return@forEach
            changes.forEach { (pos, color) ->
                val block = BlockPos.of(pos)
                if (block.distManhattan(player.blockPosition()) > RANGE) return@forEach
                player.connection.send(ClientboundBlockUpdatePacket(block, if (color == 0) level.getBlockState(block) else look(color)))
                if (color == 0) sent[player]?.remove(pos) else sent.getOrPut(player) { HashSet() }.add(pos)
            }
        }
    }

    private companion object {
        const val RANGE = 48
    }
}
