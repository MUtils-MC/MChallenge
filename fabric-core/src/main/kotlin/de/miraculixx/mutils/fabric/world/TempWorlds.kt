package de.miraculixx.mutils.fabric.world

import com.google.common.collect.ImmutableList
import de.miraculixx.mutils.fabric.ServerScope
import de.miraculixx.mutils.fabric.logger
import de.miraculixx.mutils.fabric.mixin.MinecraftServerAccessor
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents
import net.minecraft.core.BlockPos
import net.minecraft.core.Holder
import net.minecraft.core.HolderSet
import net.minecraft.core.registries.Registries
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.PlayerSpawnFinder
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.Level
import net.minecraft.world.level.WorldGenLevel
import net.minecraft.world.level.biome.BiomeManager
import net.minecraft.world.level.biome.BiomeSource
import net.minecraft.world.level.chunk.ChunkAccess
import net.minecraft.world.level.chunk.ChunkGenerator
import net.minecraft.world.level.chunk.status.ChunkStatus
import net.minecraft.world.level.levelgen.Heightmap
import net.minecraft.world.level.dimension.BuiltinDimensionTypes
import net.minecraft.world.level.dimension.DimensionType
import net.minecraft.world.level.dimension.LevelStem
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings
import net.minecraft.world.level.levelgen.material.condition.BiomeCondition
import net.minecraft.world.level.levelgen.material.rule.BlockRule
import net.minecraft.world.level.levelgen.material.rule.ConditionRule
import net.minecraft.world.level.levelgen.material.rule.SequenceRule
import net.minecraft.world.level.levelgen.presets.WorldPresets
import net.minecraft.world.level.storage.DerivedLevelData
import net.minecraft.world.level.storage.LevelData
import net.minecraft.world.level.portal.TeleportTransition
import net.minecraft.world.phys.Vec3
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

/** Changes what a temporary world generates. Runs on worldgen threads */
interface WorldShaper {
    /** After noise, surface and caves */
    fun terrain(chunk: ChunkAccess) = Unit

    /** After trees, ores and structures */
    fun decorate(level: WorldGenLevel, chunk: ChunkAccess) = Unit

    /** After the features of all neighbors too, nothing else changes the blocks later. Before light, heightmaps are built again after */
    fun finish(chunk: ChunkAccess) = Unit
}

/**
 * Worlds that only exist while something needs them. Deleted when removed and at every server start.
 * Linked worlds lead into each other by portals, a [replace] set also takes the place of the normal worlds for portals and respawns.
 */
class TempWorlds internal constructor(private val scope: ServerScope) {
    enum class Kind(val stem: ResourceKey<LevelStem>, val vanilla: ResourceKey<Level>) {
        OVERWORLD(LevelStem.OVERWORLD, Level.OVERWORLD), NETHER(LevelStem.NETHER, Level.NETHER), END(LevelStem.END, Level.END)
    }

    /** Worlds that lead into each other by portals, by kind */
    class Group(val levels: Map<Kind, ServerLevel>, val replace: Boolean)

    private class Info(val kind: Kind, val group: Group?)

    private val server get() = scope.server
    private val levels = HashMap<ServerLevel, Info>()
    private var replacing: Group? = null

    val all: Set<ServerLevel> get() = levels.keys

    fun isTemp(level: Level) = level in levels

    /**
     * A new generator like in a normal world, never the one of a running world, so it can get its own biomes and [WorldShaper].
     * With [biomes], biomes of other dimensions keep their blocks, ores and features
     */
    fun generator(kind: Kind, biomes: ((BiomeSource) -> BiomeSource)? = null): ChunkGenerator {
        val vanilla = stem(kind).generator()
        if (vanilla !is NoiseBasedChunkGenerator) return vanilla
        if (biomes == null) return NoiseBasedChunkGenerator(vanilla.biomeSource, vanilla.generatorSettings())
        return NoiseBasedChunkGenerator(biomes(vanilla.biomeSource), Holder.direct(allMaterials(kind, vanilla.generatorSettings().value())))
    }

