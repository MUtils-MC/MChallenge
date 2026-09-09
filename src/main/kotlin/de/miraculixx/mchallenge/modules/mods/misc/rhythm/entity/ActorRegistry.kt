package de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity

import org.bukkit.entity.Animals
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import java.util.UUID

/**
 * All non-player actors currently loaded, keyed by UUID so an entity changing world keeps its wrapper
 */
class ActorRegistry {
    private val actors = mutableMapOf<UUID, RLivingEntity>()

    operator fun get(uuid: UUID) = actors[uuid]

    fun register(entity: LivingEntity) {
        if (entity is Player) return
        if (actors.containsKey(entity.uniqueId)) return
        actors[entity.uniqueId] = wrap(entity).apply { onSpawn() }
    }

    fun unregister(uuid: UUID) {
        actors.remove(uuid)?.stop()
    }

    /** Advance every actor by one beat. Worlds without players are skipped. */
    fun tickAll() {
        val dead = mutableSetOf<UUID>()
        actors.forEach { (id, actor) ->
            when {
                actor.checkDead() -> dead.add(id)
                actor.world.playerCount > 0 -> actor.tick()
            }
        }
        dead.forEach { actors.remove(it) }
    }

    fun clear() {
        actors.forEach { (_, actor) -> actor.stop() }
        actors.clear()
    }

    private fun wrap(entity: LivingEntity): RLivingEntity = when (entity) {
        is Animals -> RAnimal(entity)
        is Mob -> RMelee(entity)
        else -> RUnknown(entity)
    }
}
