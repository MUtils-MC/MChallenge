package de.miraculixx.mchallenge.modules.mods.misc.rhythm

import de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity.ProjectileRegistry

/** What every actor needs to reach: the tuning, and somewhere to put the arrows it fires. */
class RhythmContext(val settings: RhythmSettings) {
    val projectiles = ProjectileRegistry(settings)
}
