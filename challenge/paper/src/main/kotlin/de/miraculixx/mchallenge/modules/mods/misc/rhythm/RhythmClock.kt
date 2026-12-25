package de.miraculixx.mchallenge.modules.mods.misc.rhythm

import de.miraculixx.kpaper.runnables.KPaperRunnable
import de.miraculixx.kpaper.runnables.task
import de.miraculixx.mchallenge.modules.mods.misc.rhythm.input.Timing
import kotlin.math.min

/**
 * The global beat.
 * Player input only ever queues an action, it never performs one.
 * In [RhythmSettings.patientMode] the clock does not advance on its own. [requestBeat] fires
 * it, so the world only moves when a player does.
 */
class RhythmClock(
    private val settings: RhythmSettings,
    private val onTick: (phase: Int) -> Unit,
    private val onBeat: (beat: Long) -> Unit
) {
    var beat = 0L; private set
    var phase = 0; private set

    private var beatTask: KPaperRunnable? = null

    val isPatient get() = settings.patientMode

    fun start() {
        if (beatTask != null) return
        beat = 0L
        phase = 0
        beatTask = task(true, 0, 1) { advance() }
    }

    fun stop() {
        beatTask?.cancel()
        beatTask = null
    }

    /** How cleanly an input arriving right now hits its nearest beat. */
    fun grade(): Timing {
        if (settings.patientMode) return Timing.PERFECT
        val distance = min(phase, settings.beatPeriod - phase)
        return when {
            distance == 0 -> Timing.PERFECT
            distance <= settings.beatWindow -> Timing.GOOD
            else -> Timing.MISS
        }
    }

    /**
     * True while the nearest beat is the one that already fired, so an input arriving now
     * belongs to [beat] and has to be performed immediately instead of being queued
     */
    fun isLate() = !settings.patientMode && phase <= settings.beatWindow

    /** Patient mode only */
    fun requestBeat() {
        if (settings.patientMode) fire()
    }

    private fun advance() {
        if (settings.patientMode) return
        onTick(phase)
        phase++
        if (phase >= settings.beatPeriod) {
            phase = 0
            fire()
        }
    }

    private fun fire() {
        beat++
        onBeat(beat)
    }
}
