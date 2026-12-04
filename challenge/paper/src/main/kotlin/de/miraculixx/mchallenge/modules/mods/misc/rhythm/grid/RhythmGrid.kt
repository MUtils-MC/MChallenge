package de.miraculixx.mchallenge.modules.mods.misc.rhythm.grid

import org.bukkit.Location
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import kotlin.math.abs
import kotlin.math.max

/**
 * The playing field. Pure block maths - nothing here touches an entity, so the movement
 * rules can be reasoned about (and later tested) on their own.
 */
object RhythmGrid {
    val CARDINALS = listOf(BlockFace.SOUTH, BlockFace.WEST, BlockFace.NORTH, BlockFace.EAST)

    /** How far an actor may drop in one step before the step counts as blocked. */
    private const val MAX_DROP = 2

    /** Standing position inside [block] - centred horizontally, on the floor. */
    fun centerOf(block: Block): Location = block.location.add(0.5, 0.0, 0.5)

    /** Middle of the cell, for overlap tests rather than for placing an actor. */
    fun cellCenterOf(block: Block): Location = block.location.add(0.5, 0.5, 0.5)

    /**
     * Resolve one step, in the order the rules apply: falling beats walking, a step up of one
     * block is free, and a drop deeper than [MAX_DROP] is refused unless [canDrop].
     */
    fun resolveStep(from: Block, direction: BlockFace, canDrop: Boolean): StepResult {
        val below = from.getRelative(BlockFace.DOWN)
        if (below.isPassable) return StepResult(below, isFalling = true, blocked = false)

        val ahead = from.getRelative(direction)
        if (ahead.isPassable) {
            val drop = dropHeight(ahead)
            return when {
                drop == 0 -> StepResult(ahead, isFalling = false, blocked = false)
                drop <= MAX_DROP || canDrop -> StepResult(ahead.getRelative(BlockFace.DOWN), isFalling = false, blocked = false)
                else -> StepResult(from, isFalling = false, blocked = true)
            }
        }

        val above = ahead.getRelative(BlockFace.UP)
        return if (above.isPassable) StepResult(above, isFalling = false, blocked = false)
        else StepResult(from, isFalling = false, blocked = true)
    }

    fun isOccupied(block: Block) = cellCenterOf(block).getNearbyLivingEntities(0.4).isNotEmpty()

    /** Four-neighbour adjacency on one layer - the grid's notion of "one block aside". */
    fun isAdjacent(a: Block, b: Block): Boolean {
        if (a.world != b.world || a.y != b.y) return false
        return abs(a.x - b.x) + abs(a.z - b.z) == 1
    }

    /** Chebyshev distance ignoring height - the grid's notion of range. */
    fun distance(a: Block, b: Block) = max(abs(a.x - b.x), abs(a.z - b.z))

    /** True when a cardinal line connects the two cells, so a projectile can travel it. */
    fun isAligned(a: Block, b: Block) = a.world == b.world && (a.x == b.x || a.z == b.z)

    /** Cardinal from [from] to [to] along the axis they differ on most. */
    fun towards(from: Block, to: Block): BlockFace? {
        val dx = to.x - from.x
        val dz = to.z - from.z
        if (dx == 0 && dz == 0) return null
        return if (abs(dx) >= abs(dz)) horizontal(dx) else vertical(dz)
    }

    /** The other axis of [towards], for when the dominant step runs into a wall. */
    fun secondary(from: Block, to: Block): BlockFace? {
        val dx = to.x - from.x
        val dz = to.z - from.z
        if (dx == 0 && dz == 0) return null
        return if (abs(dx) >= abs(dz)) vertical(dz) else horizontal(dx)
    }

    fun away(from: Block, to: Block): BlockFace? = towards(from, to)?.oppositeFace

    fun yawOf(direction: BlockFace): Float = when (direction) {
        BlockFace.SOUTH -> 0f
        BlockFace.WEST -> 90f
        BlockFace.NORTH -> 180f
        BlockFace.EAST -> 270f
        else -> 0f
    }

    private fun horizontal(dx: Int) = if (dx > 0) BlockFace.EAST else BlockFace.WEST

    private fun vertical(dz: Int) = if (dz > 0) BlockFace.SOUTH else if (dz < 0) BlockFace.NORTH else null

    private fun dropHeight(block: Block): Int {
        var height = 0
        var current = block.getRelative(BlockFace.DOWN)
        while (current.isPassable && height <= 3) {
            height++
            current = current.getRelative(BlockFace.DOWN)
        }
        return height
    }
}
