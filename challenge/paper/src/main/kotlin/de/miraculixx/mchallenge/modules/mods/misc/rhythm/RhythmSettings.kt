package de.miraculixx.mchallenge.modules.mods.misc.rhythm

/**
 * Tuning for one running Rhythm Craft instance. Not wired to the challenge settings GUI yet.
 *
 * @param beatPeriod ticks between two beats - 10 is 120 BPM
 * @param beatWindow how many ticks around a beat still count as on time
 * @param patientMode easy mode - the world waits for the player instead of the other way round
 * @param telegraphs mark the cell every mob will act on next beat
 * @param mobRange how far a mob looks for a player, in blocks
 * @param attackCooldownBeats beats a mob has to wait between two attacks
 * @param rangedMinDistance closer than this and a ranged mob backs off, in cells
 * @param rangedMaxDistance further than this and a ranged mob closes in, in cells
 * @param arrowBlocksPerBeat cells an arrow crosses per beat
 * @param arrowDamage damage one grid arrow deals
 * @param arrowLifetimeBeats beats an arrow flies before it gives up
 */
data class RhythmSettings(
    val beatPeriod: Int = 10,
    val beatWindow: Int = 3,
    val patientMode: Boolean = false,
    val telegraphs: Boolean = true,
    val mobRange: Double = 16.0,
    val attackCooldownBeats: Int = 1,
    val rangedMinDistance: Int = 3,
    val rangedMaxDistance: Int = 6,
    val arrowBlocksPerBeat: Int = 2,
    val arrowDamage: Double = 4.0,
    val arrowLifetimeBeats: Int = 10
)
