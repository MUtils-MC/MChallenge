package de.miraculixx.mchallenge.fabric.utility

import de.miraculixx.mchallenge.fabric.command.*
import de.miraculixx.mchallenge.fabric.utils.*
import de.miraculixx.mchallenge.utils.config.configFolder
import de.miraculixx.mchallenge.utils.config.loadConfig
import de.miraculixx.mchallenge.utils.config.saveConfig
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mcommons.text.msgString
import de.miraculixx.mutils.fabric.AdminCheck
import kotlinx.serialization.Serializable
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.minecraft.commands.Commands
import net.minecraft.commands.arguments.BooleanArgument
import net.minecraft.commands.arguments.EntityArgument
import net.minecraft.commands.arguments.IntegerArgument
import net.minecraft.commands.suggestions.SuggestionContext
import net.minecraft.commands.suggestions.SuggestionProviders
import net.minecraft.core.GlobalPos
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ResolvableProfile
import net.minecraft.world.level.gamerules.GameRules
import net.minecraft.world.scores.DisplaySlot
import net.minecraft.world.scores.criteria.ObjectiveCriteria
import java.io.File

internal fun registerUtilityCommands() = CommandRegistrationCallback.EVENT.register { dispatcher, _, _ ->
    dispatcher.register(healCommand())
    dispatcher.register(hideCommand("hide", true))
    dispatcher.register(hideCommand("show", false))
    dispatcher.register(invseeCommand())
    dispatcher.register(ruleCommand())
    dispatcher.register(WorldReset.command())
    listOf("backpack", "bp").forEach { dispatcher.register(backpackCommand(it)) }
    listOf("position", "pos", "location", "loc").forEach { dispatcher.register(positionCommand(it)) }
}

private const val PLAYER = "player"
private fun playerArg() = Commands.argument(PLAYER, EntityArgument.player())
private fun playersArg() = Commands.argument(PLAYER, EntityArgument.players())
private fun boolArg(name: String) = Commands.argument(name, BooleanArgument.bool())
private fun Ctx.target(): ServerPlayer = EntityArgument.getPlayer(this, PLAYER)
private fun Ctx.targets(): Collection<ServerPlayer> = EntityArgument.getPlayers(this, PLAYER)
private fun Ctx.bool(name: String) = BooleanArgument.getBool(this, name)

// Heal
private fun healCommand() = literal("heal", true) {
    run {
        player().heal()
        source.send("command.heal.single")
    }
    then(playersArg().run { healAll(false) }.then(boolArg("attribute").run { healAll(bool("attribute")) }))
}

private fun Ctx.healAll(attributes: Boolean) {
    val targets = targets()
    targets.forEach {
        if (attributes) it.resetAttributes()
        it.heal()
    }
    source.send("command.heal.multiple", targets.size.toString())
}

private fun ServerPlayer.heal() {
    if (!isAlive) return
    health = maxHealth
    foodData.foodLevel = 20
    foodData.setSaturation(20f)
}

private fun ServerPlayer.resetAttributes() {
    abilities.flying = false
    abilities.flyingSpeed = 0.05f
    onUpdateAbilities()
    isNoGravity = false
    setGlowingTag(false)
    removeAllEffects()
    getAttribute(Attributes.MAX_HEALTH)?.baseValue = 20.0
    getAttribute(Attributes.MOVEMENT_SPEED)?.baseValue = 0.1
}

// Hide and show
private fun hideCommand(name: String, hide: Boolean) = literal(name, true) {
    run { session ->
        session.scope.visibility.setHidden(player(), hide)
        source.send("command.hide.$name")
    }
    then(playersArg().run { session ->
        val targets = targets()
        targets.forEach { session.scope.visibility.setHidden(it, hide) }
        source.send("command.hide.${name}Multiple", targets.size.toString())
    })
}

// Invsee
private fun invseeCommand() = literal("invsee", true) {
    then(playerArg().run {
        val player = player()
        val target = target()
        if (player === target) return@run source.send("fabric.invsee.self")
        // Main inventory, hotbar, helmet to boots, offhand
        val slots = (9..35) + (0..8) + (39 downTo 36) + 40
        val view = ViewContainer(target.inventory, 5 * 9, slots.withIndex().associate { it.index to it.value }, { !target.isRemoved })
        player.open(view, target.displayName ?: target.name)
    })
}

// Backpack
@Serializable
private data class BackpackSettings(var global: Boolean = true, var size: Int = 2)

