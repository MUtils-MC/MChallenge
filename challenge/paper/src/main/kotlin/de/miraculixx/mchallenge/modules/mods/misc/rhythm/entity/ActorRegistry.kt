package de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity

import de.miraculixx.mchallenge.modules.mods.misc.rhythm.RhythmContext
import org.bukkit.entity.AbstractSkeleton
import org.bukkit.entity.Animals
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Mob
import org.bukkit.entity.Pillager
import org.bukkit.entity.Player
import java.util.UUID

/**
 * All non-player actors currently loaded, keyed by UUID so an entity changing world keeps its wrapper
 */
class ActorRegistry(private val context: RhythmContext) {
    private val actors = mutableMapOf<UUID, RActor>()

    operator fun get(uuid: UUID) = actors[uuid]

    fun register(entity: LivingEntity) {
        if (entity is Player) return
        if (actors.containsKey(entity.uniqueId)) return
        actors[entity.uniqueId] = wrap(entity).apply { onSpawn() }
    }

    fun unregister(uuid: UUID) {
        actors.remove(uuid)?.stop()
    }

    /**
     * Advance every actor by one beat. Worlds without players are skipped.
     *
     * Iterates a snapshot: a mob acting kills, spawns and removes entities, and every one of
     * those comes straight back here as a registration or an unregistration.
     */
    fun beatAll(beat: Long) {
        val dead = mutableSetOf<UUID>()
        actors.entries.toList().forEach { (id, actor) ->
            when {
                actor.checkDead() -> dead.add(id)
                actor.world.playerCount > 0 -> {
                    actor.normalizeIfNeeded()
                    actor.beat(beat)
                }
            }
        }
        dead.forEach { actors.remove(it) }
    }

    fun clear() {
        actors.values.toList().forEach { it.stop() }
        actors.clear()
    }

    private fun wrap(entity: LivingEntity): RActor = when {
        entity is AbstractSkeleton || entity is Pillager -> RRanged(entity, context)
        entity is Animals -> RAnimal(entity, context)
        entity is Mob -> RMelee(entity, context)
        else -> RUnknown(entity)
    }
}
