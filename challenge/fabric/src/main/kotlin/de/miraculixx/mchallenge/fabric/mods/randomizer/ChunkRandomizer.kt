package de.miraculixx.mchallenge.fabric.mods.randomizer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mchallenge.fabric.utils.play
import de.miraculixx.mchallenge.modules.mods.randomizer.chunkEnter.ChunkEnterMode
import de.miraculixx.mutils.fabric.event.EntityDiedEvent
import de.miraculixx.mutils.fabric.event.PlayerMoveEvent
import de.miraculixx.mutils.fabric.event.PlayerQuitEvent
import de.miraculixx.mutils.fabric.network.CoreNetwork
import de.miraculixx.mutils.fabric.world.EntityCages
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import net.minecraft.core.BlockPos
import net.minecraft.core.Holder
import net.minecraft.core.particles.ColorParticleOption
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.core.registries.Registries
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.effect.MobEffect
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.Mob
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.border.WorldBorder
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import java.util.UUID

/**
 * Entering a chunk triggers a chunk action: random effect, mob arena or one block replacement
 */
class ChunkRandomizer(ctx: ChallengeContext) : FabricChallenge(ctx) {
    /** What the client draws around the chunk of the player */
    @Serializable
    data class Visual(val dimension: String, val x: Int, val z: Int, val mode: ChunkEnterMode, val color: Int)

    private data class Key(val level: ResourceKey<Level>, val x: Int, val z: Int)
    private class Action(val mode: ChunkEnterMode, val effect: Holder<MobEffect>? = null)
    /** A mob that keeps [players] in its chunk until it is dead */
    private class Fight(val mob: UUID, val level: ServerLevel, val chunk: ChunkPos, val players: MutableSet<UUID> = HashSet())

    private val onlyNew = ctx.bool("onlyNew")
    private val mode = ChunkEnterMode.valueOf(ctx.enum("mode"))
    private val actions = HashMap<Key, Action>()
    private val effects = HashMap<UUID, Holder<MobEffect>>()
    private val fights = HashMap<Key, Fight>()
    private val locks = HashMap<UUID, Fight>()
    private val visual = ctx.playerState("visual", Visual.serializer().nullable, null)
    private val allEffects = ctx.server.registryAccess().lookupOrThrow(Registries.MOB_EFFECT).listElements().toList().filter { !it.value().isInstantaneous }
    private val mobs = ItemPools.randomMobs

    init {
        ctx.listen<PlayerMoveEvent> { event ->
            val player = event.player
            val from = ChunkPos.containing(BlockPos.containing(event.from))
            val to = ChunkPos.containing(BlockPos.containing(event.to))
            if (from == to || !player.playing) return@listen
            // Locked players stay in their chunk
            if (locks[player.uuid]?.let { it.level == player.level() && it.chunk != to } == true) {
                event.cancelled = true
                return@listen
            }
            enter(player, to)
        }
        ctx.listen<EntityDiedEvent> { event ->
            val entity = event.entity
            if (entity is ServerPlayer) return@listen clear(entity)
            fights.values.firstOrNull { it.mob == entity.uuid }?.let { end(it) }
        }
        ctx.listen<PlayerQuitEvent>(whilePaused = true) { clear(it.player) }
        ctx.task(20, 20) { checkFights() }
        ctx.task(10, 10) { particles() }
    }

    override fun unregister() {
        fights.values.toList().forEach { end(it) }
        ctx.players.forEach { clear(it) }
    }

    private fun enter(player: ServerPlayer, chunk: ChunkPos) {
        clearEffect(player)
        visual[player] = null
        val level = player.level()
        val key = Key(level.dimension(), chunk.x, chunk.z)
        fights[key]?.let { return join(player, it) }
        actions[key]?.let { known ->
            when (known.mode) {
                ChunkEnterMode.EFFECT -> known.effect?.let { applyEffect(player, it, chunk) }
                else -> Unit
            }
            return
        }
        val rolled = if (mode == ChunkEnterMode.MIXED) SINGLE.random() else mode
        val action = when (rolled) {
            ChunkEnterMode.MOB -> {
                fight(player, key, chunk)
                Action(ChunkEnterMode.MOB)
            }
            ChunkEnterMode.EFFECT -> {
                val effect = allEffects.random()
                applyEffect(player, effect, chunk)
                Action(ChunkEnterMode.EFFECT, effect = effect)
            }
            else -> {
                val block = ItemPools.fullBlocks.random().defaultBlockState()
                replace(level, chunk, block)
                block.getSounds(level).breakSound.ifPresent { player.play(it, 0.7f, 0.8f) }
                Action(ChunkEnterMode.BLOCK)
            }
        }
        if (onlyNew) actions[key] = action
    }

    private fun show(player: ServerPlayer, chunk: ChunkPos, mode: ChunkEnterMode, color: Int) {
        visual[player] = Visual(player.level().dimension().identifier().toString(), chunk.x, chunk.z, mode, color)
    }

