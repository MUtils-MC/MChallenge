package de.miraculixx.mchallenge.modules.teams

import de.miraculixx.challenge.api.modules.challenges.ChallengeStatus
import de.miraculixx.kpaper.event.listen
import de.miraculixx.mchallenge.MChallenge
import de.miraculixx.mchallenge.modules.ChallengeManager
import de.miraculixx.mcommons.text.cmp
import org.bukkit.Bukkit
import org.bukkit.event.player.PlayerJoinEvent
import java.io.File
import java.util.*

object TeamManager : TeamRegistry(File("${MChallenge.configFolder.path}/data/teams.json")) {
    private const val SCOREBOARD_PREFIX = "mch_"
    private var scoreboardReady = false

    override val locked get() = ChallengeManager.status != ChallengeStatus.STOPPED

    override fun playerName(uuid: UUID) = Bukkit.getOfflinePlayer(uuid).name

    override fun onDelete(team: ChallengeTeam) {
        if (scoreboardReady) scoreboardTeam(team)?.unregister()
    }

    override fun onLeave(team: ChallengeTeam, uuid: UUID) {
        playerName(uuid)?.let { if (scoreboardReady) scoreboardTeam(team)?.removeEntry(it) }
    }

    override fun onUpdate(team: ChallengeTeam) {
        if (!scoreboardReady) return
        val sbTeam = scoreboardTeam(team) ?: Bukkit.getScoreboardManager().mainScoreboard.registerNewTeam(SCOREBOARD_PREFIX + team.name)
        val color = team.textColor()
        sbTeam.color(color)
        sbTeam.displayName(cmp(team.name, color))
        sbTeam.prefix(cmp("[${team.name}] ", color))
        team.members.forEach { uuid -> playerName(uuid)?.let { sbTeam.addEntry(it) } }
    }

    private fun scoreboardTeam(team: ChallengeTeam) = Bukkit.getScoreboardManager().mainScoreboard.getTeam(SCOREBOARD_PREFIX + team.name)

    /** Must be called after worlds are loaded, the main scoreboard is not available before */
    fun setup() {
        scoreboardReady = true
        val scoreboard = Bukkit.getScoreboardManager().mainScoreboard
        scoreboard.teams.filter { it.name.startsWith(SCOREBOARD_PREFIX) }.forEach { it.unregister() }
        getTeams().forEach { onUpdate(it) }
        listen<PlayerJoinEvent> {
            val team = getTeam(it.player.uniqueId) ?: return@listen
            onUpdate(team)
        }
    }
}
