package de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity

import org.bukkit.block.BlockFace
import org.bukkit.entity.LivingEntity

/**
 * What a mob has committed to for the next beat. Decided one beat ahead so it can be
 * telegraphed, which is what makes the field readable.
 */
sealed interface RIntent {
    data object Idle : RIntent

    data class Step(val direction: BlockFace) : RIntent

    data class Attack(val target: LivingEntity) : RIntent

    data class Shoot(val direction: BlockFace) : RIntent
}
