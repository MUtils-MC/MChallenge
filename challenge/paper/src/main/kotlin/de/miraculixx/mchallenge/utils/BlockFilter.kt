package de.miraculixx.mchallenge.utils

import org.bukkit.Material
import org.bukkit.Tag

/**
 * All full, solid and decoration free blocks
 */
val fullBlocks: List<Material> by lazy {
    Material.entries.filter { it.isBlock && !it.isLegacy && isFullBlock(it) }
}

fun isFullBlock(m: Material): Boolean {
    if (!m.isSolid) return false
    val name = m.name
    if (
        Tag.ALL_SIGNS.isTagged(m) || Tag.BANNERS.isTagged(m) || Tag.BANNERS.isTagged(m) ||
        Tag.BEDS.isTagged(m) || Tag.WOOL_CARPETS.isTagged(m) || Tag.SHULKER_BOXES.isTagged(m) ||
        Tag.STAIRS.isTagged(m) || Tag.SLABS.isTagged(m) || Tag.DOORS.isTagged(m) ||
        Tag.FLOWER_POTS.isTagged(m) || Tag.FLOWERS.isTagged(m) || Tag.LEAVES.isTagged(m) ||
        Tag.SAPLINGS.isTagged(m) || Tag.CORALS.isTagged(m) || Tag.WALLS.isTagged(m) ||
        Tag.FENCES.isTagged(m) || Tag.FENCE_GATES.isTagged(m) || Tag.WALLS.isTagged(m) ||
        Tag.FENCES.isTagged(m) || Tag.FENCE_GATES.isTagged(m) || Tag.BUTTONS.isTagged(m) ||
        Tag.TRAPDOORS.isTagged(m) || Tag.PRESSURE_PLATES.isTagged(m) || Tag.RAILS.isTagged(m) ||
        Tag.CLIMBABLE.isTagged(m) || Tag.CANDLES.isTagged(m) || Tag.CANDLE_CAKES.isTagged(m) ||
        Tag.ANVIL.isTagged(m)
    ) return false

    if (
        name.endsWith("GLASS") || name.endsWith("GLASS_PANE") || name.endsWith("HANGING_SIGN") ||
        name.endsWith("HEAD") || name.contains("CORAL") || name.endsWith("_GRATE") ||
        name.contains("CHERRY") || name.contains("BAMBOO") || name.startsWith("SUSPICIOUS") ||
        name.endsWith("_HANGING_SIGN") || name.contains("CAULDRON")
    ) return false

    return when (m) {
        Material.KELP, Material.DRAGON_EGG, Material.SOUL_LANTERN,
        Material.LANTERN, Material.TORCH, Material.SOUL_TORCH,
        Material.TURTLE_EGG, Material.AMETHYST_CLUSTER, Material.SMALL_AMETHYST_BUD,
        Material.MEDIUM_AMETHYST_BUD, Material.LARGE_AMETHYST_BUD, Material.IRON_CHAIN, Material.COPPER_CHAIN,
        Material.BAMBOO, Material.END_ROD, Material.SEAGRASS,
        Material.TALL_SEAGRASS, Material.SHORT_GRASS, Material.TALL_GRASS,
        Material.BEEHIVE, Material.LAVA, Material.WATER,
        Material.SNOW, Material.GRINDSTONE, Material.POINTED_DRIPSTONE,
        Material.BEE_NEST, Material.CHEST, Material.TRAPPED_CHEST,
        Material.DISPENSER, Material.FURNACE, Material.BREWING_STAND,
        Material.HOPPER, Material.DROPPER, Material.SHULKER_BOX,
        Material.BARREL, Material.SMOKER, Material.BLAST_FURNACE,
        Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.LECTERN,
        Material.BEACON, Material.SPAWNER, Material.JUKEBOX,
        Material.ENCHANTING_TABLE, Material.END_PORTAL, Material.ENDER_CHEST,
        Material.PLAYER_HEAD, Material.ZOMBIE_HEAD, Material.SKELETON_SKULL,
        Material.SKELETON_WALL_SKULL, Material.WITHER_SKELETON_SKULL, Material.WITHER_SKELETON_WALL_SKULL,
        Material.CREEPER_HEAD, Material.DRAGON_HEAD, Material.COMMAND_BLOCK,
        Material.CHAIN_COMMAND_BLOCK, Material.REPEATING_COMMAND_BLOCK, Material.STRUCTURE_BLOCK,
        Material.JIGSAW, Material.DAYLIGHT_DETECTOR, Material.COMPARATOR,
        Material.CONDUIT, Material.BELL, Material.END_GATEWAY,
        Material.SCULK_CATALYST, Material.SCULK_SENSOR, Material.SCULK_SHRIEKER,
        Material.LIGHTNING_ROD, Material.IRON_BARS, Material.DIRT_PATH, Material.VAULT,
        Material.MANGROVE_ROOTS, Material.SNIFFER_EGG, Material.CACTUS,
        Material.TORCHFLOWER, Material.PINK_PETALS, Material.CHISELED_BOOKSHELF,
        Material.DECORATED_POT, Material.TORCHFLOWER_SEEDS, Material.TRIAL_SPAWNER,
        Material.CALIBRATED_SCULK_SENSOR, Material.CRAFTER, Material.END_PORTAL_FRAME,
        Material.COMPOSTER, Material.STONECUTTER, Material.SLIME_BLOCK,
        Material.CAKE, Material.HONEY_BLOCK, Material.COPPER_LANTERN
            -> false

        else -> true
    }
}
