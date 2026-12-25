package de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity

import de.miraculixx.mchallenge.modules.mods.misc.rhythm.grid.RhythmGrid
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.entity.LivingEntity
import org.joml.Vector2f

/** Anything the beat moves around the grid. */
abstract class RActor(protected val entity: LivingEntity) {
    val world: World get() = entity.world
    val block: Block get() = entity.location.block

    private var needsNormalize = true

    /** Advance by one beat. Players are driven by their input queue instead. */
    open fun beat(beat: Long) {}

    open fun onSpawn() {}

    open fun stop() {}

    fun checkDead() = entity.isDead || !entity.isValid

    /**
     * Snap onto the grid, once, on the actor's first beat. Deliberately not done while
     * registering: mobs are registered from `EntityAddToWorldEvent`, which fires while the
     * chunk section is still being updated, and the server refuses to move an entity there.
     */
    fun normalizeIfNeeded() {
        if (!needsNormalize) return
        needsNormalize = false
        normalize()
    }

    fun normalize() {
        entity.teleport(RhythmGrid.centerOf(block))
    }

    /**
     * Move one full block into [direction].
     *
     * @param view keep this facing instead of turning into the direction of travel
     * @param canDrop allow drops deeper than the grid normally permits
     * @return true if the actor actually changed block
     */
    fun step(direction: BlockFace, view: Vector2f? = null, canDrop: Boolean = false): Boolean {
        val current = block
        val result = RhythmGrid.resolveStep(current, direction, canDrop)
        val target = if (result.target != current && RhythmGrid.isOccupied(result.target)) current else result.target

        applyFallDamage(target, result.isFalling)
        entity.teleport(RhythmGrid.centerOf(target).apply {
            if (view != null) {
                yaw = view.x
                pitch = view.y
            } else {
                yaw = RhythmGrid.yawOf(direction)
            }
        })
        return target != current
    }

    protected fun face(direction: BlockFace) {
        entity.teleport(entity.location.apply { yaw = RhythmGrid.yawOf(direction) })
    }

    private fun applyFallDamage(destination: Block, isFalling: Boolean) {
        if (isFalling || destination.getRelative(BlockFace.DOWN).isPassable) {
            entity.fallDistance += 1f
        } else {
            if (entity.fallDistance > 2f) entity.damage(1.0)
            entity.fallDistance = 0f
        }
    }
}
