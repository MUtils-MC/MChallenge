package de.miraculixx.mtimer.fabric

import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import de.miraculixx.mtimer.data.TimerDisplaySlot
import de.miraculixx.mtimer.data.TimerFormat
import de.miraculixx.mutils.fabric.AdminCheck
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.arguments.BooleanArgument
import net.minecraft.commands.arguments.StringArgument
import net.minecraft.commands.suggestions.SuggestionContext
import net.minecraft.commands.suggestions.SuggestionProviders
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private typealias Source = CommandSourceStack
private typealias Ctx = CommandContext<CommandSourceStack>

internal fun registerCommands() = CommandRegistrationCallback.EVENT.register { dispatcher, _, _ ->
    dispatcher.register(timerCommand("timer", false))
    dispatcher.register(timerCommand("ptimer", true))
}

/** Starts a timer and tells everyone who sees it. A countdown needs time left */
fun startTimer(session: TimerSession, timer: FabricTimer, source: Source) {
    if (!timer.countUp && timer.time == Duration.ZERO) return source.send("fabric.noTime")
    if (!session.start(timer)) return source.send("command.alreadyOn")
    if (timer.personal) source.send("command.resume", source.textName) else session.server.broadcast("command.resume", source.textName)
}

fun pauseTimer(session: TimerSession, timer: FabricTimer, source: Source) {
    if (!session.pause(timer)) return source.send("command.alreadyOff")
    if (timer.personal) source.send("command.pause", source.textName) else session.server.broadcast("command.pause", source.textName)
}

/** Accepts `90` (seconds), `1:30`, `1:30:00`, `1h 30m`, `5m3s` and negative values for adding */
fun parseTime(input: String): Duration? {
    val text = input.trim().lowercase()
    val negative = text.startsWith("-")
    val body = text.removePrefix("-").trim()
    val parsed = body.toLongOrNull()?.seconds
        ?: body.takeIf { ':' in it }?.split(':')?.map { it.toLongOrNull() ?: return null }?.let { parts ->
            if (parts.size > 3) return null
            parts.reversed().foldIndexed(Duration.ZERO) { i, all, part -> all + listOf(1.seconds, 1.minutes, 1.hours)[i] * part.toDouble() }
        }
        ?: runCatching { Duration.parse(body.replace(Regex("(?<=[a-z])(?=\\d)"), " ")) }.getOrNull()
        ?: return null
    return if (negative) -parsed else parsed
}

private fun literal(name: String, setup: LiteralArgumentBuilder<Source>.() -> Unit): LiteralArgumentBuilder<Source> = Commands.literal(name).apply(setup)

private fun word(name: String, suggest: (CommandContext<*>) -> Iterable<String>) = Commands.argument(name, StringArgument.word()).suggests(suggest)

private fun <T> RequiredArgumentBuilder<Source, T>.suggests(suggest: (CommandContext<*>) -> Iterable<String>) =
    suggests(SuggestionProviders.serverOnly { _, ctx, builder -> SuggestionContext.suggest(suggest(ctx), builder) })

private fun CommandContext<*>.arg(name: String): String = StringArgument.getString(this, name)

private fun <T : ArgumentBuilder<Source, T>> T.run(personal: Boolean, action: Ctx.(TimerSession, FabricTimer) -> Unit): T = executes { ctx ->
    val session = TimerSession.of(ctx.source.server) ?: return@executes 0
    val timer = if (personal) session.personal(ctx.source.playerOrException.uuid) else session.global
    ctx.action(session, timer)
    1
}