    private fun applyEffect(player: ServerPlayer, effect: Holder<MobEffect>, chunk: ChunkPos) {
        effects[player.uuid] = effect
        player.addEffect(MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, 0, false, true, true))
        show(player, chunk, ChunkEnterMode.EFFECT, effect.value().color)
        player.play(SoundEvents.BREWING_STAND_BREW, 0.5f)
    }

    private fun clearEffect(player: ServerPlayer) = effects.remove(player.uuid)?.let { player.removeEffect(it) }

    private fun clear(player: ServerPlayer) {
        leave(player.uuid)
        clearEffect(player)
        visual[player] = null
    }

    /** Without neighbor updates, like the chunk was generated this way */
    private fun replace(level: ServerLevel, chunk: ChunkPos, block: BlockState) {
        val pos = BlockPos.MutableBlockPos()
        for (y in level.minY + 1 until level.maxY) for (x in chunk.minBlockX..chunk.maxBlockX) for (z in chunk.minBlockZ..chunk.maxBlockZ) {
            val state = level.getBlockState(pos.set(x, y, z))
            if (state.isAir || state.`is`(block.block) || BLACKLIST.any { state.`is`(it) } || !state.fluidState.isEmpty) continue
            level.setBlock(pos, block, Block.UPDATE_CLIENTS or Block.UPDATE_KNOWN_SHAPE)
        }
    }

    private fun fight(player: ServerPlayer, key: Key, chunk: ChunkPos) {
        val level = player.level()
        val mob = mobs.random().spawn(level, spawnSpot(level, chunk, player.blockY), EntitySpawnReason.TRIGGERED) as? LivingEntity ?: return
        mob.setGlowingTag(true)
        (mob as? Mob)?.apply {
            setPersistenceRequired()
            target = player
        }
        EntityCages.set(mob, AABB(chunk.minBlockX.toDouble(), 0.0, chunk.minBlockZ.toDouble(), chunk.maxBlockX + 1.0, 0.0, chunk.maxBlockZ + 1.0))
        val fight = Fight(mob.uuid, level, chunk)
        fights[key] = fight
        join(player, fight)
    }

    private fun join(player: ServerPlayer, fight: Fight) {
        fight.players.add(player.uuid)
        locks[player.uuid] = fight
        player.connection.send(ClientboundInitializeBorderPacket(border(fight.chunk)))
        show(player, fight.chunk, ChunkEnterMode.MOB, MOB_COLOR)
        player.play(SoundEvents.BEACON_ACTIVATE, 0.6f, 0.7f)
    }

    private fun border(chunk: ChunkPos) = WorldBorder().apply {
        setCenter(chunk.minBlockX + 8.0, chunk.minBlockZ + 8.0)
        setSize(16.0)
        warningBlocks = 0
    }

    private fun spawnSpot(level: ServerLevel, chunk: ChunkPos, near: Int): BlockPos {
        val x = chunk.minBlockX + 8
        val z = chunk.minBlockZ + 8
        val start = near.coerceIn(level.minY, level.maxY - 3)
        for (y in start..(start + 6).coerceAtMost(level.maxY - 2)) {
            val pos = BlockPos(x, y, z)
            if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty) return pos
        }
        return BlockPos(x, start, z)
    }

    /** Dead or gone mobs free their players, the others keep hunting. Only teleports can take a mob out of its cage */
    private fun checkFights() = fights.values.toList().forEach { fight ->
        val mob = fight.level.getEntity(fight.mob) as? LivingEntity
        if (mob == null || !mob.isAlive) return@forEach end(fight)
        if (mob is Mob && mob.target?.isAlive != true) mob.target = fight.players.mapNotNull { ctx.server.playerList.getPlayer(it) }.minByOrNull { it.distanceToSqr(mob) }
        if (ChunkPos.containing(mob.blockPosition()) != fight.chunk) mob.teleportTo(fight.chunk.minBlockX + 8.5, mob.y, fight.chunk.minBlockZ + 8.5)
    }

    /** A player who died or left. The last one takes the mob with them */
    private fun leave(uuid: UUID) {
        val fight = locks.remove(uuid) ?: return
        fight.players.remove(uuid)
        if (fight.players.isEmpty()) end(fight)
    }

    private fun end(fight: Fight) {
        fights.values.remove(fight)
        EntityCages.remove(fight.mob)
        (fight.level.getEntity(fight.mob) as? LivingEntity)?.takeIf { it.isAlive }?.discard()
        fight.players.forEach { uuid ->
            locks.remove(uuid)
            val player = ctx.server.playerList.getPlayer(uuid) ?: return@forEach
            player.connection.send(ClientboundInitializeBorderPacket(player.level().worldBorder))
            visual[player] = null
            player.play(SoundEvents.BEACON_DEACTIVATE, 0.6f, 1.2f)
        }
    }

    /** Players without the mod see the edges of their locked or effect chunk as particles */
    private fun particles() = ctx.players.forEach { player ->
        if (CoreNetwork.hasMod(player)) return@forEach
        val shown = visual[player] ?: return@forEach
        val level = player.level()
        if (level.dimension().identifier().toString() != shown.dimension) return@forEach
        val particle: ParticleOptions =
            if (shown.mode == ChunkEnterMode.MOB) ParticleTypes.SOUL_FIRE_FLAME else ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, shown.color or (0xFF shl 24))
        val y = player.y + 1
        val x0 = shown.x * 16.0
        val z0 = shown.z * 16.0
        for (i in 0..15 step 2) listOf(Vec3(x0 + i + 0.5, y, z0), Vec3(x0 + i + 0.5, y, z0 + 16), Vec3(x0, y, z0 + i + 0.5), Vec3(x0 + 16, y, z0 + i + 0.5)).forEach {
            level.sendParticles(player, particle, false, false, it.x, it.y, it.z, 1, 0.0, 0.1, 0.0, 0.0)
        }
    }

    private companion object {
        val SINGLE = listOf(ChunkEnterMode.MOB, ChunkEnterMode.EFFECT, ChunkEnterMode.BLOCK)
        val BLACKLIST = listOf(Blocks.BEDROCK, Blocks.END_PORTAL, Blocks.END_PORTAL_FRAME, Blocks.NETHER_PORTAL)
        const val MOB_COLOR = 0x55C7FF
    }
}
