package de.miraculixx.mutils.fabric

import de.miraculixx.mutils.fabric.event.EventBus
import de.miraculixx.mutils.fabric.task.TaskScheduler
import net.fabricmc.fabric.api.event.Event
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents
import net.minecraft.resources.Identifier
import net.minecraft.server.MinecraftServer

/** Everything bound to one running server or singleplayer world. Thrown away when it closes */
class ServerScope private constructor(val server: MinecraftServer) {
    val events = EventBus()
    val tasks = TaskScheduler()
    val visibility = PlayerVisibility(this)

    /** Only answers packets made for this server, 0 is never used */
    val sessionId = (1..Int.MAX_VALUE).random()

    companion object {
        private val EARLY = Identifier.fromNamespaceAndPath("mutils", "early")
        private val LATE = Identifier.fromNamespaceAndPath("mutils", "late")

        @Volatile
        private var current: ServerScope? = null

        fun of(server: MinecraftServer) = current?.takeIf { it.server === server }

        internal fun register() {
            ServerLifecycleEvents.SERVER_STARTING.apply {
                addPhaseOrdering(EARLY, Event.DEFAULT_PHASE)
                register(EARLY) { current = ServerScope(it) }
            }
            ServerLifecycleEvents.SERVER_STOPPED.apply {
                addPhaseOrdering(Event.DEFAULT_PHASE, LATE)
                register(LATE) { if (current?.server === it) current = null }
            }
            ServerTickEvents.END_SERVER_TICK.register { of(it)?.tasks?.tick() }
        }
    }
}
