package de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity

import de.miraculixx.mchallenge.modules.mods.misc.rhythm.grid.RhythmGrid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Projectile

/**
 * An arrow that travels the grid instead of an arc: [blocksPerBeat] cells down one cardinal
 * per beat, checking every cell it passes through. Vanilla physics is off, so hits are
 * resolved here rather than by the projectile itself.
 *
 * The cell is tracked here rather than read back off the entity. Reading it back is
 * self-reinforcing: anything that keeps the entity from moving once - vanilla parking an
 * arrow in the ground, a failed teleport - also freezes the next target cell, and the arrow
 * hangs in the air for good.
 */
class RProjectile(
    private val projectile: Projectile,
    private val direction: BlockFace,
    private val blocksPerBeat: Int,
    private val damage: Double,
    private var beatsLeft: Int
) {
    private val shooter = projectile.shooter as? Entity
    private var cell: Block = projectile.location.block

    /** @return false once the projectile is spent and should leave the registry. */
    fun beat(): Boolean {
        if (!projectile.isValid) return false
        if (beatsLeft-- <= 0) {
            remove()
            return false
        }

        repeat(blocksPerBeat) {
            val next = cell.getRelative(direction)
            if (!next.isPassable) {
                remove()
                return false
            }
            val victim = RhythmGrid.cellCenterOf(next)
                .getNearbyLivingEntities(0.5)
                .firstOrNull { it != shooter }
            if (victim != null) {
                cell = next
                hit(victim)
                return false
            }
            cell = next
        }

        projectile.teleport(RhythmGrid.cellCenterOf(cell))
        return true
    }

    fun remove() = projectile.remove()

    private fun hit(victim: LivingEntity) {
        projectile.teleport(RhythmGrid.cellCenterOf(cell))
        victim.damage(damage, shooter)
        remove()
    }
}
