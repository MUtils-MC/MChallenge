package de.miraculixx.mchallenge.modules.mods.randomizer.chunkEnter

import de.miraculixx.challenge.api.modules.challenges.Challenge
import de.miraculixx.kpaper.event.listen
import de.miraculixx.kpaper.event.register
import de.miraculixx.kpaper.event.unregister
import de.miraculixx.kpaper.extensions.onlinePlayers
import de.miraculixx.kpaper.items.getLivingMobs
import de.miraculixx.kpaper.runnables.KPaperRunnable
import de.miraculixx.kpaper.runnables.task
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.modules.challenges.challenges
import de.miraculixx.mchallenge.modules.challenges.getSetting
import de.miraculixx.mchallenge.modules.spectator.Spectator
import de.miraculixx.mchallenge.utils.fullBlocks
import de.miraculixx.mcommons.extensions.enumOf
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket
import net.minecraft.world.level.border.WorldBorder
import org.bukkit.*
import org.bukkit.block.data.BlockData
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.EntityType
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import java.util.*

class ChunkEnterRandomizer : Challenge {
    private val onlyNew: Boolean
    private val mode: ChunkEnterMode

    private val chunkActions: MutableMap<ChunkKey, ChunkAction> = mutableMapOf()
    private val activeEffects: MutableMap<UUID, PotionEffectType> = mutableMapOf()
    private val locks: MutableMap<UUID, MobLock> = mutableMapOf()
    private val visuals: MutableMap<UUID, Visual> = mutableMapOf()
    private var watcher: KPaperRunnable? = null
    private var visualizer: KPaperRunnable? = null

    private val mobs = getLivingMobs(false).apply { removeAll(listOf(EntityType.ENDER_DRAGON, EntityType.ARMOR_STAND)) }
    private val effects by lazy { Registry.MOB_EFFECT.toList() }

    init {
        val settings = challenges.getSetting(Challenges.CHUNK_RANDOMIZER).settings
        onlyNew = settings["onlyNew"]?.toBool()?.getValue() ?: true
        mode = enumOf<ChunkEnterMode>(settings["mode"]?.toEnum()?.getValue() ?: ChunkEnterMode.MIXED.name) ?: ChunkEnterMode.MIXED
    }

    override fun start(): Boolean {
        watcher = task(true, 20, 20) { checkLocks() }
        visualizer = task(true, 10, 10) { drawBorders() }
        return true
    }

    override fun register() {
        onMove.register()
        onMobDeath.register()
        onPlayerDeath.register()
        onQuit.register()
    }

    override fun unregister() {
        onMove.unregister()
        onMobDeath.unregister()
        onPlayerDeath.unregister()
        onQuit.unregister()
        locks.keys.toSet().forEach { release(it) }
        activeEffects.keys.toSet().forEach { uuid -> Bukkit.getPlayer(uuid)?.let { clearEffect(it) } }
        visuals.clear()
    }

    override fun stop() {
        watcher?.cancel()
        visualizer?.cancel()
        watcher = null
        visualizer = null
        chunkActions.clear()
        visuals.clear()
    }

    private val onMove = listen<PlayerMoveEvent>(register = false) {
        val from = it.from
        val to = it.to
        if (from.world == to.world && from.blockX shr 4 == to.blockX shr 4 && from.blockZ shr 4 == to.blockZ shr 4) return@listen
        val player = it.player
        if (Spectator.isSpectator(player.uniqueId) || player.gameMode == GameMode.SPECTATOR) return@listen

        clearEffect(player)
        visuals.remove(player.uniqueId)
        val chunk = to.chunk
        val key = ChunkKey(chunk.world.uid, chunk.x, chunk.z)
        val known = chunkActions[key]
        if (known != null) {
            when (known.mode) {
                ChunkEnterMode.EFFECT -> known.effect?.let { effect -> applyEffect(player, effect, chunk) }
                ChunkEnterMode.BLOCK -> known.material?.let { material -> visuals[player.uniqueId] = blockVisual(chunk, material) }
                else -> Unit
            }
            return@listen
        }

        val rolled = if (mode == ChunkEnterMode.MIXED) SINGLE_MODES.random() else mode
        val action = when (rolled) {
            ChunkEnterMode.MOB -> {
                lockWithMob(player, chunk)
                ChunkAction(ChunkEnterMode.MOB, null, null)
            }

            ChunkEnterMode.EFFECT -> {
                val effect = effects.random()
                applyEffect(player, effect, chunk)
                ChunkAction(ChunkEnterMode.EFFECT, effect, null)
            }

            else -> {
                val material = replaceChunk(chunk)
                val visual = blockVisual(chunk, material)
                visuals[player.uniqueId] = visual
                player.playSound(player.location, visual.block?.soundGroup?.breakSound ?: Sound.BLOCK_STONE_BREAK, 0.7f, 0.8f)
                ChunkAction(ChunkEnterMode.BLOCK, null, material)
            }
        }
        if (onlyNew) chunkActions[key] = action
    }

