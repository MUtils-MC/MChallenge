package de.miraculixx.mtimer.fabric

import de.miraculixx.timer.api.MTimerAPI
import java.util.*
import kotlin.time.Duration

/** The Timer-API for addons. Its logics stay registered for all worlds, they run for the global timer of the open one */
object TimerApi : MTimerAPI() {
    private val tickLogics = mutableListOf<(Duration) -> Unit>()
    private val startLogics = mutableListOf<() -> Unit>()
    private val stopLogics = mutableListOf<() -> Unit>()
    private val session get() = TimerSession.current

    init {
        INSTANCE = this
    }

    internal fun fire(running: Boolean) = (if (running) startLogics else stopLogics).forEach { guard { it() } }
    internal fun tick(time: Duration) = tickLogics.forEach { guard { it(time) } }

    private fun guard(action: () -> Unit) = try {
        action()
    } catch (e: Exception) {
        logger.error("Timer addon failed", e)
    }

    override fun getTimerStatus() = session?.global?.running ?: false
    override fun getTimerStatus(uuid: UUID) = session?.personal?.get(uuid)?.running ?: false
    override fun startTimer() = session?.let { it.start(it.global) } ?: false
    override fun startTimer(uuid: UUID) = session?.let { it.start(it.personal(uuid)) } ?: false
    override fun stopTimer() = session?.let { it.pause(it.global) } ?: false
    override fun stopTimer(uuid: UUID) = session?.let { it.pause(it.personal(uuid)) } ?: false

    override fun setTime(duration: Duration) {
        session?.let { it.change(it.global) { time = duration } }
    }

    override fun setTime(uuid: UUID, duration: Duration): Boolean {
        val session = session ?: return false
        val timer = session.personal[uuid] ?: return false
        session.change(timer) { time = duration }
        return true
    }

    override fun addTickLogic(onTick: (Duration) -> Unit) {
        tickLogics += onTick
    }

    override fun onStopLogic(onStop: () -> Unit) {
        stopLogics += onStop
    }

    override fun onStartLogic(onStart: () -> Unit) {
        startLogics += onStart
    }
}
