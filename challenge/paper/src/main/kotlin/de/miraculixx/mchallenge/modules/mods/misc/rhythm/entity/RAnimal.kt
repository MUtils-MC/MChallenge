package de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity

import de.miraculixx.mchallenge.modules.mods.misc.rhythm.RhythmContext
import org.bukkit.entity.Mob

/** Wanders. Acts every other beat so passive mobs do not clutter the field. */
class RAnimal(mob: Mob, context: RhythmContext) : RMob(mob, context) {
    override val beatInterval = 2

    override fun decide() = wander()
}
