package de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity

import de.miraculixx.mchallenge.modules.mods.misc.rhythm.RhythmSettings
import de.miraculixx.mchallenge.modules.mods.misc.rhythm.grid.RhythmGrid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Arrow
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Projectile
import org.bukkit.util.Vector

/** Every arrow currently travelling the grid. */
class ProjectileRegistry(private val settings: RhythmSettings) {
    private val projectiles = mutableListOf<RProjectile>()

    /** Fire a fresh arrow from [from] - used by ranged mobs, which have no vanilla AI left. */
    fun launch(shooter: LivingEntity, from: Block, direction: BlockFace) {
        val spawn = RhythmGrid.cellCenterOf(from).add(0.0, 1.0, 0.0)
        val arrow = from.world.spawn(spawn, Arrow::class.java) { a ->
            a.shooter = shooter
            a.isPersistent = false
        }
        adopt(arrow, direction)
    }

    /**
     * Take a vanilla-spawned projectile (a player's bow shot) onto the grid. `noPhysics` is
     * what keeps it there: without it `AbstractArrow` marks itself in-ground the moment it
     * stops moving and returns out of its own tick, and it would still run vanilla block and
     * entity collisions alongside the grid ones.
     *
     * The shot covers its first span straight away, on the beat it was fired - it does not
     * sit in the shooter's cell waiting for the next one.
     */
    fun adopt(projectile: Projectile, direction: BlockFace) {
        projectile.setGravity(false)
        projectile.setNoPhysics(true)
        projectile.velocity = Vector()
        if (projectile is AbstractArrow) projectile.pickupStatus = AbstractArrow.PickupStatus.DISALLOWED
        val tracked = RProjectile(projectile, direction, settings.arrowBlocksPerBeat, settings.arrowDamage, settings.arrowLifetimeBeats)
        if (tracked.beat()) projectiles.add(tracked)
    }

    fun beatAll() {
        val iterator = projectiles.iterator()
        while (iterator.hasNext()) {
            if (!iterator.next().beat()) iterator.remove()
        }
    }

    fun clear() {
        projectiles.forEach { it.remove() }
        projectiles.clear()
    }
}
