package de.miraculixx.mchallenge.fabric.challenge

import de.miraculixx.challenge.api.settings.ChallengeSetting
import de.miraculixx.mchallenge.fabric.display.Display
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.modules.challenges.flatten
import de.miraculixx.mutils.fabric.event.GameEvent
import de.miraculixx.mutils.fabric.event.Listener
import de.miraculixx.mutils.fabric.task.Task

/** Everything one running challenge owns */
class ChallengeContext(val session: ChallengeSession, val challenge: Challenges) {
    @PublishedApi
    internal val listeners = ArrayList<Pair<Listener<*>, Boolean>>()
    private val tasks = ArrayList<Task>()
    private val displays = ArrayList<Display>()
    private val settings = session.data(challenge).settings.flatten()

    @PublishedApi
    internal var closed = false
    var running = false
        private set

    val server get() = session.server
    val players get() = session.server.playerList.players.toList()

    @PublishedApi
    internal val events get() = session.scope.events

    fun int(key: String): Int = setting(key).toInt()!!.getValue()
    fun double(key: String): Double = setting(key).toDouble()!!.getValue()
    fun bool(key: String): Boolean = setting(key).toBool()!!.getValue()
    fun enum(key: String): String = setting(key).toEnum()!!.getValue()
    private fun setting(key: String): ChallengeSetting<*> = settings[key] ?: error("$challenge has no setting $key")

    inline fun <reified T : GameEvent> listen(whilePaused: Boolean = false, noinline handler: (T) -> Unit) {
        val listener = events.listen<T>(running || whilePaused, handler)
        listeners.add(listener to whilePaused)
        if (closed) listener.unregister()
    }

    /** Times are in ticks and stand still while paused */
    fun task(delay: Int = 0, period: Int = 0, action: (Task) -> Unit) =
        session.scope.tasks.run(delay, period, { running }, action).also {
            tasks.add(it)
            if (closed) it.cancel()
        }

    fun display(id: String, icon: String? = null) = session.displays.create("${challenge.name}.$id", icon).also { displays.add(it) }

    internal fun resume() {
        running = true
        displays.forEach { it.paused = false }
        listeners.forEach { it.first.register() }
    }

    internal fun pause() {
        running = false
        displays.forEach { it.paused = true }
        listeners.forEach { (listener, whilePaused) -> if (!whilePaused) listener.unregister() }
    }

    internal fun close() {
        displays.forEach { it.remove() }
        pause()
        closed = true
        listeners.forEach { it.first.unregister() }
        tasks.forEach { it.cancel() }
    }
}