private fun timerCommand(name: String, personal: Boolean) = literal(name) {
    // The personal timer is for everyone, the global one only for admins
    if (!personal) requires(Commands.hasPermission(AdminCheck))
    run(personal) { _, _ ->
        val player = source.player
        if (player == null || !TimerNetwork.openMenu(player, personal)) source.send(if (personal) "fabric.help.personal" else "fabric.help.global")
    }
    then(literal("start") { run(personal) { session, timer -> startTimer(session, timer, source) } })
    then(literal("resume") { run(personal) { session, timer -> startTimer(session, timer, source) } })
    then(literal("pause") { run(personal) { session, timer -> pauseTimer(session, timer, source) } })
    then(literal("reset") {
        run(personal) { session, timer ->
            session.reset(timer)
            source.send("command.reset")
        }
    })
    then(literal("time") {
        then(literal("get") {}.executes { ctx ->
            val session = TimerSession.of(ctx.source.server) ?: return@executes 0
            val timer = if (personal) session.personal(ctx.source.playerOrException.uuid) else session.global
            ctx.source.send("fabric.time", timer.simple())
            timer.time.inWholeSeconds.toInt()
        })
        listOf("set", "add").forEach { mode ->
            then(literal(mode) {
                then(Commands.argument("time", StringArgument.greedyString()).suggests { listOf("10m", "1h 30m", "1:30:00", "-5m") }.run(personal) { session, timer ->
                    val time = parseTime(arg("time")) ?: return@run source.send("fabric.badTime")
                    session.change(timer) { this.time = if (mode == "add") this.time + time else time }
                    source.send("fabric.time", timer.simple())
                    TimerNetwork.update(session)
                })
            })
        }
    })
    then(literal("visible") {
        then(Commands.argument("visible", BooleanArgument.bool()).run(personal) { session, timer ->
            session.change(timer) { visible = BooleanArgument.getBool(this@run, "visible") }
            source.send(if (timer.visible) "fabric.shown" else "fabric.hidden")
            TimerNetwork.update(session)
        })
    })
    then(literal("direction") {
        then(word("direction") { listOf("up", "down") }.run(personal) { session, timer ->
            val up = when (arg("direction")) {
                "up" -> true
                "down" -> false
                else -> return@run source.send("command.noCommand")
            }
            session.change(timer) { countUp = up }
            source.send(if (up) "fabric.countUp" else "fabric.countDown")
            TimerNetwork.update(session)
        })
    })
    then(literal("design") {
        then(Commands.argument("design", StringArgument.greedyString()).suggests { TimerConfig.designs.values.map { it.name } }.run(personal) { session, timer ->
            val input = arg("design")
            val id = TimerConfig.designs.entries.firstOrNull { it.key.toString() == input || it.value.name.equals(input, true) }?.key
                ?: return@run source.send("fabric.noDesign", input)
            session.change(timer) { designId = id }
            source.send("fabric.design", timer.design.name)
            TimerNetwork.update(session)
        })
    })
    if (personal) return@literal
    then(literal("rule") {
        then(word("rule") { TimerNetwork.ruleKeys }.then(word("value") { ctx ->
            if (ctx.arg("rule") == "punishment") listOf("OFF", "KICK", "BAN") else listOf("true", "false")
        }.run(false) { session, _ ->
            val key = arg("rule")
            TimerConfig.changeRules { TimerNetwork.setRule(this, key, arg("value")) ?: return@run source.send("command.noCommand") }
            session.rules.update()
            source.send("fabric.changed", key, arg("value"))
            TimerNetwork.update(session)
        }))
    })
    then(literal("goal") {
        then(word("goal") { TimerNetwork.goalKeys }.then(Commands.argument("value", BooleanArgument.bool()).run(false) { session, _ ->
            val key = arg("goal")
            val value = BooleanArgument.getBool(this, "value")
            TimerConfig.changeGoals { TimerNetwork.setGoal(this, key, value) ?: return@run source.send("command.noCommand") }
            source.send("fabric.changed", key, value.toString())
            TimerNetwork.update(session)
        }))
    })
    then(literal("display") {
        then(word("slot") { TimerDisplaySlot.entries.map { it.name.lowercase() } }.run(false) { session, _ ->
            val slot = TimerDisplaySlot.entries.firstOrNull { it.name.equals(arg("slot"), true) } ?: return@run source.send("command.noCommand")
            TimerConfig.changeSettings { displaySlot = slot }
            source.send("fabric.changed", "display", slot.name.lowercase())
            TimerNetwork.update(session)
        })
    })
    then(literal("config") {
        then(literal("reload") {
            run(false) { session, _ ->
                TimerConfig.load()
                session.rules.update()
                source.send("fabric.reloaded")
                TimerNetwork.update(session)
            }
        })
    })
}

/** Plain time for chat and tests */
fun Duration.simple() = TimerFormat.simple(this)