    private val onMobDeath = listen<EntityDeathEvent>(register = false) { event ->
        val id = event.entity.uniqueId
        locks.entries.firstOrNull { it.value.mob == id }?.let { release(it.key) }
    }

    private val onPlayerDeath = listen<PlayerDeathEvent>(register = false) {
        release(it.player.uniqueId)
        clearEffect(it.player)
        visuals.remove(it.player.uniqueId)
    }

    private val onQuit = listen<PlayerQuitEvent>(register = false) {
        release(it.player.uniqueId)
        activeEffects.remove(it.player.uniqueId)
        visuals.remove(it.player.uniqueId)
    }

    //
    // Effect Mode
    //

    private fun applyEffect(player: Player, effect: PotionEffectType, chunk: Chunk) {
        activeEffects[player.uniqueId] = effect
        player.addPotionEffect(PotionEffect(effect, PotionEffect.INFINITE_DURATION, 0, false, true, true))
        visuals[player.uniqueId] = Visual(chunk.world.uid, chunk.x, chunk.z, ChunkEnterMode.EFFECT, effect.color, null)
        player.playSound(player.location, Sound.BLOCK_BREWING_STAND_BREW, 0.5f, 1f)
    }

    private fun clearEffect(player: Player) {
        val active = activeEffects.remove(player.uniqueId) ?: return
        player.removePotionEffect(active)
    }

    //
    // Block Mode
    //

    private fun replaceChunk(chunk: Chunk): Material {
        val material = fullBlocks.random()
        val world = chunk.world
        for (x in 0..15) {
            for (z in 0..15) {
                for (y in world.minHeight + 1 until world.maxHeight) {
                    val block = chunk.getBlock(x, y, z)
                    val type = block.type
                    if (type.isAir || BLOCK_BLACKLIST.contains(type) || type == material) continue
                    block.setType(material, false)
                }
            }
        }
        return material
    }

    private fun blockVisual(chunk: Chunk, material: Material) =
        Visual(chunk.world.uid, chunk.x, chunk.z, ChunkEnterMode.BLOCK, null, material.createBlockData())

    //
    // Mob Mode
    //

    private fun lockWithMob(player: Player, chunk: Chunk) {
        val world = chunk.world
        val entity = world.spawnEntity(spawnLocation(chunk, player.location), mobs.random()) as? LivingEntity ?: return
        entity.isGlowing = true
        entity.isPersistent = true
        entity.removeWhenFarAway = false
        (entity as? Mob)?.let {
            it.isAware = true
            it.target = player
        }

        val centerX = chunk.x * 16 + 8.0
        val centerZ = chunk.z * 16 + 8.0
        // Use a real border on solo for better mob capturing
        val previous = if (isSolo()) world.worldBorder.let { border ->
            BorderState(border.size, border.center.x, border.center.z).also {
                border.setCenter(centerX, centerZ)
                border.size = 16.0
            }
        } else {
            sendBorder(player, 16.0, centerX, centerZ)
            null
        }
        locks[player.uniqueId] = MobLock(entity.uniqueId, world.uid, chunk.x, chunk.z, previous)
        visuals[player.uniqueId] = Visual(world.uid, chunk.x, chunk.z, ChunkEnterMode.MOB, null, null)
        player.playSound(player.location, Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 0.7f)
    }

    private fun isSolo() = onlinePlayers.count { !Spectator.isSpectator(it.uniqueId) && it.gameMode != GameMode.SPECTATOR } == 1

    private fun spawnLocation(chunk: Chunk, near: Location): Location {
        val world = chunk.world
        val x = chunk.x * 16 + 8
        val z = chunk.z * 16 + 8
        val start = near.blockY.coerceIn(world.minHeight, world.maxHeight - 3)
        for (y in start..(start + 6).coerceAtMost(world.maxHeight - 2)) {
            if (world.getBlockAt(x, y, z).isPassable && world.getBlockAt(x, y + 1, z).isPassable) {
                return Location(world, x + 0.5, y.toDouble(), z + 0.5)
            }
        }
        return Location(world, x + 0.5, start.toDouble(), z + 0.5)
    }

