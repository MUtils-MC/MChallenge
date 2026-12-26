package de.miraculixx.mchallenge.fabric.command

import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import de.miraculixx.challenge.api.modules.challenges.ChallengeStatus
import de.miraculixx.mbridge.MUtilsBridge
import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenges
import de.miraculixx.mchallenge.fabric.network.openMenu
import de.miraculixx.mchallenge.fabric.network.sendMenuUpdate
import de.miraculixx.mchallenge.fabric.utils.*
import de.miraculixx.mchallenge.modules.challenges.*
import de.miraculixx.mchallenge.utils.config.ConfigManager
import de.miraculixx.mcommons.serializer.miniMessage
import de.miraculixx.mcommons.text.*
import de.miraculixx.mutils.fabric.AdminCheck
import de.miraculixx.mutils.fabric.network.CoreNetwork
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.kyori.adventure.text.format.NamedTextColor
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.arguments.BooleanArgument
import net.minecraft.commands.arguments.StringArgument
import net.minecraft.commands.suggestions.SuggestionContext
import net.minecraft.commands.suggestions.SuggestionProviders
import net.minecraft.server.level.ServerPlayer
import java.util.*

typealias Source = CommandSourceStack
typealias Ctx = CommandContext<CommandSourceStack>
typealias SuggestCtx = CommandContext<out SuggestionContext>

internal fun registerCommands() = CommandRegistrationCallback.EVENT.register { dispatcher, _, _ ->
    listOf("challenge", "ch").forEach { dispatcher.register(challengeCommand(it)) }
}

internal fun literal(name: String, admin: Boolean = false, setup: LiteralArgumentBuilder<Source>.() -> Unit): LiteralArgumentBuilder<Source> =
    Commands.literal(name).apply {
        if (admin) requires(Commands.hasPermission(AdminCheck))
        setup()
    }

internal fun text(name: String, greedy: Boolean = false, suggest: ((SuggestCtx) -> Iterable<String>)? = null) =
    Commands.argument(name, if (greedy) StringArgument.greedyString() else StringArgument.word()).apply {
        suggest?.let { suggests(SuggestionProviders.serverOnly { _, ctx, builder -> SuggestionContext.suggest(it(ctx), builder) }) }
    }

internal fun <T : ArgumentBuilder<Source, T>> T.run(action: Ctx.(ChallengeSession) -> Unit): T = executes { ctx ->
    ChallengeSession.of(ctx.source.server)?.let { ctx.action(it) }
    1
}

internal fun CommandContext<*>.arg(name: String): String = StringArgument.getString(this, name)
internal fun Ctx.player(): ServerPlayer = source.playerOrException

internal fun startChallenges(source: Source, session: ChallengeSession) {
    if (session.status == ChallengeStatus.RUNNING) return source.send("command.challenge.alreadyOn")
    val (started, errors) = capture(source.player) {
        val missing = session.playersWithoutMod()
        if (missing.isNotEmpty()) source.server.broadcast("fabric.mod.missing", missing.joinToString(", ") { it.plainTextName })
        missing.isEmpty() && session.start()
    }
    val (_, failed) = capture(source.player) { if (!started && errors.isEmpty()) source.send("command.challenge.failed") }
    session.startErrors = (errors + failed).map { miniMessage.serialize(it) }
    if (started) source.server.broadcast("command.challenge.start", source.textName)
    sendMenuUpdate(session)
}

internal fun stopChallenges(source: Source, session: ChallengeSession) =
    if (session.stop()) source.server.broadcast("command.challenge.stop", source.textName) else source.send("command.challenge.alreadyOff")

internal fun pauseChallenges(source: Source, session: ChallengeSession) =
    if (session.pause()) source.server.broadcast("command.challenge.pause", source.textName) else source.send("command.challenge.alreadyOff")

internal fun resumeChallenges(source: Source, session: ChallengeSession) =
    if (session.resume()) source.server.broadcast("command.challenge.continue", source.textName) else source.send("command.challenge.alreadyOff")

