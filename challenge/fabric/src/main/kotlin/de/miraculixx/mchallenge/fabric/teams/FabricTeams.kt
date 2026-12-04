package de.miraculixx.mchallenge.fabric.teams

import de.miraculixx.challenge.api.modules.challenges.ChallengeStatus
import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mchallenge.modules.teams.ChallengeTeam
import de.miraculixx.mchallenge.modules.teams.TeamRegistry
import de.miraculixx.mchallenge.utils.config.configFolder
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import net.minecraft.world.scores.TeamColor
import java.io.File
import java.util.*

class FabricTeams(private val session: ChallengeSession) : TeamRegistry(File(configFolder, "data/teams.json")) {
    private val scoreboardPrefix = "mch_"
    private val server = session.server
    private val ChallengeTeam.scoreboardTeam get() = server.scoreboard.getPlayerTeam(scoreboardPrefix + name)

    override val locked get() = session.status != ChallengeStatus.STOPPED

    public override fun playerName(uuid: UUID): String? =
        server.playerList.getPlayer(uuid)?.gameProfile?.name ?: server.services().nameToIdCache().get(uuid).map { it.name }.orElse(null)

    override fun onDelete(team: ChallengeTeam) {
        team.scoreboardTeam?.let { server.scoreboard.removePlayerTeam(it) }
    }

    override fun onLeave(team: ChallengeTeam, uuid: UUID) {
        val name = playerName(uuid) ?: return
        team.scoreboardTeam?.takeIf { name in it.players }?.let { server.scoreboard.removePlayerFromTeam(name, it) }
    }

    override fun onUpdate(team: ChallengeTeam) {
        val sbTeam = team.scoreboardTeam ?: server.scoreboard.addPlayerTeam(scoreboardPrefix + team.name)
        val color = team.textColor()
        sbTeam.setColor(Optional.ofNullable(TeamColor.byName(team.color)))
        sbTeam.displayName = cmp(team.name, color).native()
        sbTeam.setPlayerPrefix(cmp("[${team.name}] ", color).native())
        team.members.forEach { uuid -> playerName(uuid)?.let { server.scoreboard.addPlayerToTeam(it, sbTeam) } }
    }

    internal fun setup() {
        server.scoreboard.playerTeams.filter { it.name.startsWith(scoreboardPrefix) }.forEach { server.scoreboard.removePlayerTeam(it) }
        getTeams().forEach { onUpdate(it) }
        session.scope.events.listen<PlayerJoinEvent> { event -> getTeam(event.player.uuid)?.let { onUpdate(it) } }
    }
}
