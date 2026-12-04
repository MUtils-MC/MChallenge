package de.miraculixx.mchallenge.modules

import de.miraculixx.mchallenge.MChallenge
import de.miraculixx.mchallenge.PluginManager
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.modules.challenges.challenges
import de.miraculixx.mchallenge.modules.challenges.getSetting
import de.miraculixx.mchallenge.utils.Metrics
import de.miraculixx.mchallenge.utils.config.ConfigManager
import de.miraculixx.mchallenge.utils.config.Configurable
import de.miraculixx.mchallenge.utils.config.loadConfig
import de.miraculixx.mchallenge.utils.config.saveConfig
import de.miraculixx.mchallenge.utils.getAccountStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.bukkit.Bukkit
import java.io.File

/**
 * Counts challenge starts and running time for the anonymous daily metrics report (metrics/mch/server).
 * Unsent usage is saved with the config and survives restarts, an accepted report subtracts exactly what it carried.
 */
object ChallengeMetrics : Configurable {
    private const val MINUTE = 60_000L
    private val file = File(MChallenge.configFolder, "metrics-usage.json")

    @Serializable
    private data class Usage(var starts: Int = 0, var millis: Long = 0)

    private val usage = HashMap<String, Usage>()
    private var running: List<String> = emptyList()
    private var paused = false
    private var since = 0L
    private var pending: Map<String, Usage> = emptyMap()

    fun start() {
        val hint = "\"metrics\": false in ${File(MChallenge.configFolder, "config.json").path}"
        Metrics.start(
            "mch", "server", "MChallenge", "versions, account state, used challenges",
            File(MChallenge.configFolder, "metrics.json").toPath(), PluginManager.slF4JLogger, hint,
            { ConfigManager.settings.metrics }, ::sent, ::payload,
        )
    }

    @Synchronized
    fun started(keys: List<String>) {
        checkpoint()
        running = keys
        paused = false
        since = System.currentTimeMillis()
        keys.forEach { usage.getOrPut(it) { Usage() }.starts++ }
    }

    @Synchronized
    fun paused() {
        checkpoint()
        paused = true
    }

    @Synchronized
    fun resumed() {
        paused = false
        since = System.currentTimeMillis()
    }

    @Synchronized
    fun stopped() {
        checkpoint()
        running = emptyList()
    }

    private fun checkpoint() {
        if (running.isEmpty() || paused) return
        val now = System.currentTimeMillis()
        running.forEach { usage.getOrPut(it) { Usage() }.millis += now - since }
        since = now
    }

    @Synchronized
    private fun payload(id: String): JsonObject {
        checkpoint()
        pending = usage.mapValues { (_, it) -> Usage(it.starts, it.millis / MINUTE * MINUTE) }
        val active = Challenges.entries.filter { challenges.getSetting(it).active }.mapTo(HashSet()) { it.name }
        return buildJsonObject {
            put("id", id)
            put("platform", Bukkit.getName())
            put("mcVersion", Bukkit.getMinecraftVersion())
            put("version", PluginManager.pluginMeta.version)
            put("keyConnected", runCatching { getAccountStatus() }.getOrDefault(false))
            put("addons", ChallengeManager.getCustomChallenges().size)
            putJsonObject("challenges") {
                (active + pending.keys).forEach { key ->
                    val used = pending[key]
                    putJsonObject(key) {
                        if (key in active) put("active", true)
                        if (used != null && used.starts > 0) put("starts", used.starts)
                        if (used != null && used.millis > 0) put("minutes", used.millis / MINUTE)
                    }
                }
            }
        }
    }

    @Synchronized
    private fun sent() {
        pending.forEach { (key, sent) ->
            val current = usage[key] ?: return@forEach
            current.starts -= sent.starts
            current.millis -= sent.millis
        }
        pending = emptyMap()
        usage.entries.removeIf { it.value.starts <= 0 && it.value.millis <= 0 }
        save()
    }

    @Synchronized
    override fun load() {
        usage.putAll(file.loadConfig<Map<String, Usage>>(emptyMap()))
    }

    @Synchronized
    override fun save() {
        checkpoint()
        file.saveConfig<Map<String, Usage>>(usage)
    }
}
