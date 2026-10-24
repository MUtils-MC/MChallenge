package de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity

import org.bukkit.entity.LivingEntity

/** A living entity with no brain of its own - frozen in place, but still on the grid. */
class RUnknown(entity: LivingEntity) : RActor(entity) {

    override fun onSpawn() {
        entity.setGravity(false)
    }

    override fun stop() {
        entity.setGravity(true)
    }
}
