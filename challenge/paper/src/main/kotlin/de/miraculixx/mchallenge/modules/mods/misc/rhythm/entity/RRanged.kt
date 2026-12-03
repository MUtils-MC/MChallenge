package de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity

import de.miraculixx.mchallenge.modules.mods.misc.rhythm.RhythmContext
import de.miraculixx.mchallenge.modules.mods.misc.rhythm.grid.RhythmGrid
import org.bukkit.entity.Mob

/**
 * Keeps its distance and shoots down a cardinal line. Too close and it backs off, too far
 * and it closes in; in between it lines itself up and fires. Only aligned shots are taken,
 * because the arrow travels the grid rather than a free trajectory.
 *
 * Inside the band it lines up with [stepAligning], never [stepTowards]: closing in shortens
 * the distance until the mob drops under the minimum and backs off again, which reads as a
 * mob pacing back and forth and never firing.
 */
class RRanged(mob: Mob, context: RhythmContext) : RMob(mob, context) {

    override fun decide(): RIntent {
        val target = nearestPlayer() ?: return wander()
        val targetBlock = target.location.block
        val settings = context.settings
        val distance = RhythmGrid.distance(block, targetBlock)

        return when {
            distance < settings.rangedMinDistance -> stepAwayFrom(targetBlock)
            distance > settings.rangedMaxDistance -> stepTowards(targetBlock)
            !RhythmGrid.isAligned(block, targetBlock) -> stepAligning(targetBlock)
            !canAttack -> RIntent.Idle
            else -> RhythmGrid.towards(block, targetBlock)?.let { RIntent.Shoot(it) } ?: RIntent.Idle
        }
    }
}
