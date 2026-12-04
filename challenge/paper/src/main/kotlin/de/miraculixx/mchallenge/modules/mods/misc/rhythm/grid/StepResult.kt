package de.miraculixx.mchallenge.modules.mods.misc.rhythm.grid

import org.bukkit.block.Block

/**
 * Where one grid step lands.
 *
 * @param target block the actor ends up in - equal to the origin when [blocked]
 * @param isFalling the actor had no ground under it and is dropping instead of walking
 * @param blocked the step could not be taken at all
 */
data class StepResult(val target: Block, val isFalling: Boolean, val blocked: Boolean)
