package de.miraculixx.mchallenge.fabric.challenge

import de.miraculixx.challenge.api.modules.challenges.ChallengeStatus
import de.miraculixx.challenge.api.modules.challenges.ChallengeTags
import de.miraculixx.challenge.api.settings.ChallengeData
import de.miraculixx.mchallenge.fabric.display.Displays
import de.miraculixx.mchallenge.fabric.display.StatusTitle
import de.miraculixx.mchallenge.fabric.logger
import de.miraculixx.mchallenge.fabric.login.ServerLogin
import de.miraculixx.mchallenge.fabric.network.sendMenuUpdate
import de.miraculixx.mchallenge.fabric.teams.FabricTeams
import de.miraculixx.mchallenge.fabric.utils.broadcast
import de.miraculixx.mchallenge.modules.ChallengeMetrics
import de.miraculixx.mchallenge.modules.challenges.*
import de.miraculixx.mchallenge.utils.UniversalChallenge
import de.miraculixx.mchallenge.utils.config.ConfigManager
import de.miraculixx.mchallenge.utils.config.configFolder
import de.miraculixx.mchallenge.utils.config.json
import de.miraculixx.mchallenge.utils.config.loadConfig
import de.miraculixx.mchallenge.utils.config.saveConfig
import de.miraculixx.mutils.fabric.ServerScope
import de.miraculixx.mutils.fabric.event.ChallengeStatusEvent
import de.miraculixx.mutils.fabric.event.TimerStatusEvent
import de.miraculixx.mchallenge.fabric.command.startChallenges
import kotlinx.serialization.json.JsonObject
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.minecraft.server.MinecraftServer
import java.io.File

/** The challenge state of one server or singleplayer world */
class ChallengeSession private constructor(val scope: ServerScope) {
    private class Running(val ctx: ChallengeContext, val challenge: FabricChallenge)

    private val settingsFile = File(configFolder, "settings.json")
    private val favoritesFile = File(configFolder, "favorites.json")
    private val historyFile = File(configFolder, "history.json")
    private val settings = HashMap<Challenges, ChallengeData>()
    private val active = ArrayList<Running>()
    private val gate = ModGate(this)
    private var runs = 0

    val server = scope.server
    val displays = Displays(this)
    val teams = FabricTeams(this)
    val login = ServerLogin(this)
    val damage = ChallengeDamage(this)
    val worlds = ChallengeWorlds(this)
    val favorites: MutableSet<UniversalChallenge> = favoritesFile.loadConfig(emptySet<UniversalChallenge>()).toMutableSet()
    val history: MutableList<UniversalChallenge> = historyFile.loadConfig(emptyList<UniversalChallenge>()).toMutableList()
    var status = ChallengeStatus.STOPPED
        private set(value) {
            val wasRunning = field == ChallengeStatus.RUNNING
            field = value
            val run = value == ChallengeStatus.RUNNING
            if (wasRunning != run) scope.events.call(ChallengeStatusEvent(run, !run || active.all { it.challenge.deathsCount }))
        }
    var startErrors = emptyList<String>()
    val running get() = active.map { it.ctx.challenge }
    internal val contexts get() = active.map { it.ctx }

    /** The running instance, null while stopped */
    fun instance(challenge: Challenges): FabricChallenge? = active.firstOrNull { it.ctx.challenge == challenge }?.challenge

    fun data(challenge: Challenges) = settings.getSetting(challenge)

    fun reset(challenge: Challenges) {
        val wasActive = data(challenge).active
        settings.resetSetting(challenge)
        data(challenge).active = wasActive
    }

    val enabled get() = FabricChallenges.available.filter { data(it).active }
    private fun isLocked(challenge: Challenges) = !login.premium && ChallengeTags.FREE !in challenge.filter

    /** Players who keep the enabled challenges from starting because they do not have the mod */
    fun playersWithoutMod() = gate.missing(enabled.filterNot { isLocked(it) })

