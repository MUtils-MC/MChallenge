package de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity

import de.miraculixx.mchallenge.modules.mods.misc.rhythm.RhythmContext
import de.miraculixx.mchallenge.modules.mods.misc.rhythm.grid.RhythmGrid
import org.bukkit.entity.Mob

/**
 * Closes on the nearest player and hits it once it is one cell aside. Attacking replaces the
 * step - a melee mob never moves and hits on the same beat - and it waits in place through
 * the recovery beat rather than backing off, so the wind-up stays readable.
 *
 * Routing is deliberately greedy (dominant axis, then the other one). Mobs bump into walls
 * and can be led around corners, which is the behaviour the genre expects; proper pathing is
 * deferred rather than run per mob per beat.
 */
class RMelee(mob: Mob, context: RhythmContext) : RMob(mob, context) {

    override fun decide(): RIntent {
        val target = nearestPlayer() ?: return wander()
        val targetBlock = target.location.block
        if (RhythmGrid.isAdjacent(block, targetBlock)) return if (canAttack) RIntent.Attack(target) else RIntent.Idle
        return stepTowards(targetBlock)
    }
}
