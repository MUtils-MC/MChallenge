package de.miraculixx.mchallenge.fabric.utils

import net.minecraft.core.Holder
import net.minecraft.tags.BiomeTags
import net.minecraft.world.level.Level
import net.minecraft.world.level.biome.Biome
import net.minecraft.world.level.dimension.BuiltinDimensionTypes

/** Item icons for places, similar biomes share one */
object AreaIcons {
    private val biomes = buildMap {
        fun group(icon: String, vararg names: String) = names.forEach { put(it, icon) }
        group("grass_block", "plains", "sunflower_plains", "meadow")
        group("oak_sapling", "forest", "flower_forest", "windswept_forest")
        group("birch_sapling", "birch_forest", "old_growth_birch_forest")
        group("dark_oak_sapling", "dark_forest")
        group("pale_oak_sapling", "pale_garden")
        group("poplar_sapling", "dappled_forest")
        group("spruce_sapling", "taiga", "old_growth_pine_taiga", "old_growth_spruce_taiga", "grove")
        group("jungle_sapling", "jungle", "sparse_jungle")
        group("bamboo", "bamboo_jungle")
        group("acacia_sapling", "savanna", "savanna_plateau", "windswept_savanna")
        group("mangrove_propagule", "mangrove_swamp")
        group("cherry_planks", "cherry_grove")
        group("lily_pad", "swamp")
        group("snow_block", "snowy_plains", "snowy_taiga", "snowy_slopes", "snowy_beach")
        group("packed_ice", "ice_spikes", "frozen_peaks")
        group("ice", "frozen_river", "frozen_ocean", "deep_frozen_ocean")
        group("stone", "jagged_peaks", "stony_peaks", "stony_shore", "windswept_hills")
        group("gravel", "windswept_gravelly_hills")
        group("sand", "desert", "beach")
        group("terracotta", "badlands", "eroded_badlands", "wooded_badlands")
        group("water_bucket", "river")
        group("kelp", "ocean", "deep_ocean", "cold_ocean", "deep_cold_ocean", "lukewarm_ocean", "deep_lukewarm_ocean")
        group("brain_coral_block", "warm_ocean")
        group("red_mushroom", "mushroom_fields")
        group("pointed_dripstone", "dripstone_caves")
        group("moss_block", "lush_caves")
        group("sculk", "deep_dark")
        group("sulfur", "sulfur_caves")
        group("netherrack", "nether_wastes")
        group("crimson_fungus", "crimson_forest")
        group("warped_fungus", "warped_forest")
        group("soul_sand", "soul_sand_valley")
        group("basalt", "basalt_deltas")
        group("end_stone", "the_end", "small_end_islands", "end_barrens")
        group("chorus_flower", "end_highlands", "end_midlands")
        group("structure_void", "the_void")
    }

    /** Biomes of other mods get the icon of their kind */
    fun biome(biome: Holder<Biome>): String {
        val key = biome.unwrapKey().orElse(null)
        if (key != null && key.identifier().namespace == "minecraft") biomes[key.identifier().path]?.let { return it }
        return when {
            biome.`is`(BiomeTags.IS_NETHER) -> "netherrack"
            biome.`is`(BiomeTags.IS_END) -> "end_stone"
            biome.`is`(BiomeTags.IS_OCEAN) -> "kelp"
            biome.`is`(BiomeTags.IS_RIVER) -> "water_bucket"
            biome.`is`(BiomeTags.IS_FOREST) -> "oak_sapling"
            biome.`is`(BiomeTags.IS_TAIGA) -> "spruce_sapling"
            biome.`is`(BiomeTags.IS_JUNGLE) -> "jungle_sapling"
            biome.`is`(BiomeTags.IS_SAVANNA) -> "acacia_sapling"
            biome.`is`(BiomeTags.IS_BADLANDS) -> "terracotta"
            biome.`is`(BiomeTags.IS_MOUNTAIN) -> "stone"
            biome.`is`(BiomeTags.IS_BEACH) -> "sand"
            else -> "grass_block"
        }
    }

    /** By the kind of world */
    fun world(level: Level): String {
        val type = level.dimensionTypeRegistration()
        return when {
            type.`is`(BuiltinDimensionTypes.NETHER) -> "netherrack"
            type.`is`(BuiltinDimensionTypes.END) -> "end_stone"
            type.`is`(BuiltinDimensionTypes.OVERWORLD) || type.`is`(BuiltinDimensionTypes.OVERWORLD_CAVES) -> "grass_block"
            level.dimensionType().hasCeiling() -> "netherrack"
            !level.dimensionType().hasSkyLight() -> "end_stone"
            else -> "grass_block"
        }
    }

    /** Sky, surface, stone and deepslate. Worlds without sky only get their world icon */
    fun height(level: Level, y: Int): String = when {
        !level.dimensionType().hasSkyLight() || level.dimensionType().hasCeiling() -> world(level)
        y >= SKY -> "feather"
        y >= SURFACE -> "grass_block"
        y >= 0 -> "stone"
        else -> "deepslate"
    }

    private const val SKY = 100
    private const val SURFACE = 50
}
