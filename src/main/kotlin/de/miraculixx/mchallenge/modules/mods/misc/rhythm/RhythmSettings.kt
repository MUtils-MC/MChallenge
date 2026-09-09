package de.miraculixx.mchallenge.modules.mods.misc.rhythm

/**
 * @param beatPeriod ticks between two beats - 10 is 120 BPM
 * @param beatWindow how many ticks around a beat still count as on time
 * @param patientMode the world waits for the player instead of the other way round
 */
data class RhythmSettings(
    val beatPeriod: Int = 10,
    val beatWindow: Int = 3,
    val patientMode: Boolean = false
)
