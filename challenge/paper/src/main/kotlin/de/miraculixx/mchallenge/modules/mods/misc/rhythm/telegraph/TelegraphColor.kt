package de.miraculixx.mchallenge.modules.mods.misc.rhythm.telegraph

import org.bukkit.Material

/**
 * What a telegraphed cell means. Kept to a small set so the field stays readable, and to
 * opaque blocks because the tile does not glow - stained glass at tile thickness is close
 * to invisible.
 */
enum class TelegraphColor(val material: Material) {
    MOVE(Material.YELLOW_CONCRETE),
    ATTACK(Material.RED_CONCRETE),
    SHOOT(Material.ORANGE_CONCRETE)
}
