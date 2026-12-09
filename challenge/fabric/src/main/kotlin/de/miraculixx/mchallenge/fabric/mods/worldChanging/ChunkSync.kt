package de.miraculixx.mchallenge.fabric.mods.worldChanging

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mutils.fabric.event.*
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.Container
import net.minecraft.world.SimpleMenuProvider
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.ChestMenu
import net.minecraft.world.inventory.DispenserMenu
import net.minecraft.world.inventory.HopperMenu
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.chunk.LevelChunk

/**
 * Every block change happens in all chunks of the dimension at the same place, also in chunks that load later
 */
class ChunkSync(ctx: ChallengeContext) : FabricChallenge(ctx) {
    /** A container that stays usable from every chunk */
    private class Shared(val target: Container) : Container by target {
        override fun stillValid(player: Player) = true
    }

    private val env = ctx.bool("env")
    private val changes = HashMap<ResourceKey<Level>, LinkedHashMap<Long, BlockState>>()
    private val shared = HashMap<ResourceKey<Level>, HashMap<Long, BlockEntity>>()
    private val pending = LinkedHashSet<Pair<ServerLevel, BlockPos>>()
    private val loaded = ArrayList<LevelChunk>()
    private var applying = false

    init {
        ctx.listen<BlockPlaceEvent> { pending.add(it.player.level() to it.pos.immutable()) }
        ctx.listen<BlockBrokenEvent> { event ->
            shared[event.player.level().dimension()]?.remove(relative(event.pos))
            pending.add(event.player.level() to event.pos.immutable())
        }
        if (env) ctx.listen<ExplosionEvent> { event -> event.blocks.forEach { pending.add(event.level to it.immutable()) } }
        ctx.listen<ChunkLoadEvent> { if (!applying) loaded.add(it.chunk) }
        ctx.listen<PlayerUseBlockEvent> { event -> openShared(event) }
        ctx.task(1, 1) {
            pending.toList().also { pending.clear() }.forEach { (level, pos) -> change(level, pos) }
            loaded.toList().also { loaded.clear() }.forEach { chunk -> catchUp(chunk) }
        }
    }

    private fun relative(pos: BlockPos) = BlockPos.asLong(pos.x and 15, pos.y, pos.z and 15)

    private fun change(level: ServerLevel, pos: BlockPos) {
        val state = level.getBlockState(pos)
        val key = relative(pos)
        val map = changes.getOrPut(level.dimension()) { LinkedHashMap() }
        if (map[key] == state) return
        map[key] = state
        val origin = pos.x shr 4 to (pos.z shr 4)
        level.chunkSource.chunkMap.forEachReadyToSendChunk { chunk ->
            if (chunk.pos.x == origin.first && chunk.pos.z == origin.second) return@forEachReadyToSendChunk
            place(level, chunk, key, state)
        }
    }

    private fun catchUp(chunk: LevelChunk) {
        val level = chunk.level as? ServerLevel ?: return
        changes[level.dimension()]?.forEach { (key, state) -> place(level, chunk, key, state) }
    }

    private fun place(level: ServerLevel, chunk: LevelChunk, key: Long, state: BlockState) {
        val pos = BlockPos(chunk.pos.minBlockX + BlockPos.getX(key), BlockPos.getY(key), chunk.pos.minBlockZ + BlockPos.getZ(key))
        val current = chunk.getBlockState(pos)
        if (current == state || current.block in PROTECTED) return
        applying = true
        level.setBlock(pos, state, Block.UPDATE_CLIENTS)
        applying = false
    }

    private fun openShared(event: PlayerUseBlockEvent) {
        val player = event.player
        if (player.isSecondaryUseActive) return
        val level = player.level()
        val pos = event.hit.blockPos
        val entity = level.getBlockEntity(pos) as? Container ?: return
        if (entity.containerSize !in setOf(5, 9, 27, 54)) return
        val map = shared.getOrPut(level.dimension()) { HashMap() }
        val key = relative(pos)
        val target = map[key]?.takeIf { !it.isRemoved && it is Container && it.containerSize == entity.containerSize } ?: (entity as BlockEntity).also { map[key] = it }
        if (target === entity) return
        event.cancelled = true
        open(player, Shared(target as Container), (entity as BlockEntity).blockState.block.name)
    }

    private fun open(player: ServerPlayer, container: Container, name: net.minecraft.network.chat.Component) {
        player.openMenu(SimpleMenuProvider({ id, inventory, _ ->
            when (container.containerSize) {
                5 -> HopperMenu(id, inventory, container)
                9 -> DispenserMenu(id, inventory, container)
                27 -> ChestMenu.threeRows(id, inventory, container)
                else -> ChestMenu.sixRows(id, inventory, container)
            }
        }, name))
    }

    private companion object {
        val PROTECTED = setOf(Blocks.END_PORTAL_FRAME, Blocks.END_PORTAL, Blocks.NETHER_PORTAL, Blocks.BEDROCK)
    }
}