    /**
     * Biomes of the other dimensions get their material rule and their stone in the whole column, so ores and features find their blocks.
     * Conditions of biomes the world can not have cost nothing
     */
    private fun allMaterials(kind: Kind, own: NoiseGeneratorSettings): NoiseGeneratorSettings {
        val foreign = Kind.entries.filter { it != kind }.mapNotNull { other ->
            val generator = stem(other).generator() as? NoiseBasedChunkGenerator ?: return@mapNotNull null
            val settings = generator.generatorSettings().value()
            val biomes = HolderSet.direct(generator.biomeSource.possibleBiomes().toList())
            ConditionRule(BiomeCondition(biomes), SequenceRule(listOf(settings.materialRule().value(), BlockRule(settings.defaultBlock()))))
        }
        val rule = SequenceRule(foreign + own.materialRule().value())
        return NoiseGeneratorSettings(
            own.noiseSettings(), own.defaultBlock(), own.defaultFluid(), own.noiseRouter(), Holder.direct(rule), own.spawnTarget(), own.seaLevel(),
            @Suppress("DEPRECATION") own.disableMobGeneration(), own.aquifers(), own.useLegacyRandomSource(), own.debugFunctions()
        )
    }

    /** From the normal world type, also when the server runs a flat or custom one */
    private fun stem(kind: Kind): LevelStem = server.registryAccess().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL).value()
        .createWorldDimensions().get(kind.stem).orElseThrow()

    /** @param name lowercase letters, digits and `_`, unique while it exists */
    fun create(name: String, kind: Kind, seed: Long, generator: ChunkGenerator = generator(kind), shaper: WorldShaper? = null): ServerLevel {
        val key = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(NAMESPACE, "$FOLDER/$name"))
        check(server.getLevel(key) == null) { "World $key exists already" }
        val access = server as MinecraftServerAccessor
        val type = stem(kind).type()
        seeds[key] = seed
        if (shaper != null) {
            check(server.allLevels.none { it.chunkSource.generator === generator }) { "The generator of another world can not get a shaper" }
            shapers[generator] = shaper
        }
        val data = TempLevelData(server, key)
        val level = ServerLevel(
            server, access.`mutils$executor`(), access.`mutils$storage`(), data, key, LevelStem(type, generator),
            false, BiomeManager.obfuscateSeed(seed), ImmutableList.of(), false
        )
        level.worldBorder.absoluteMaxSize = server.absoluteMaxWorldSize
        server.playerList.addWorldborderListener(level)
        // Copy on write, the server may be looping over its worlds right now
        access.`mutils$setLevels`(LinkedHashMap(access.`mutils$levels`()).apply { put(key, level) })
        levels[level] = Info(kind, null)
        ServerLevelEvents.LOAD.invoker().onLevelLoad(server, level)
        return level
    }

    fun link(levels: Map<Kind, ServerLevel>, replace: Boolean = false): Group {
        val group = Group(levels, replace)
        levels.forEach { (kind, level) -> this.levels[level] = Info(kind, group) }
        if (replace) replacing = group
        return group
    }

    /** Players still inside go to the spawn of the overworld. Saves nothing */
    fun remove(level: ServerLevel) {
        val info = levels.remove(level) ?: return
        if (replacing == info.group) replacing = null
        val spawn = Vec3.atBottomCenterOf(server.overworld().respawnData.pos())
        level.players().toList().forEach { it.teleport(TeleportTransition(server.overworld(), spawn, Vec3.ZERO, 0f, 0f, TeleportTransition.DO_NOTHING)) }
        ServerLevelEvents.UNLOAD.invoker().onLevelUnload(server, level)
        val access = server as MinecraftServerAccessor
        access.`mutils$setLevels`(LinkedHashMap(access.`mutils$levels`()).apply { remove(level.dimension()) })
        closing.add(level.dimension())
        try {
            level.close()
        } catch (e: Exception) {
            logger.error("Could not close ${level.dimension().identifier()}", e)
        }
        closing.remove(level.dimension())
        shapers.remove(level.chunkSource.generator)
        seeds.remove(level.dimension())
        access.`mutils$storage`().getDimensionPath(level.dimension()).toFile().deleteRecursively()
    }

    fun removeAll() = levels.keys.toList().forEach { remove(it) }

    fun setSpawn(level: ServerLevel, pos: BlockPos) = level.levelData.let { (it as? TempLevelData)?.setSpawn(LevelData.RespawnData.of(level.dimension(), pos, 0f, 0f)) }

    /** A safe spot near [near], generates the chunks without blocking the server */
    fun findSpawn(level: ServerLevel, near: BlockPos = level.respawnData.pos()): CompletableFuture<Vec3> = PlayerSpawnFinder.findSpawn(level, near)

    /** @param end an end portal, otherwise a nether portal */
    internal fun portal(from: ServerLevel, target: ServerLevel?, end: Boolean): ServerLevel? {
        val kind = when {
            end -> if (isEnd(from)) Kind.OVERWORLD else Kind.END
            else -> if (isNether(from)) Kind.OVERWORLD else Kind.NETHER
        }
        val group = levels[from]?.group ?: replacing ?: return target
        return group.levels[kind] ?: target
    }

    /** Where respawns without a bed go */
    internal fun respawn(level: ServerLevel) = replacing?.levels?.get(Kind.OVERWORLD)?.takeIf { level.dimension() == Level.OVERWORLD } ?: level

    /** A respawn point in a normal world does not count while a set replaces it */
    internal fun isReplaced(level: ServerLevel?) = level != null && replacing?.levels?.keys?.any { it.vanilla == level.dimension() } == true

    private class TempLevelData(private val server: MinecraftServer, private val key: ResourceKey<Level>) :
        DerivedLevelData(server.worldData, server.worldData.overworldData()) {
        private var spawn: LevelData.RespawnData? = null

        override fun getRespawnData(): LevelData.RespawnData = spawn ?: LevelData.RespawnData.of(key, defaultSpawn(), 0f, 0f).also { spawn = it }
        override fun setSpawn(respawnData: LevelData.RespawnData) {
            spawn = respawnData
        }

        private fun defaultSpawn() = if (server.getLevel(key)?.isType(BuiltinDimensionTypes.END) == true) ServerLevel.END_SPAWN_POINT else BlockPos(0, 64, 0)
    }

    companion object {
        const val NAMESPACE = "mutils"
        const val FOLDER = "temp"
        private val seeds = ConcurrentHashMap<ResourceKey<Level>, Long>()
        private val shapers = ConcurrentHashMap<ChunkGenerator, WorldShaper>()
        private val closing = ConcurrentHashMap.newKeySet<ResourceKey<Level>>()

        private fun ServerLevel.isType(type: ResourceKey<DimensionType>) = dimensionTypeRegistration().`is`(type)

        @JvmStatic
        fun seed(dimension: ResourceKey<Level>, seed: Long) = seeds[dimension] ?: seed

        @JvmStatic
        fun shaper(generator: ChunkGenerator): WorldShaper? = shapers[generator]

        @JvmStatic
        fun finish(generator: ChunkGenerator, chunk: ChunkAccess) {
            val shaper = shapers[generator] ?: return
            shaper.finish(chunk)
            Heightmap.primeHeightmaps(chunk, ChunkStatus.FINAL_HEIGHTMAPS)
            chunk.initializeLightSources()
        }

        /** Saving a world that is deleted right after only costs time */
        @JvmStatic
        fun isClosing(dimension: ResourceKey<Level>) = dimension in closing

        @JvmStatic
        fun isNether(level: ServerLevel) = level.isType(BuiltinDimensionTypes.NETHER)

        @JvmStatic
        fun isEnd(level: ServerLevel) = level.isType(BuiltinDimensionTypes.END)

        /** Leftovers of a crash */
        internal fun cleanup(server: MinecraftServer) {
            val folder = (server as MinecraftServerAccessor).`mutils$storage`().getDimensionPath(
                ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(NAMESPACE, FOLDER))
            ).toFile()
            if (folder.exists() && !folder.deleteRecursively()) logger.warn("Could not delete old temporary worlds in $folder")
        }

        /** Players that left inside a temporary world come back at the spawn */
        @JvmStatic
        fun isGone(server: MinecraftServer, dimension: ResourceKey<Level>) =
            dimension.identifier().namespace == NAMESPACE && dimension.identifier().path.startsWith("$FOLDER/") && server.getLevel(dimension) == null
    }
}
