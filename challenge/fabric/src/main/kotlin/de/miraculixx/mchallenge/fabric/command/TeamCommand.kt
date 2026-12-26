package de.miraculixx.mchallenge.fabric.command

import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.utils.*
import de.miraculixx.mchallenge.modules.teams.ChallengeTeam
import de.miraculixx.mcommons.text.*
import net.kyori.adventure.text.format.NamedTextColor

private fun teamArg() = text("team") { ctx -> ctx.source.server()?.let { ChallengeSession.of(it) }?.teams?.getTeams()?.map { it.name } ?: emptyList() }

internal fun teamCommand() = literal("team") {
    then(literal("list") {
        run { session ->
            val teams = session.teams.getTeams()
            if (teams.isEmpty()) return@run source.send("command.team.listEmpty")
            teams.forEach { team ->
                val members = team.members.joinToString(", ") { session.teams.playerName(it) ?: "Unknown" }
                source.send(cmp(team.name, team.textColor(), bold = true) + cmp(" - ") + cmp(members, NamedTextColor.WHITE))
            }
        }
    })
    then(literal("create") {
        then(text("name").run { session ->
            val player = player()
            if (isLocked(session)) return@run
            val name = arg("name")
            if (!session.teams.isValidName(name)) return@run source.send("command.team.invalidName")
            val team = session.teams.createTeam(name, player.uuid) ?: return@run source.send("command.team.exists", name)
            source.server.broadcast("command.team.created", source.textName, team.tag())
        })
    })
    then(literal("join") {
        then(teamArg().run { session ->
            val player = player()
            if (isLocked(session)) return@run
            val team = findTeam(session) ?: return@run
            if (player.uuid in team.members) return@run source.send("command.team.alreadyMember")
            session.teams.joinTeam(team, player.uuid)
            source.server.broadcast("command.team.joined", source.textName, team.tag())
        })
    })
    then(literal("leave") {
        run { session ->
            val player = player()
            if (isLocked(session)) return@run
            val team = session.teams.leaveTeam(player.uuid) ?: return@run source.send("command.team.notInTeam", source.textName)
            source.server.broadcast("command.team.left", source.textName, team.tag())
        }
    })
    then(literal("color") {
        then(teamArg().then(text("color") { NamedTextColor.NAMES.keys() }.run { session ->
            val team = findTeam(session) ?: return@run
            if (!source.isAdmin && source.player?.uuid !in team.members) return@run source.send("command.team.noPermission")
            val color = NamedTextColor.NAMES.value(arg("color").lowercase()) ?: return@run source.send("command.team.invalidColor", arg("color"))
            session.teams.setColor(team, color)
            source.send("command.team.color", team.tag())
        }))
    })
    then(literal("delete", true) {
        then(teamArg().run { session ->
            if (isLocked(session)) return@run
            val team = findTeam(session) ?: return@run
            session.teams.deleteTeam(team)
            source.server.broadcast("command.team.deleted", team.tag())
        })
    })
    then(literal("kick", true) {
        then(text("player") { ctx ->
            ctx.source.server()?.let { ChallengeSession.of(it) }?.teams?.let { t -> t.getTeams().flatMap { it.members }.mapNotNull { t.playerName(it) } } ?: emptyList()
        }.run { session ->
            if (isLocked(session)) return@run
            val name = arg("player")
            val target = session.teams.getTeams().flatMap { it.members }.firstOrNull { session.teams.playerName(it).equals(name, true) }
            val team = target?.let { session.teams.leaveTeam(it) } ?: return@run source.send("command.team.notInTeam", name)
            source.server.broadcast("command.team.kicked", name, team.tag())
        })
    })
}

private fun Ctx.isLocked(session: ChallengeSession) = session.teams.locked.also { if (it) source.send("command.team.locked") }

private fun Ctx.findTeam(session: ChallengeSession): ChallengeTeam? = session.teams.getTeam(arg("team")).also {
    if (it == null) source.send("command.team.unknown", arg("team"))
}
