package de.miraculixx.mchallenge.modules.teams

import de.miraculixx.challenge.api.modules.challenges.ChallengeStatus
import de.miraculixx.kpaper.event.listen
import de.miraculixx.mchallenge.MChallenge
import de.miraculixx.mchallenge.modules.ChallengeManager
import de.miraculixx.mchallenge.utils.config.Configurable
import de.miraculixx.mchallenge.utils.config.loadConfig
import de.miraculixx.mchallenge.utils.config.saveConfig
import de.miraculixx.mcommons.serializer.UUIDSerializer
import de.miraculixx.mcommons.text.cmp
import kotlinx.serialization.Serializable
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.event.player.PlayerJoinEvent
import java.io.File
import java.util.*

object TeamManager : Configurable {
    private val file = File("${MChallenge.configFolder.path}/data/teams.json")
    private const val SCOREBOARD_PREFIX = "mch_"
    private val palette = listOf(
        NamedTextColor.RED, NamedTextColor.BLUE, NamedTextColor.GREEN, NamedTextColor.YELLOW,
        NamedTextColor.AQUA, NamedTextColor.LIGHT_PURPLE, NamedTextColor.GOLD, NamedTextColor.DARK_AQUA,
        NamedTextColor.DARK_GREEN, NamedTextColor.DARK_PURPLE, NamedTextColor.DARK_RED, NamedTextColor.DARK_BLUE,
        NamedTextColor.GRAY, NamedTextColor.DARK_GRAY, NamedTextColor.WHITE, NamedTextColor.BLACK
    )
    private val nameRegex = Regex("[A-Za-z0-9_]{1,16}")
    private val teams: MutableMap<String, ChallengeTeam> = mutableMapOf()
    private var scoreboardReady = false

    val locked get() = ChallengeManager.status != ChallengeStatus.STOPPED

    fun getTeams(): Collection<ChallengeTeam> = teams.values
    fun getTeam(name: String) = teams[name.lowercase()]
    fun getTeam(uuid: UUID) = teams.values.firstOrNull { uuid in it.members }
    fun isValidName(name: String) = nameRegex.matches(name)

    fun createTeam(name: String, owner: UUID): ChallengeTeam? {
        if (getTeam(name) != null) return null
        val used = teams.values.map { it.color }.toSet()
        val color = palette.firstOrNull { NamedTextColor.NAMES.key(it) !in used } ?: palette.random()
        val team = ChallengeTeam(name, NamedTextColor.NAMES.key(color)!!)
        teams[name.lowercase()] = team
        joinTeam(team, owner)
        return team
    }

    fun deleteTeam(team: ChallengeTeam) {
        teams.remove(team.name.lowercase())
        if (scoreboardReady) Bukkit.getScoreboardManager().mainScoreboard.getTeam(SCOREBOARD_PREFIX + team.name)?.unregister()
    }

    fun joinTeam(team: ChallengeTeam, uuid: UUID) {
        if (uuid in team.members) return
        leaveTeam(uuid)
        team.members.add(uuid)
        updateScoreboard(team)
    }

    /** @return the team the player left, null if the player was in no team */
    fun leaveTeam(uuid: UUID): ChallengeTeam? {
        val team = getTeam(uuid) ?: return null
        team.members.remove(uuid)
        Bukkit.getOfflinePlayer(uuid).name?.let { if (scoreboardReady) Bukkit.getScoreboardManager().mainScoreboard.getTeam(SCOREBOARD_PREFIX + team.name)?.removeEntry(it) }
        if (team.members.isEmpty()) deleteTeam(team)
        return team
    }

    fun setColor(team: ChallengeTeam, color: NamedTextColor) {
        team.color = NamedTextColor.NAMES.key(color)!!
        updateScoreboard(team)
    }

    /*
     * Groups unify teams and teamless players for challenges with shared progress.
     * A group key is either "team:<name>" or the player UUID for solo players.
     */
    fun groupOf(uuid: UUID) = getTeam(uuid)?.let { "team:${it.name.lowercase()}" } ?: uuid.toString()

    fun membersOf(group: String): Set<UUID> =
        if (group.startsWith("team:")) teams[group.removePrefix("team:")]?.members ?: emptySet()
        else setOf(UUID.fromString(group))

    /** @return a MiniMessage string naming the group (colored team name or player name) */
    fun tagOf(group: String): String =
        if (group.startsWith("team:")) teams[group.removePrefix("team:")]?.tag() ?: group
        else Bukkit.getOfflinePlayer(UUID.fromString(group)).name ?: "Unknown"

    private fun updateScoreboard(team: ChallengeTeam) {
        if (!scoreboardReady) return
        val scoreboard = Bukkit.getScoreboardManager().mainScoreboard
        val sbTeam = scoreboard.getTeam(SCOREBOARD_PREFIX + team.name) ?: scoreboard.registerNewTeam(SCOREBOARD_PREFIX + team.name)
        val color = team.textColor()
        sbTeam.color(color)
        sbTeam.displayName(cmp(team.name, color))
        sbTeam.prefix(cmp("[${team.name}] ", color))
        team.members.forEach { uuid -> Bukkit.getOfflinePlayer(uuid).name?.let { sbTeam.addEntry(it) } }
    }

    /** Must be called after worlds are loaded, the main scoreboard is not available before */
    fun setup() {
        scoreboardReady = true
        val scoreboard = Bukkit.getScoreboardManager().mainScoreboard
        scoreboard.teams.filter { it.name.startsWith(SCOREBOARD_PREFIX) }.forEach { it.unregister() }
        teams.values.forEach { updateScoreboard(it) }
        listen<PlayerJoinEvent> {
            val team = getTeam(it.player.uniqueId) ?: return@listen
            updateScoreboard(team)
        }
    }

    override fun load() {
        teams.clear()
        file.loadConfig(emptyList<ChallengeTeam>()).forEach { teams[it.name.lowercase()] = it }
    }

    override fun save() {
        file.saveConfig(teams.values.toList())
    }

    @Serializable
    data class ChallengeTeam(
        val name: String,
        var color: String,
        val members: MutableSet<@Serializable(UUIDSerializer::class) UUID> = mutableSetOf()
    ) {
        fun textColor() = NamedTextColor.NAMES.value(color) ?: NamedTextColor.WHITE
        fun tag() = "<$color>$name</$color>"
    }
}
