package de.miraculixx.mchallenge.modules.mods.worldChanging.blockWorld

import de.miraculixx.challenge.api.modules.challenges.Challenge
import de.miraculixx.kpaper.event.listen
import de.miraculixx.kpaper.event.register
import de.miraculixx.kpaper.event.unregister
import de.miraculixx.kpaper.extensions.onlinePlayers
import de.miraculixx.kpaper.extensions.worlds
import de.miraculixx.mchallenge.utils.fullBlocks
import net.kyori.adventure.util.TriState
import org.bukkit.*
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.generator.ChunkGenerator
import org.bukkit.generator.WorldInfo
import java.util.*


class BlockWorld : Challenge {
    private val worldName = UUID.randomUUID().toString()
    private val materials = fullBlocks

    private val overworld = WorldCreator.name(worldName).generator(ChunkProvider(materials)).environment(World.Environment.NORMAL).createWorld()
    private val nether = WorldCreator.name("${worldName}_nether").generator(ChunkProvider(materials)).environment(World.Environment.NETHER).createWorld()
    private val end = WorldCreator.name("${worldName}_the_end").generator(ChunkProvider(materials)).environment(World.Environment.THE_END).createWorld()

    init {
        println(materials)
    }

    override fun register() {
        onPortal.register()
    }

    override fun unregister() {
        onPortal.unregister()
    }

    override fun start(): Boolean {
        overworld?.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0)
        nether?.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0)
        end?.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0)
        val loc = overworld?.spawnLocation ?: throw IllegalArgumentException("World could not be loaded! Do you use an unsupported version?")
        onlinePlayers.forEach { p -> p.teleportAsync(loc) }
        return true
    }

    override fun stop() {
        val loc = worlds[0].spawnLocation
        onlinePlayers.forEach { p -> p.teleportAsync(loc) }

        overworld.removeWorld()
        nether.removeWorld()
        end.removeWorld()
    }

    private fun World?.removeWorld() {
        val folder = this?.worldFolder ?: return
        Bukkit.unloadWorld(this, false)
        folder.deleteRecursively()
    }

    private val onPortal = listen<PlayerTeleportEvent>(register = false) {
        val fromWorld = it.from.world
        val toWorld = it.to.world
        if (fromWorld == toWorld) return@listen
        when (toWorld.environment) {
            World.Environment.NETHER -> it.to.world = nether
            World.Environment.NORMAL -> it.to.world = overworld
            World.Environment.THE_END -> it.to.world = end
            else -> Unit
        }
    }

    private class ChunkProvider(private val materials: List<Material>) : ChunkGenerator() {
        private val chunkMaterial: MutableMap<String, Material> = mutableMapOf()

        override fun generateNoise(worldInfo: WorldInfo, random: Random, chunkX: Int, chunkZ: Int, chunkData: ChunkData) {
            val material = materials.random()
            chunkMaterial["${chunkX}_$chunkZ"] = material
            (0..15).forEach { x ->
                (0..15).forEach { z ->
                    (worldInfo.minHeight + 1 until worldInfo.maxHeight).forEach { y ->
                        val type = chunkData.getType(x, y, z)
                        if (!type.isAir && type != Material.BEDROCK && type != Material.WATER && type != Material.LAVA && type != Material.END_PORTAL_FRAME) chunkData.setBlock(x, y, z, material)
                    }
                }
            }
        }

        override fun shouldGenerateNoise(): Boolean {
            return true
        }

        override fun shouldGenerateSurface(): Boolean {
            return true
        }

        @Deprecated("Deprecated in Java", ReplaceWith("true"))
        override fun shouldGenerateBedrock(): Boolean {
            return true
        }

        override fun shouldGenerateCaves(): Boolean {
            return true
        }

        override fun shouldGenerateDecorations(): Boolean {
            return true
        }

        override fun shouldGenerateMobs(): Boolean {
            return true
        }

        override fun shouldGenerateStructures(): Boolean {
            return true
        }
    }
}