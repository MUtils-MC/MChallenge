package de.miraculixx.mchallenge.modules.mods.misc.rhythm.input

import org.bukkit.block.BlockFace

/** One thing an actor does on one beat. */
sealed interface RAction {
    /**
     * True when the action has already taken effect by the time it is queued. Vanilla resolves
     * world interactions on the tick their event fires, so a queued one cannot be swapped for
     * another - a step still can, because it does not happen until the beat.
     */
    val immediate: Boolean

    /** Step a full block into [direction]. */
    data class Move(val direction: BlockFace) : RAction {
        override val immediate = false
    }

    /** A world interaction that is still resolved by vanilla */
    data object Interact : RAction {
        override val immediate = true
    }
}
