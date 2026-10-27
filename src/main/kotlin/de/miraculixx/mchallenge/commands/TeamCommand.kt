package de.miraculixx.mchallenge.commands

import de.miraculixx.kpaper.extensions.broadcast
import de.miraculixx.kpaper.extensions.bukkit.msg
import de.miraculixx.mchallenge.modules.teams.TeamManager
import de.miraculixx.mchallenge.modules.teams.TeamManager.ChallengeTeam
import de.miraculixx.mcommons.extensions.soundError
import de.miraculixx.mcommons.serializer.miniMessage
import de.miraculixx.mcommons.text.*
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.kotlindsl.*
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

private const val ADMIN_PERMISSION = "mchallenge.command.team.admin"
private val teamSuggestions = ArgumentSuggestions.stringCollection<CommandSender> { TeamManager.getTeams().map { it.name } }

fun CommandTree.teamCommand() = literalArgument("team") {
    literalArgument("list") {
        anyExecutor { sender, _ ->
            val teams = TeamManager.getTeams()
            if (teams.isEmpty()) {
                sender.sendMessage(prefix + sender.msg("command.team.listEmpty"))
                return@anyExecutor
            }
            sender.sendMessage(miniMessage.deserialize("<blue><st>          </st>[ Teams ]<st>          "))
            teams.forEach { team ->
                val members = team.members.joinToString(", ") { Bukkit.getOfflinePlayer(it).name ?: "Unknown" }
                sender.sendMessage(cmp(team.name, team.textColor(), bold = true) + cmp(" - ") + cmp(members, NamedTextColor.WHITE))
            }
        }
    }

    literalArgument("create") {
        stringArgument("name") {
            playerExecutor { player, args ->
                if (player.isLocked()) return@playerExecutor
                val name = args[0] as String
                if (!TeamManager.isValidName(name)) return@playerExecutor player.fail("command.team.invalidName")
                val team = TeamManager.createTeam(name, player.uniqueId) ?: return@playerExecutor player.fail("command.team.exists", name)
                broadcast(prefix, "command.team.created", listOf(player.name, team.tag()))
            }
        }
    }

    literalArgument("join") {
        stringArgument("team") {
            replaceSuggestions(teamSuggestions)
            playerExecutor { player, args ->
                if (player.isLocked()) return@playerExecutor
                val team = player.findTeam(args[0] as String) ?: return@playerExecutor
                if (player.uniqueId in team.members) return@playerExecutor player.fail("command.team.alreadyMember")
                TeamManager.joinTeam(team, player.uniqueId)
                broadcast(prefix, "command.team.joined", listOf(player.name, team.tag()))
            }
        }
    }

    literalArgument("leave") {
        playerExecutor { player, _ ->
            if (player.isLocked()) return@playerExecutor
            val team = TeamManager.leaveTeam(player.uniqueId) ?: return@playerExecutor player.fail("command.team.notInTeam", player.name)
            broadcast(prefix, "command.team.left", listOf(player.name, team.tag()))
        }
    }

    literalArgument("color") {
        stringArgument("team") {
            replaceSuggestions(teamSuggestions)
            stringArgument("color") {
                replaceSuggestions(ArgumentSuggestions.stringCollection { NamedTextColor.NAMES.keys() })
                anyExecutor { sender, args ->
                    val team = sender.findTeam(args[0] as String) ?: return@anyExecutor
                    if (!sender.hasPermission(ADMIN_PERMISSION) && (sender !is Player || sender.uniqueId !in team.members))
                        return@anyExecutor sender.fail("command.team.noPermission")
                    val colorName = args[1] as String
                    val color = NamedTextColor.NAMES.value(colorName.lowercase()) ?: return@anyExecutor sender.fail("command.team.invalidColor", colorName)
                    TeamManager.setColor(team, color)
                    sender.sendMessage(prefix + sender.msg("command.team.color", listOf(team.tag())))
                }
            }
        }
    }

    literalArgument("delete") {
        withPermission(ADMIN_PERMISSION)
        stringArgument("team") {
            replaceSuggestions(teamSuggestions)
            anyExecutor { sender, args ->
                if (sender.isLocked()) return@anyExecutor
                val team = sender.findTeam(args[0] as String) ?: return@anyExecutor
                TeamManager.deleteTeam(team)
                broadcast(prefix, "command.team.deleted", listOf(team.tag()))
            }
        }
    }

    literalArgument("kick") {
        withPermission(ADMIN_PERMISSION)
        stringArgument("player") {
            replaceSuggestions(ArgumentSuggestions.stringCollection { TeamManager.getTeams().flatMap { t -> t.members.mapNotNull { Bukkit.getOfflinePlayer(it).name } } })
            anyExecutor { sender, args ->
                if (sender.isLocked()) return@anyExecutor
                val name = args[0] as String
                val target = TeamManager.getTeams().flatMap { it.members }.firstOrNull { Bukkit.getOfflinePlayer(it).name.equals(name, true) }
                val team = target?.let { TeamManager.leaveTeam(it) } ?: return@anyExecutor sender.fail("command.team.notInTeam", name)
                broadcast(prefix, "command.team.kicked", listOf(name, team.tag()))
            }
        }
    }
}

private fun CommandSender.fail(key: String, input: String? = null) {
    sendMessage(prefix + msg(key, listOfNotNull(input)))
    if (this is Player) soundError()
}

private fun CommandSender.isLocked(): Boolean {
    if (!TeamManager.locked) return false
    fail("command.team.locked")
    return true
}

private fun CommandSender.findTeam(name: String): ChallengeTeam? {
    return TeamManager.getTeam(name) ?: run {
        fail("command.team.unknown", name)
        null
    }
}
