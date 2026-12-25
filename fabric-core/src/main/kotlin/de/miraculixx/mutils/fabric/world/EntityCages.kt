package de.miraculixx.mutils.fabric.world

import net.minecraft.world.entity.Entity
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.shapes.BooleanOp
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape
import java.util.UUID

/**
 * Invisible walls of infinite height that keep one entity inside an area, like a world border only for it. They stop walking, knockback
 * and pushing, not teleports. Server side, call on the server thread. Players move on their client, they need a world border instead
 */
object EntityCages {
    private val cages = HashMap<UUID, VoxelShape>()

    /** Only x and z of [area] count */
    fun set(entity: Entity, area: AABB) {
        cages[entity.uuid] = Shapes.join(
            Shapes.INFINITY, Shapes.box(area.minX, Double.NEGATIVE_INFINITY, area.minZ, area.maxX, Double.POSITIVE_INFINITY, area.maxZ), BooleanOp.ONLY_FIRST
        )
    }

    /** Also for entities that are gone */
    fun remove(entity: UUID) = cages.remove(entity)

    fun clear() = cages.clear()

    @JvmStatic
    fun shape(entity: Entity?): VoxelShape? {
        if (entity == null || cages.isEmpty() || entity.level().isClientSide) return null
        return cages[entity.uuid]
    }
}
