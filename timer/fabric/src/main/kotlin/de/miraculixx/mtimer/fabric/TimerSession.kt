package de.miraculixx.mtimer.fabric

import de.miraculixx.mutils.fabric.ServerScope
import de.miraculixx.mutils.fabric.event.ChallengeStatusEvent
import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import de.miraculixx.mutils.fabric.event.PlayerQuitEvent
import de.miraculixx.mutils.fabric.event.TimerStatusEvent
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.util.*
import kotlin.time.Duration

/** The timers of one running world. Thrown away when it closes */
class TimerSession private constructor(val scope: ServerScope) {
    val server: MinecraftServer = scope.server
    private val saved = server.dataStorage.computeIfAbsent(TimerSave.TYPE)
    val global get() = saved.global
    val personal: Map<UUID, FabricTimer> get() = saved.personal
    val rules = TimerRules(this)
    val display = TimerDisplay(this)

    /** Creates the personal timer of [uuid]. It starts hidden, with the look of the global timer, like on Paper */
    fun personal(uuid: UUID): FabricTimer = saved.personal.getOrPut(uuid) {
        FabricTimer(uuid).apply {
            designId = global.designId
            visible = false
        }.also { saved.setDirty() }
    }

    /** The timer this player sees: a running global timer always wins, then an own visible one */
    fun shown(player: ServerPlayer): FabricTimer? {
        val own = saved.personal[player.uuid]?.takeIf { it.visible }
        return when {
            global.visible && global.running -> global
            own != null -> own
            global.visible -> global
            else -> null
        }
    }

    fun start(timer: FabricTimer) = setRunning(timer, true)
    fun pause(timer: FabricTimer) = setRunning(timer, false)

    private fun setRunning(timer: FabricTimer, running: Boolean): Boolean {
        if (timer.running == running) return false
        timer.running = running
        changed(timer)
        if (timer.personal) return true
        rules.update()
        TimerApi.fire(running)
        scope.events.call(TimerStatusEvent(running))
        return true
    }

    fun reset(timer: FabricTimer) {
        pause(timer)
        timer.time = Duration.ZERO
        changed(timer)
    }

    inline fun change(timer: FabricTimer, edit: FabricTimer.() -> Unit) {
        timer.edit()
        changed(timer)
    }

    /** Saves and shows a change right away, instead of with the next regular update */
    fun changed(timer: FabricTimer) {
        saved.setDirty()
        display.changed(timer)
    }

    private fun tick() {
        if (global.tick()) timeUp(global)
        if (global.running) TimerApi.tick(global.time)
        saved.personal.values.forEach { timer ->
            if (server.playerList.getPlayer(timer.owner!!) == null) return@forEach
            if (timer.tick()) timeUp(timer)
        }
        if (global.running || saved.personal.values.any { it.running }) saved.setDirty()
        display.tick()
    }

    private fun timeUp(timer: FabricTimer) {
        pause(timer)
        display.timeUp(timer)
    }

    private fun open() {
        // Nobody plays while the world is closed, so it never continues by itself
        global.running = false
        saved.personal.values.forEach { it.running = false }
        rules.update()
        scope.events.listen<PlayerJoinEvent> { display.join(it.player) }
        scope.events.listen<PlayerQuitEvent> { event ->
            saved.personal[event.player.uuid]?.let { pause(it) }
            display.quit(event.player)
            TimerNetwork.forget(event.player)
        }
        scope.events.listen<ChallengeStatusEvent> { event ->
            if (event.running && start(global)) server.broadcast("command.resume", "MChallenge")
            if (!event.running && pause(global)) server.broadcast("command.pause", "MChallenge")
        }
        scope.tasks.run(period = 1) { tick() }
    }

    private fun close() {
        rules.close()
        display.close()
    }

    companion object {
        @Volatile
        var current: TimerSession? = null
            private set

        fun of(server: MinecraftServer) = current?.takeIf { it.server === server }

        internal fun registerLifecycle() {
            ServerLifecycleEvents.SERVER_STARTED.register { server ->
                current = ServerScope.of(server)?.let { TimerSession(it) }?.apply { open() }
            }
            ServerLifecycleEvents.SERVER_STOPPING.register { server ->
                of(server)?.close()
                current = null
            }
        }
    }
}
