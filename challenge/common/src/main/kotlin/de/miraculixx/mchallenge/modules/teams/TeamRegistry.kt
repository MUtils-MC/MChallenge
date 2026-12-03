package de.miraculixx.mchallenge.modules.teams

import de.miraculixx.mchallenge.utils.config.Configurable
import de.miraculixx.mchallenge.utils.config.loadConfig
import de.miraculixx.mchallenge.utils.config.saveConfig
import net.kyori.adventure.text.format.NamedTextColor
import java.io.File
import java.util.*

abstract class TeamRegistry(private val file: File) : Configurable {
    private val palette = listOf(
        NamedTextColor.RED, NamedTextColor.BLUE, NamedTextColor.GREEN, NamedTextColor.YELLOW,
        NamedTextColor.AQUA, NamedTextColor.LIGHT_PURPLE, NamedTextColor.GOLD, NamedTextColor.DARK_AQUA,
        NamedTextColor.DARK_GREEN, NamedTextColor.DARK_PURPLE, NamedTextColor.DARK_RED, NamedTextColor.DARK_BLUE,
        NamedTextColor.GRAY, NamedTextColor.DARK_GRAY, NamedTextColor.WHITE, NamedTextColor.BLACK
    )
    private val nameRegex = Regex("[A-Za-z0-9_]{1,16}")
    private val teams: MutableMap<String, ChallengeTeam> = mutableMapOf()

    abstract val locked: Boolean
    protected abstract fun playerName(uuid: UUID): String?
    protected abstract fun onUpdate(team: ChallengeTeam)
    protected abstract fun onLeave(team: ChallengeTeam, uuid: UUID)
    protected abstract fun onDelete(team: ChallengeTeam)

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
        onDelete(team)
    }

    fun joinTeam(team: ChallengeTeam, uuid: UUID) {
        if (uuid in team.members) return
        leaveTeam(uuid)
        team.members.add(uuid)
        onUpdate(team)
    }

    /** @return the team the player left, null if the player was in no team */
    fun leaveTeam(uuid: UUID): ChallengeTeam? {
        val team = getTeam(uuid) ?: return null
        team.members.remove(uuid)
        onLeave(team, uuid)
        if (team.members.isEmpty()) deleteTeam(team)
        return team
    }

    fun setColor(team: ChallengeTeam, color: NamedTextColor) {
        team.color = NamedTextColor.NAMES.key(color)!!
        onUpdate(team)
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
        else playerName(UUID.fromString(group)) ?: "Unknown"

    override fun load() {
        teams.clear()
        file.loadConfig(emptyList<ChallengeTeam>()).forEach { teams[it.name.lowercase()] = it }
    }

    override fun save() {
        file.saveConfig(teams.values.toList())
    }
}