private val backpackFile get() = File(configFolder, "data/backpack.json")
private val MinecraftServer.backpacks get() = dataStorage.computeIfAbsent(Backpacks.TYPE)

private fun backpackCommand(name: String) = literal(name) {
    run { player().let { openBackpack(it, it) } }
    then(literal("setup", true) {
        then(literal("global") {
            then(boolArg("global").run {
                val global = bool("global")
                backpackFile.saveConfig(backpackFile.loadConfig(BackpackSettings()).copy(global = global))
                source.send("command.backpack.setGlobal", source.locale.msgString(if (global) "common.boolTrue" else "common.boolFalse"))
            })
        })
        then(literal("size") {
            then(Commands.argument("size", IntegerArgument.integer(1, 5)).run {
                val size = IntegerArgument.getInteger(this, "size")
                backpackFile.saveConfig(backpackFile.loadConfig(BackpackSettings()).copy(size = size))
                source.send("command.backpack.setSize", size.toString())
            })
        })
        then(literal("reset") {
            run {
                source.server.backpacks.clear()
                source.send("command.backpack.reset")
            }
        })
    })
    then(playerArg().requires(Commands.hasPermission(AdminCheck)).run { openBackpack(player(), target()) })
}

private fun openBackpack(player: ServerPlayer, owner: ServerPlayer) {
    val settings = backpackFile.loadConfig(BackpackSettings())
    val title = if (settings.global) player.locale.msg("fabric.backpack.global").native()
    else player.locale.msg("fabric.backpack.owner", listOf(owner.plainTextName)).native()
    val header = if (settings.global) ItemStack(Items.ENDER_CHEST)
    else ItemStack(Items.PLAYER_HEAD).apply { set(DataComponents.PROFILE, ResolvableProfile.createResolved(owner.gameProfile)) }
    header.set(DataComponents.CUSTOM_NAME, title)

    val items = settings.size.coerceIn(1, 5) * 9
    val container = player.level().server.backpacks[if (settings.global) "global" else owner.stringUUID]
    val view = ViewContainer(container, items + 9, (0 until items).associateBy { it + 9 }) { if (it == 4) header else filler() }
    player.open(view, title)
}

// Position
private val MinecraftServer.positions get() = dataStorage.computeIfAbsent(Positions.TYPE)
private fun GlobalPos.text() = pos.let { "${it.x} ${it.y} ${it.z} (${dimension.identifier().path})" }

private fun positionArg() = text("name").suggests(SuggestionProviders.serverOnly { server, _, builder ->
    val positions = server.positions.all
    SuggestionContext.suggest(positions.keys, builder, { it }, { Component.literal(positions.getValue(it).text()) })
})

private fun positionCommand(name: String) = literal(name) {
    then(literal("get") {
        then(positionArg().run {
            val key = arg("name")
            source.send("command.position.get", key, source.server.positions.all[key]?.text() ?: "Unknown")
        })
    })
    then(literal("new") {
        then(text("name").run {
            val player = player()
            val pos = GlobalPos.of(player.level().dimension(), player.blockPosition())
            source.server.positions[arg("name")] = pos
            source.send("command.position.new", arg("name"), pos.text())
        })
    })
    then(literal("remove") {
        then(positionArg().run {
            source.server.positions.remove(arg("name"))
            source.send("command.position.remove", arg("name"))
        })
    })
    then(literal("reset", true) {
        run {
            source.server.positions.clear()
            source.send("command.position.reset")
        }
    })
}

// Rule
private const val HEARTS = "mutils-hearts-in-tab"

private val rules = mapOf<String, (MinecraftServer, Boolean) -> Unit>(
    "hearts_in_tab" to { server, active ->
        val scoreboard = server.scoreboard
        val objective = scoreboard.getObjective(HEARTS)
            ?: scoreboard.addObjective(HEARTS, ObjectiveCriteria.HEALTH, Component.literal("HP"), ObjectiveCriteria.RenderType.HEARTS, true, null)
        scoreboard.setDisplayObjective(DisplaySlot.LIST, objective.takeIf { active })
    },
    "pvp" to { server, active -> server.gameRules.set(GameRules.PVP, active, server) }
)

private fun ruleCommand() = literal("rule", true) {
    then(text("rule") { rules.keys }.then(boolArg("active").run {
        val rule = rules[arg("rule").lowercase()] ?: return@run source.send("command.noRule")
        rule(source.server, bool("active"))
        source.send("command.updateRule", arg("rule"), bool("active").toString())
    }))
}