private fun challengeCommand(name: String) = literal(name) {
    run { session ->
        val player = source.player
        when {
            !source.isAdmin -> source.send("command.noPermission")
            player != null && CoreNetwork.hasMod(player) -> openMenu(session, player)
            else -> source.send("fabric.command.help", name)
        }
    }
    then(literal("help") { run { CommandHelp.show(source) } })
    then(teamCommand())
    then(literal("start", true) { run { startChallenges(source, it) } })
    then(literal("stop", true) { run { stopChallenges(source, it) } })
    then(literal("pause", true) { run { pauseChallenges(source, it) } })
    then(literal("resume", true) { run { resumeChallenges(source, it) } })

    then(literal("manage", true) {
        then(literal("list") {
            run { session ->
                FabricChallenges.available.forEach { ch ->
                    val color = if (session.data(ch).active) NamedTextColor.GREEN else NamedTextColor.GRAY
                    source.send(cmp(ch.name, color) + cmp(" - ") + source.locale.msg("items.ch.${ch.name}.n"))
                }
            }
        })
        then(literal("enable") { then(challenge().run { session -> toggle(session, true) }) })
        then(literal("disable") { then(challenge().run { session -> toggle(session, false) }) })
        then(literal("reset") { then(challenge().run { session -> reset(session) }) })
        then(literal("set") {
            then(challenge().then(text("setting") { ctx -> ctx.values().keys }.then(text("value", true) { ctx ->
                listOfNotNull(ctx.values()[ctx.arg("setting")]?.asText())
            }.run { session ->
                val challenge = findChallenge() ?: return@run
                val key = arg("setting")
                val setting = session.data(challenge).settings.flatten()[key]
                if (setting == null) return@run source.send("command.noRule")
                if (!setting.setText(arg("value"))) return@run source.send("fabric.command.invalidValue", arg("value").noTags())
                source.send("command.updateRule", "${challenge.name}.$key", setting.asText())
                sendMenuUpdate(session)
            })))
        })
    })

    then(literal("login", true) { run { it.login.request(player()) } })
    then(literal("logout", true) {
        run {
            it.login.logout()
            source.send("fabric.login.logout")
        }
    })
    then(literal("settings", true) {
        then(literal("debug") {
            then(Commands.argument("active", BooleanArgument.bool()).run {
                val active = BooleanArgument.getBool(this, "active")
                MUtilsBridge.debug = active
                ConfigManager.settings.debug = active
                source.send("command.debug", active.toString())
            })
        })
        then(literal("vanillaSpectators") {
            then(Commands.argument("active", BooleanArgument.bool()).run {
                val active = BooleanArgument.getBool(this, "active")
                ConfigManager.settings.vanillaSpectators = active
                source.send("command.updateRule", "vanillaSpectators", active.toString())
            })
        })
        then(literal("language") {
            then(text("lang") { ConfigManager.localization.getLoadedKeys().map { it.toString() } }.run {
                val key = arg("lang")
                val locale = Locale.forLanguageTag(key)
                if (ConfigManager.localization.setLanguage(locale)) {
                    ConfigManager.settings.language = locale
                    source.send("command.lang.success", key)
                } else source.send("command.lang.fail", key)
            })
        })
        then(literal("resetConfig") { then(challenge().run { session -> reset(session) }) })
    })
}

private fun challenge() = text("challenge") { FabricChallenges.available.map { it.name } }

private fun SuggestCtx.values() = source.server()?.let { ChallengeSession.of(it) }?.let { s -> FabricChallenges.find(arg("challenge"))?.let { s.data(it).settings.flatten() } } ?: emptyMap()

private fun Ctx.findChallenge() = FabricChallenges.find(arg("challenge")) ?: run {
    source.send("fabric.command.unknown", arg("challenge"))
    null
}

private fun Ctx.toggle(session: ChallengeSession, active: Boolean) {
    val challenge = findChallenge() ?: return
    session.data(challenge).active = active
    source.send("command.updateRule", challenge.name, source.locale.msgString(if (active) "common.boolTrue" else "common.boolFalse"))
    sendMenuUpdate(session)
}

private fun Ctx.reset(session: ChallengeSession) {
    val challenge = findChallenge() ?: return
    session.reset(challenge)
    source.send("fabric.command.reset", challenge.name)
    sendMenuUpdate(session)
}

internal fun String.noTags() = replace("<", "").replace(">", "")
