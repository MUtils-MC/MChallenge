package de.miraculixx.mchallenge.fabric.challenge

import de.miraculixx.mchallenge.fabric.logger
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mutils.fabric.event.Listener
import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import de.miraculixx.mutils.fabric.world.TempWorlds
import de.miraculixx.mutils.fabric.world.TempWorlds.Kind
import de.miraculixx.mutils.fabric.world.WorldShaper
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.level.TicketType
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.Level
import net.minecraft.world.level.WorldGenLevel
import net.minecraft.world.level.biome.BiomeSource
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.chunk.ChunkAccess
import net.minecraft.world.level.portal.TeleportTransition
import net.minecraft.world.phys.Vec3
import java.util.UUID
import java.util.concurrent.CompletableFuture
import kotlin.random.Random

/** A rule of a world challenge for the shared temporary worlds */
interface WorldRule : WorldShaper {
    fun biomes(kind: Kind, source: BiomeSource): BiomeSource = source

    /** Rules with a lower order run first in [finish] */
    val order: Int get() = 0
}

/**
 * The temporary worlds of the world challenges. All running ones share one set of overworld, nether and end with all their rules.
 * It replaces the normal worlds for portals and respawns. When the challenges stop, players come back to where they were
 */
class ChallengeWorlds(private val session: ChallengeSession) {
    private data class Back(val level: ResourceKey<Level>, val pos: Vec3, val yRot: Float, val xRot: Float)

    /** Built worlds that wait for [swap] */
    class Next internal constructor(internal val levels: Map<Kind, ServerLevel>, internal val loaded: CompletableFuture<*>)

    private val rules = LinkedHashMap<Challenges, WorldRule>()
    private val back = HashMap<UUID, Back>()
    private val temp get() = session.scope.worlds
    private val server get() = session.server
    private var levels: Map<Kind, ServerLevel> = emptyMap()
    private var join: Listener<PlayerJoinEvent>? = null
    private var builds = 0
    private var seed = 0L
    private var spawn: Vec3? = null
    private val pending = ArrayList<Next>()

    val active get() = levels.isNotEmpty()
    operator fun get(kind: Kind) = levels[kind]
    fun isChallengeWorld(level: Level) = level in levels.values

    /** In [FabricChallenge.start], the worlds are built after all challenges started */
    fun add(challenge: Challenges, rule: WorldRule) {
        rules[challenge] = rule
    }

    internal fun open() {
        if (rules.isEmpty()) return
        seed = Random.nextLong()
        levels = build()
        val overworld = levels.getValue(Kind.OVERWORLD)
        temp.findSpawn(overworld, BlockPos(0, 64, 0)).thenAccept { pos ->
            server.execute {
                if (levels[Kind.OVERWORLD] != overworld) return@execute
                temp.setSpawn(overworld, BlockPos.containing(pos))
                spawn = pos
                server.playerList.players.forEach { enter(it) }
            }
        }
        join = session.scope.events.listen<PlayerJoinEvent>(true) { if (spawn != null) enter(it.player) }
    }

    internal fun close() {
        join?.unregister()
        join = null
        pending.forEach { next -> next.levels.values.forEach { temp.remove(it) } }
        pending.clear()
        if (levels.isEmpty()) return rules.clear()
        server.playerList.players.forEach { leave(it) }
        levels.values.forEach { temp.remove(it) }
        levels = emptyMap()
        rules.clear()
        back.clear()
        spawn = null
    }

    /** New worlds with the same seed, loaded around every player in a challenge world. [rules] may have changed since the start */
    fun prepare(): Next {
        val next = build()
        val loads = server.playerList.players.mapNotNull { player ->
            val kind = kindOf(player.level()) ?: return@mapNotNull null
            next.getValue(kind).chunkSource.addTicketAndLoadWithRadius(TicketType.PORTAL, ChunkPos.containing(player.blockPosition()), 1)
        }
        return Next(next, CompletableFuture.allOf(*loads.toTypedArray())).also { pending.add(it) }
    }

    /** Moves everyone into [next] at the same spot, with a small cave around them, and deletes the old worlds */
    fun swap(next: Next) {
        if (!pending.remove(next)) return
        val old = levels
        levels = next.levels
        val overworld = levels.getValue(Kind.OVERWORLD)
        spawn?.let { temp.setSpawn(overworld, BlockPos.containing(it)) }
        server.playerList.players.forEach { player ->
            val kind = old.entries.firstOrNull { it.value == player.level() }?.key ?: return@forEach
            val level = levels.getValue(kind)
            val pos = player.blockPosition()
            for (x in -2..2) for (y in 0..3) for (z in -2..2) level.setBlock(pos.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS)
            level.setBlock(pos.below(), Blocks.BEDROCK.defaultBlockState(), Block.UPDATE_ALL)
            player.teleport(TeleportTransition(level, player.position(), Vec3.ZERO, player.yRot, player.xRot, TeleportTransition.DO_NOTHING))
        }
        old.values.forEach { temp.remove(it) }
    }

    private fun kindOf(level: Level) = levels.entries.firstOrNull { it.value == level }?.key

    private fun build(): Map<Kind, ServerLevel> {
        val run = ++builds
        val shaper = object : WorldShaper {
            override fun terrain(chunk: ChunkAccess) = rules.values.forEach { guard { it.terrain(chunk) } }
            override fun decorate(level: WorldGenLevel, chunk: ChunkAccess) = rules.values.forEach { guard { it.decorate(level, chunk) } }
            override fun finish(chunk: ChunkAccess) = rules.values.sortedBy { it.order }.forEach { guard { it.finish(chunk) } }
        }
        val created = Kind.entries.associateWith { kind ->
            val generator = temp.generator(kind) { source -> rules.values.fold(source) { biomes, rule -> rule.biomes(kind, biomes) } }
            temp.create("challenge_${run}_${kind.name.lowercase()}", kind, seed, generator, shaper)
        }
        temp.link(created, replace = true)
        return created
    }

    private fun enter(player: ServerPlayer) {
        if (player.level() in temp.all) return
        val target = spawn ?: return
        back.putIfAbsent(player.uuid, Back(player.level().dimension(), player.position(), player.yRot, player.xRot))
        player.teleport(TeleportTransition(levels.getValue(Kind.OVERWORLD), target, Vec3.ZERO, player.yRot, player.xRot, TeleportTransition.DO_NOTHING))
    }

    private fun leave(player: ServerPlayer) {
        val saved = back[player.uuid]
        val level = saved?.let { server.getLevel(it.level) }
        if (saved == null || level == null) {
            if (player.level() !in temp.all) return
            val spawn = Vec3.atBottomCenterOf(server.overworld().respawnData.pos())
            player.teleport(TeleportTransition(server.overworld(), spawn, Vec3.ZERO, player.yRot, player.xRot, TeleportTransition.DO_NOTHING))
            return
        }
        player.teleport(TeleportTransition(level, saved.pos, Vec3.ZERO, saved.yRot, saved.xRot, TeleportTransition.DO_NOTHING))
    }

    /** A broken rule must not break the world generation */
    private fun guard(action: () -> Unit) = try {
        action()
    } catch (e: Exception) {
        logger.error("World rule failed", e)
    }
}