    //
    // Visuals
    //

    private fun drawBorders() {
        visuals.entries.toSet().forEach { (owner, visual) ->
            val player = Bukkit.getPlayer(owner)
            val world = player?.world
            if (world == null || world.uid != visual.world) {
                visuals.remove(owner)
                return@forEach
            }
            val baseX = visual.x * 16
            val baseZ = visual.z * 16
            val y = player.location.y + 1.0
            for (i in 0..15 step 2) {
                val offX = baseX + i + 0.5
                val offZ = baseZ + i + 0.5
                emit(player, Location(world, offX, y, baseZ.toDouble()), visual)
                emit(player, Location(world, offX, y, baseZ + 16.0), visual)
                emit(player, Location(world, baseX.toDouble(), y, offZ), visual)
                emit(player, Location(world, baseX + 16.0, y, offZ), visual)
            }
        }
    }

    private fun emit(player: Player, location: Location, visual: Visual) {
        when (visual.mode) {
            ChunkEnterMode.MOB -> player.spawnParticle(Particle.SOUL_FIRE_FLAME, location, 1, 0.0, 0.1, 0.0, 0.0)
            ChunkEnterMode.EFFECT -> player.spawnParticle(Particle.ENTITY_EFFECT, location, 1, 0.0, 0.1, 0.0, 1.0, visual.color ?: Color.AQUA)
            else -> player.spawnParticle(Particle.BLOCK, location, 1, 0.0, 0.1, 0.0, 0.0, visual.block ?: return)
        }
    }

    /**
     * Release dead or vanished mobs and keep alive ones inside their chunk
     */
    private fun checkLocks() {
        locks.entries.toSet().forEach { (owner, lock) ->
            val entity = Bukkit.getEntity(lock.mob) as? LivingEntity
            if (entity == null || entity.isDead) {
                release(owner)
                return@forEach
            }
            val owningPlayer = Bukkit.getPlayer(owner)
            if (entity is Mob && entity.target == null && owningPlayer != null && owningPlayer.world.uid == lock.world) entity.target = owningPlayer
            val loc = entity.location
            if (loc.world.uid != lock.world || loc.blockX shr 4 != lock.x || loc.blockZ shr 4 != lock.z) {
                val world = Bukkit.getWorld(lock.world) ?: return@forEach
                entity.teleport(Location(world, lock.x * 16 + 8.5, loc.y, lock.z * 16 + 8.5))
            }
        }
    }

    private fun release(owner: UUID) {
        val lock = locks.remove(owner) ?: return
        visuals.remove(owner)
        Bukkit.getPlayer(owner)?.let { it.playSound(it.location, Sound.BLOCK_BEACON_DEACTIVATE, 0.6f, 1.2f) }
        (Bukkit.getEntity(lock.mob) as? LivingEntity)?.remove()
        val previous = lock.border
        if (previous != null) {
            Bukkit.getWorld(lock.world)?.worldBorder?.let {
                it.setCenter(previous.x, previous.z)
                it.size = previous.size
            }
        } else Bukkit.getPlayer(owner)?.let { sendBorder(it, DEFAULT_BORDER, 0.0, 0.0) }
    }

    private fun sendBorder(player: Player, size: Double, centerX: Double, centerZ: Double) {
        val border = WorldBorder().apply {
            world = (player.world as CraftWorld).handle
            setCenter(centerX, centerZ)
            this.size = size
        }
        (player as CraftPlayer).handle.connection.send(ClientboundInitializeBorderPacket(border))
    }

    private data class ChunkKey(val world: UUID, val x: Int, val z: Int)
    private data class ChunkAction(val mode: ChunkEnterMode, val effect: PotionEffectType?, val material: Material?)
    private data class Visual(val world: UUID, val x: Int, val z: Int, val mode: ChunkEnterMode, val color: Color?, val block: BlockData?)
    private data class MobLock(val mob: UUID, val world: UUID, val x: Int, val z: Int, val border: BorderState?)
    private data class BorderState(val size: Double, val x: Double, val z: Double)

    private companion object {
        val SINGLE_MODES = listOf(ChunkEnterMode.MOB, ChunkEnterMode.EFFECT, ChunkEnterMode.BLOCK)
        val BLOCK_BLACKLIST = setOf(Material.BEDROCK, Material.WATER, Material.LAVA, Material.END_PORTAL, Material.END_PORTAL_FRAME, Material.NETHER_PORTAL)
        const val DEFAULT_BORDER = 5.9999968E7
    }
}