    fun start(): Boolean {
        if (status == ChallengeStatus.RUNNING || playersWithoutMod().isNotEmpty()) return false
        if (status == ChallengeStatus.PAUSED) halt()
        enabled.forEach { challenge ->
            if (isLocked(challenge)) return@forEach server.broadcast("fabric.login.required", challenge.name)
            val ctx = ChallengeContext(this, challenge, ++runs)
            val instance = guard(challenge) { FabricChallenges.create(ctx).takeIf { it.start() } } ?: return@forEach ctx.close()
            active.add(Running(ctx, instance))
            val entry = UniversalChallenge(challenge)
            history.remove(entry)
            history.add(0, entry)
        }
        if (active.isEmpty()) {
            worlds.close()
            return false
        }
        worlds.open()
        status = ChallengeStatus.RUNNING
        ChallengeMetrics.started(running.map { it.name })
        register()
        sendMenuUpdate(this)
        StatusTitle.START.show(server)
        return true
    }

    fun stop() = halt().also { if (it) StatusTitle.STOP.show(server) }

    private fun halt(): Boolean {
        if (status == ChallengeStatus.STOPPED) return false
        if (status == ChallengeStatus.RUNNING) unregister()
        active.forEach {
            guard(it.ctx.challenge) { it.challenge.stop() }
            it.ctx.close()
        }
        active.clear()
        worlds.close()
        status = ChallengeStatus.STOPPED
        ChallengeMetrics.stopped()
        gate.release()
        sendMenuUpdate(this)
        return true
    }

    fun pause(): Boolean {
        if (status != ChallengeStatus.RUNNING) return false
        unregister()
        status = ChallengeStatus.PAUSED
        ChallengeMetrics.paused()
        sendMenuUpdate(this)
        StatusTitle.PAUSE.show(server)
        return true
    }

    fun resume(): Boolean {
        if (status != ChallengeStatus.PAUSED) return false
        register()
        status = ChallengeStatus.RUNNING
        ChallengeMetrics.resumed()
        sendMenuUpdate(this)
        StatusTitle.RESUME.show(server)
        return true
    }

    private fun register() = active.forEach {
        it.ctx.resume()
        guard(it.ctx.challenge) { it.challenge.register() }
    }

    private fun unregister() = active.forEach {
        guard(it.ctx.challenge) { it.challenge.unregister() }
        it.ctx.pause()
    }

    /** One broken challenge must not take the others down */
    private fun <T> guard(challenge: Challenges, action: () -> T): T? = try {
        action()
    } catch (e: Exception) {
        logger.error("Challenge $challenge failed", e)
        null
    }

    private fun open() {
        // Saved values are put on top of the defaults, so old or broken entries never break the rest
        settingsFile.loadConfig(JsonObject(emptyMap())).forEach { (key, value) ->
            val challenge = Challenges.entries.firstOrNull { it.name == key } ?: return@forEach
            val saved = runCatching { json.decodeFromJsonElement(ChallengeData.serializer(), value) }.getOrNull()
                ?: return@forEach logger.warn("Ignored broken settings of $key")
            val data = data(challenge)
            val values = data.settings.flatten()
            saved.settings.flatten().forEach { (path, setting) -> values[path]?.setText(setting.asText()) }
            data.active = saved.active
        }
        teams.load()
        teams.setup()
        displays.setup()
        damage.setup()
        gate.setup()
        login.start()
        followTimer()
    }

    /** With MTimer installed, the challenges start, resume and pause together with the global timer */
    private fun followTimer() = scope.events.listen<TimerStatusEvent> { event ->
        when {
            event.running && status == ChallengeStatus.PAUSED -> if (resume()) server.broadcast("command.challenge.continue", "Timer")
            event.running && status == ChallengeStatus.STOPPED -> startChallenges(server.createCommandSourceStack(server.overworld()), this)
            !event.running && status == ChallengeStatus.RUNNING -> if (pause()) server.broadcast("command.challenge.pause", "Timer")
        }
    }

    fun save() {
        settingsFile.saveConfig(settings.filter { (challenge, data) -> data != ChallengeData(challenge.getDefaultSettings()) })
        favoritesFile.saveConfig(favorites)
        historyFile.saveConfig(history)
        teams.save()
        ConfigManager.save()
    }

    private fun close() {
        halt()
        login.close()
        save()
    }

    companion object {
        var current: ChallengeSession? = null
            private set

        fun of(server: MinecraftServer) = current?.takeIf { it.server === server }

        internal fun registerLifecycle() {
            ServerLifecycleEvents.SERVER_STARTED.register { server ->
                current = ServerScope.of(server)?.let { ChallengeSession(it) }?.apply { open() }
            }
            ServerLifecycleEvents.SERVER_STOPPING.register { server ->
                of(server)?.close()
                current = null
            }
        }
    }
}
