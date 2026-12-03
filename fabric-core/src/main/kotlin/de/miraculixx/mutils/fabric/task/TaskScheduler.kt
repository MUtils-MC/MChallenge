package de.miraculixx.mutils.fabric.task

import de.miraculixx.mutils.fabric.logger

class Task internal constructor(private var wait: Int, private val period: Int, private val active: () -> Boolean, private val action: (Task) -> Unit) {
    var cancelled = false
        private set

    fun cancel() {
        cancelled = true
    }

    internal fun tick() {
        if (cancelled || !active() || wait-- > 0) return
        if (period < 1) cancel() else wait = period - 1
        try {
            action(this)
        } catch (e: Exception) {
            logger.error("Task failed and was cancelled", e)
            cancel()
        }
    }
}

/** Runs tasks on the server thread, times are in ticks */
class TaskScheduler {
    private val tasks = ArrayList<Task>()

    /**
     * @param period 0 to run only once
     * @param active the task waits while this is false
     */
    fun run(delay: Int = 0, period: Int = 0, active: () -> Boolean = { true }, action: (Task) -> Unit) =
        Task(delay, period, active, action).also { tasks.add(it) }

    internal fun tick() {
        for (i in tasks.indices) tasks[i].tick()
        tasks.removeIf { it.cancelled }
    }
}
