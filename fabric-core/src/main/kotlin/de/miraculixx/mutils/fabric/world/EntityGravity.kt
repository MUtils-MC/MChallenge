package de.miraculixx.mutils.fabric.world

import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player

/**
 * Gravity for entities without the gravity attribute (items, projectiles, vehicles, falling blocks), and a push per tick in water and lava
 * for players and what they ride, so swimming and boats do not escape a changed gravity. The attribute stays the way for players and mobs.
 * Server and client of the mod need the same values, the client moves its player, its vehicle and items itself
 */
object EntityGravity {
    /** @param factor of the normal gravity. @param fluidPush added to the vertical speed per tick, up is positive */
    data class Values(val factor: Double, val fluidPush: Double)

    private val NORMAL = Values(1.0, 0.0)
    private var server = NORMAL
    private var client = NORMAL

    /** Server side, on the server thread. Null resets */
    fun set(values: Values?) {
        server = values ?: NORMAL
    }

    /** Client side, on the client thread. Null resets */
    fun setClient(values: Values?) {
        client = values ?: NORMAL
    }

    private fun values(entity: Entity) = if (entity.level().isClientSide) client else server

    @JvmStatic
    fun gravity(entity: Entity, gravity: Double) = if (entity is LivingEntity) gravity else gravity * values(entity).factor

    @JvmStatic
    fun fluidPush(entity: Entity) {
        val push = values(entity).fluidPush
        if (push == 0.0 || (entity !is Player && entity.controllingPassenger !is Player)) return
        entity.deltaMovement = entity.deltaMovement.add(0.0, push, 0.0)
    }
}
