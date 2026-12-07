package de.miraculixx.mchallenge.fabric.mods.multiplayer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.command.literal
import de.miraculixx.mchallenge.fabric.command.run
import de.miraculixx.mchallenge.fabric.utils.broadcast
import de.miraculixx.mchallenge.fabric.utils.send
import de.miraculixx.mchallenge.modules.challenges.Challenges
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import de.miraculixx.mutils.fabric.event.*
import de.miraculixx.mutils.fabric.world.PassableBlocks
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import java.util.UUID

/**
 * A broken block is only gone for the player who broke it. Everyone else still sees it and stands on it,
 * but touching a block someone else broke kills and leaves a red mark
 */
class BlockAsync(ctx: ChallengeContext) : FabricChallenge(ctx) {
    @Serializable
    data class Mark(val dimension: String, val x: Int, val y: Int, val z: Int)

    private val hide = ctx.bool("hide")
    private val removed = HashMap<UUID, HashMap<ResourceKey<Level>, HashSet<Long>>>()
    private val marks = ctx.globalState("marks", ListSerializer(Mark.serializer()), emptyList())
    private val added = ctx.event("removed", Long.serializer())
    private val all = ctx.event("all", ListSerializer(Long.serializer()))
    private var shown = false

    init {
        ctx.request("sync", Boolean.serializer()) { player, _ -> sendAll(player) }
        ctx.listen<BlockBreakEvent> { event ->
            event.cancelled = true
            if (touched(event.player, event.pos)) return@listen die(event.player, event.pos)
            remove(event.player, event.pos, event.state)
        }
        ctx.listen<PlayerAttackBlockEvent> { event ->
            if (!touched(event.player, event.pos)) return@listen
            event.cancelled = true
            die(event.player, event.pos)
        }
        ctx.listen<PlayerUseBlockEvent> { event ->
            if (!touched(event.player, event.hit.blockPos)) return@listen
            event.cancelled = true
            die(event.player, event.hit.blockPos)
        }
        ctx.listen<PlayerChangedWorldEvent> { sendAll(it.player) }
        ctx.listen<PlayerRespawnEvent> { sendAll(it.player) }
        ctx.listen<PlayerJoinEvent> { if (hide && !shown) ctx.session.scope.visibility.setHidden(it.player, true) }
    }

    override fun register() {
        removed.keys.forEach { rule(it) }
        if (hide && !shown) ctx.players.forEach { ctx.session.scope.visibility.setHidden(it, true) }
    }

    override fun unregister() {
        PassableBlocks.removeAll(ctx.challenge.name)
        if (hide) ctx.players.forEach { ctx.session.scope.visibility.setHidden(it, false) }
    }

    override fun stop() = reveal()

    /** Broken blocks were gone for someone, now they are gone for everyone */
    private fun reveal() {
        removed.values.flatMap { it.entries }.forEach { (dimension, blocks) ->
            val level = ctx.server.getLevel(dimension) ?: return@forEach
            blocks.forEach { level.setBlock(BlockPos.of(it), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL) }
        }
        removed.clear()
        PassableBlocks.removeAll(ctx.challenge.name)
        ctx.players.forEach { sendAll(it) }
    }

    /** Everyone sees everything again, the challenge goes on */
    fun showAll() {
        reveal()
        shown = true
        if (hide) ctx.players.forEach { ctx.session.scope.visibility.setHidden(it, false) }
        ctx.server.broadcast("event.hide.show")
    }

    private fun blocks(uuid: UUID, level: Level) = removed[uuid]?.get(level.dimension())

    private fun touched(player: ServerPlayer, pos: BlockPos): Boolean {
        val key = pos.asLong()
        if (blocks(player.uuid, player.level())?.contains(key) == true) return false
        return removed.any { (uuid, map) -> uuid != player.uuid && map[player.level().dimension()]?.contains(key) == true }
    }

    private fun remove(player: ServerPlayer, pos: BlockPos, state: BlockState) {
        val level = player.level()
        if (!player.isCreative) {
            val tool = player.mainHandItem
            if (player.hasCorrectToolForDrops(state)) Block.dropResources(state, level, pos, level.getBlockEntity(pos), player, tool.copy())
            tool.mineBlock(level, state, pos, player)
        }
        val first = player.uuid !in removed
        removed.getOrPut(player.uuid) { HashMap() }.getOrPut(level.dimension()) { HashSet() }.add(pos.asLong())
        if (first) rule(player.uuid)
        added.send(player, pos.asLong())
    }

    private fun rule(uuid: UUID) = PassableBlocks.set(uuid, ctx.challenge.name) { level, pos, _ -> blocks(uuid, level)?.contains(pos.asLong()) == true }

    private fun die(player: ServerPlayer, pos: BlockPos) {
        if (!player.playing || !player.isAlive) return
        val mark = Mark(player.level().dimension().identifier().toString(), pos.x, pos.y, pos.z)
        if (mark !in marks.value) marks.value = marks.value + mark
        ctx.kill(player, "blockAsync")
    }

    private fun sendAll(player: ServerPlayer) = all.send(player, blocks(player.uuid, player.level())?.toList() ?: emptyList())

    companion object {
        internal fun registerCommands() = CommandRegistrationCallback.EVENT.register { dispatcher, _, _ ->
            dispatcher.register(literal("blockasync") {
                then(literal("show-all", true) {
                    run { session -> (session.instance(Challenges.BLOCK_ASYNC) as? BlockAsync)?.showAll() ?: source.send("command.challenge.alreadyOff") }
                })
            })
        }
    }
}
