package de.miraculixx.mchallenge.modules.mods.misc.rhythm.input

import org.bukkit.block.BlockFace

/** One thing an actor does on one beat. */
sealed interface RAction {
    /** Step a full block into [direction]. */
    data class Move(val direction: BlockFace) : RAction

    /** A world interaction that is still resolved by vanilla */
    data object Interact : RAction
}
