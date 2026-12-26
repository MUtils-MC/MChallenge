package de.miraculixx.mchallenge.fabric.command

import com.mojang.brigadier.tree.CommandNode
import de.miraculixx.challenge.api.utils.Icon
import de.miraculixx.mchallenge.fabric.network.ChallengeChannels
import de.miraculixx.mchallenge.fabric.utils.isAdmin
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.send
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mcommons.text.*
import de.miraculixx.mutils.fabric.network.CoreNetwork
import de.miraculixx.mutils.fabric.root
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.minecraft.commands.ParseContext

enum class HelpGroup(val icon: String) {
    CHALLENGE("minecraft:command_block"), TEAM("minecraft:white_banner"), UTILITY("minecraft:chest"), MODS("minecraft:target")
}

/**
 * One command of the help. [usage] is written without the slash: literals, `a|b` for choices, `<arg>` and `[optional]`.
 * Texts are `fabric.help.cmd.<key>.n` (short) and, with [details], the lines of `.l`
 */
class HelpEntry(val group: HelpGroup, val usage: String, val key: String, val icon: Icon, val details: Boolean = false, val admin: Boolean = false) {
    private val tokens = usage.split(' ')
    private val literals = tokens.takeWhile { !it.startsWith('<') && !it.startsWith('[') && '|' !in it }

    /** Literals to reach the command, a choice lists all its options */
    private val path = tokens.takeWhile { !it.startsWith('<') && !it.startsWith('[') }.map { it.split('|') }

    /** What a click writes into the chat: the fixed start, with a space when more follows */
    val suggestion = "/" + literals.joinToString(" ") + if (literals.size < tokens.size) " " else ""

    fun isArgument(token: String) = token.startsWith('<') || token.startsWith('[')

    /** True when the command tree that [root] belongs to reaches the command, for a choice one option is enough. [source] null skips the permission checks */
    fun <S> availableIn(root: CommandNode<S>, source: S?): Boolean {
        var nodes = listOf(root)
        for (options in path) {
            nodes = nodes.flatMap { node -> options.mapNotNull { node.getChild(it) } }.filter { source == null || it.canUse(source) }
            if (nodes.isEmpty()) return false
        }
        return true
    }
}

object CommandHelp {
    private fun item(id: String) = Icon("minecraft:$id")
    private val c = HelpGroup.CHALLENGE
    private val t = HelpGroup.TEAM
    private val u = HelpGroup.UTILITY
    private val m = HelpGroup.MODS

    val entries = listOf(
        HelpEntry(c, "challenge", "menu", item("command_block"), admin = true),
        HelpEntry(c, "challenge start|stop|pause|resume", "status", item("clock"), true),
        HelpEntry(c, "challenge manage list", "list", item("writable_book")),
        HelpEntry(c, "challenge manage enable|disable <challenge>", "toggle", item("lever")),
        HelpEntry(c, "challenge manage set <challenge> <setting> <value>", "set", item("comparator"), true),
        HelpEntry(c, "challenge manage reset <challenge>", "reset", item("water_bucket")),
        HelpEntry(c, "challenge login|logout", "login", item("name_tag"), true),
        HelpEntry(c, "challenge settings <setting> <value>", "settings", item("redstone_torch")),
        HelpEntry(t, "challenge team list", "teamList", item("writable_book")),
        HelpEntry(t, "challenge team create <name>", "teamCreate", item("white_banner")),
        HelpEntry(t, "challenge team join <team>", "teamJoin", item("oak_door")),
        HelpEntry(t, "challenge team leave", "teamLeave", item("iron_door")),
        HelpEntry(t, "challenge team color <team> <color>", "teamColor", item("red_dye"), true),
        HelpEntry(t, "challenge team delete <team>", "teamDelete", item("barrier")),
        HelpEntry(t, "challenge team kick <player>", "teamKick", item("leather_boots")),
        HelpEntry(u, "heal [<players>] [<attributes>]", "heal", item("golden_apple"), true),
        HelpEntry(u, "hide [<players>]", "hide", item("glass")),
        HelpEntry(u, "show [<players>]", "show", item("lantern")),
        HelpEntry(u, "invsee <player>", "invsee", item("spyglass")),
        HelpEntry(u, "backpack [<player>]", "backpack", item("ender_chest"), true),
        HelpEntry(u, "backpack setup global|size|reset [<value>]", "backpackSetup", item("chest"), true),
        HelpEntry(u, "position new|get|remove <name>", "position", item("compass"), true),
        HelpEntry(u, "position reset", "positionReset", item("recovery_compass")),
        HelpEntry(u, "rule <rule> <true|false>", "rule", item("knowledge_book"), true),
        HelpEntry(u, "reset [<seed>|recreate]", "worldReset", item("grass_block"), true),
        HelpEntry(m, "itemhunt skip|reset", "itemHunt", Challenges.ITEM_HUNT.icon, true),
        HelpEntry(m, "mobhunt skip|reset", "mobHunt", Challenges.MOB_HUNT.icon, true),
        HelpEntry(m, "deathhunt skip|reset", "deathHunt", Challenges.DEATH_HUNT.icon, true),
        HelpEntry(m, "rivalscollect joker|score|leaderboard", "rivals", Challenges.RIVALS_COLLECT.icon, true),
        HelpEntry(m, "blockasync show-all", "blockAsync", Challenges.BLOCK_ASYNC.icon),
    )

    /** Opens the help screen for players with the mod, the others get the list in the chat */
    internal fun show(source: Source) {
        val player = source.player
        if (player != null && CoreNetwork.hasMod(player)) return CoreNetwork.send(player, ChallengeChannels.HELP, source.isAdmin)
        val root = source.server.commands.parseBox().root
        val context = ParseContext.of(source)
        val locale = source.locale
        source.send("fabric.help.chat")
        entries.filter { (!it.admin || source.isAdmin) && it.availableIn(root, context) }.forEach { entry ->
            val short = locale.msg("fabric.help.cmd.${entry.key}.n")
            val hover = if (entry.details) locale.msgList("fabric.help.cmd.${entry.key}.l", inline = "").fold(short) { all, line -> all + Component.newline() + line }
            else short
            source.send((cmp("/${entry.usage}", NamedTextColor.BLUE) + cmp(" - ") + short)
                .hoverEvent(HoverEvent.showText(hover)).clickEvent(ClickEvent.suggestCommand(entry.suggestion)))
        }
    }
}
