package de.miraculixx.mchallenge.fabric.client.menu

import de.miraculixx.mbridge.WebClient
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory

/** Challenges marked as "new" in `data/challenges.json` on GitHub, so they change without an update of the mod. Empty when offline */
object FeaturedChallenges {
    private const val SOURCE = "https://raw.githubusercontent.com/MUtils-MC/MChallenge/master/data/challenges.json"

    @Serializable
    private class Entry(val key: String, val new: Boolean = false)

    @Volatile
    var current = emptySet<Challenges>()

    internal fun load() {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { current = parse(WebClient.get(SOURCE)) }
                .onFailure { LoggerFactory.getLogger("MChallenge").warn("Could not load the featured challenges: ${it.message}") }
        }
    }

    /** Challenges this version does not know are skipped */
    fun parse(text: String): Set<Challenges> {
        val new = CoreNetwork.json.decodeFromString<List<Entry>>(text).filter { it.new }.map { it.key }.toSet()
        return Challenges.entries.filter { it.name in new }.toSet()
    }
}
