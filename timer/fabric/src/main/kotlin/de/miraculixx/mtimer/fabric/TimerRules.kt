package de.miraculixx.mtimer.fabric

import de.miraculixx.mcommons.serializer.miniMessage
import de.miraculixx.mtimer.data.Punishment
import de.miraculixx.mutils.fabric.event.*
import de.miraculixx.mutils.fabric.network.CoreNetwork
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.minecraft.core.BlockPos
import net.minecraft.core.GlobalPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.players.UserBanListEntry
import net.minecraft.tags.DamageTypeTags
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.Mob
import net.minecraft.world.item.Items
import net.minecraft.world.level.GameType
import java.util.*

/**
 * Rules and goals of the global timer. While it runs: goals, death rules and spectators for new players.
 * While it is paused with "freeze world": the game stands still (like `/tick freeze`) and players can not change the world
 */
class TimerRules(private val session: TimerSession) {
    private val events = session.scope.events
    private val server = session.server
    private val rules get() = TimerConfig.rules
    private val goals get() = TimerConfig.goals

    /** Players who played when the timer started. Only others become spectators when they join */
    private val players = HashSet<UUID>()
    private val deaths = HashMap<UUID, GlobalPos>()
    /** Food of each player when the world froze, hunger stands still too */
    private val food = HashMap<UUID, Pair<Int, Float>>()
    /** Only unfreeze the game if the timer froze it, not after `/tick freeze` */
    private var froze = false

    private val running = listOf(
        events.listen<EntityDiedEvent>(false) { died(it) },
        events.listen<PlayerJoinEvent>(false) { join(it.player) },
        events.listen<PlayerQuitEvent>(false) { quit() },
    )

    private val frozen = listOf(
        events.listen<EntityDamageEvent>(false) { if (!it.source.`is`(DamageTypeTags.BYPASSES_INVULNERABILITY)) it.cancelled = true },
        events.listen<BlockBreakEvent>(false) { it.cancelled = it.player.blocked() },
        events.listen<BlockPlaceEvent>(false) { it.cancelled = it.player.blocked() },
        events.listen<PlayerUseBlockEvent>(false) { it.cancelled = it.player.blocked() },
        events.listen<PlayerUseItemEvent>(false) { it.cancelled = it.player.blocked() },
        events.listen<PlayerUseEntityEvent>(false) { it.cancelled = it.player.blocked() },
        events.listen<PlayerAttackBlockEvent>(false) { it.cancelled = it.player.blocked() },
        events.listen<PlayerAttackEntityEvent>(false) { it.cancelled = it.player.blocked() },
        events.listen<EntitySpawnEvent>(false) { if (it.entity is Mob) it.cancelled = true },
        events.listen<PlayerMoveEvent>(false) { event ->
            if (!event.player.isAdmin && BlockPos.containing(event.from) != BlockPos.containing(event.to)) event.cancelled = true
        },
    )

    // Also after the death stopped the timer
    private val respawn = events.listen<PlayerRespawnEvent> { respawn(it) }

    private val hunger = session.scope.tasks.run(period = 1, active = { froze }) {
        server.playerList.players.forEach { player ->
            val (level, saturation) = food.getOrPut(player.uuid) { player.foodData.foodLevel to player.foodData.saturationLevel }
            player.foodData.foodLevel = level
            player.foodData.setSaturation(saturation)
        }
    }

    private fun ServerPlayer.blocked() = gameMode() == GameType.SURVIVAL || gameMode() == GameType.ADVENTURE

    /** Called when the global timer starts or stops and when the rules change */
    fun update() {
        val run = session.global.running
        running.forEach { if (run) it.register() else it.unregister() }
        if (run) {
            players.clear()
            server.playerList.players.forEach { players += it.uuid }
        }
        freeze(!run && rules.freezeWorld)
    }

    private fun freeze(on: Boolean) {
        frozen.forEach { if (on) it.register() else it.unregister() }
        val ticks = server.tickRateManager()
        if (on && !froze) {
            froze = !ticks.isFrozen
            if (froze) ticks.setFrozen(true)
            food.clear()
        } else if (!on && froze) {
            froze = false
            ticks.setFrozen(false)
        }
    }

    fun close() {
        freeze(false)
        running.forEach { it.unregister() }
        respawn.unregister()
        hunger.cancel()
    }

    private fun join(player: ServerPlayer) {
        if (!rules.specOnJoin || player.uuid in players) return
        player.setGameMode(GameType.SPECTATOR)
    }

    private fun quit() {
        if (!goals.emptyServer || server.playerList.players.size > 1) return
        if (session.pause(session.global)) logger.info("Paused the timer, the last player left")
    }

    private fun died(event: EntityDiedEvent) {
        val entity = event.entity
        if (entity is ServerPlayer) return playerDied(entity)
        val (goal, item) = when (entity.type) {
            EntityTypes.ENDER_DRAGON -> goals.enderDragon to Items.DRAGON_HEAD
            EntityTypes.WITHER -> goals.wither to Items.NETHER_STAR
            EntityTypes.ELDER_GUARDIAN -> goals.elderGuardian to Items.HEART_OF_THE_SEA
            EntityTypes.WARDEN -> goals.warden to Items.ECHO_SHARD
            else -> return
        }
        if (goal) finish(TimerResult(true, entity.name.string, "", item = BuiltInRegistries.ITEM.getKey(item).toString()))
    }

    private fun playerDied(player: ServerPlayer) {
        if (!session.deathsCount) return
        val pos = GlobalPos(player.level().dimension(), player.blockPosition())
        if (rules.specOnDeath) deaths[player.uuid] = pos
        if (goals.playerDeath) {
            val death = DeathSpot(pos.dimension().identifier().toString(), pos.pos().x, pos.pos().y, pos.pos().z)
            finish(TimerResult(false, player.plainTextName, "", face = player.uuid.toString(), death = death.takeIf { rules.announceLocation }))
        }
        val punish = rules.punishmentSetting
        if (!punish.active) return
        val reason = text(player.language, "event.kick", player.plainTextName).native()
        if (punish.type == Punishment.BAN) {
            server.playerList.bans.add(UserBanListEntry(player.nameAndId(), null, "MTimer", null, TimerTexts.string(player.language, "event.gameOver")))
        }
        // The game is still handling the death, so the player leaves one tick later
        session.scope.tasks.run(1) { player.connection.disconnect(reason) }
    }

    private fun respawn(event: PlayerRespawnEvent) {
        if (event.alive) return
        val pos = deaths.remove(event.player.uuid) ?: return
        val level = server.getLevel(pos.dimension()) ?: return
        event.player.setGameMode(GameType.SPECTATOR)
        event.player.teleportTo(level, pos.pos().x + 0.5, pos.pos().y.toDouble(), pos.pos().z + 0.5, emptySet(), event.player.yRot, event.player.xRot, true)
    }

    /** Stops the timer and tells everyone the result. Players with the mod get it on screen and with sprites in chat */
    private fun finish(base: TimerResult) {
        val timer = session.global
        if (!session.pause(timer) || !rules.announce) return
        val result = base.copy(time = timer.simple(), seed = server.overworld().seed.toString().takeIf { rules.announceSeed })
        server.playerList.players.forEach { player ->
            if (CoreNetwork.hasMod(player)) CoreNetwork.send(player, TimerChannels.RESULT, result)
            else player.sendSystemMessage(chat(player.language, result).native())
        }
    }

    /** The chat message for players without the mod */
    private fun chat(language: String, result: TimerResult): Component {
        val head = text(language, if (result.success) "event.endSuccess" else "event.gameOver")
            .color(if (result.success) NamedTextColor.GREEN else NamedTextColor.RED)
        var message: Component = Component.empty().append(DASH).append(Component.newline())
        // Every part is a child of the empty root, so no style of the dashes or the head leaks into the lines
        message += head
        message += if (result.success) line(language, result.subject) else Component.text(": ${result.subject}", NamedTextColor.RED)
        result.death?.let { death ->
            message += line(language, "${death.x} ${death.y} ${death.z}", "event.location")
                .hoverEvent(HoverEvent.showText(Component.text("${TimerTexts.string(language, "event.world")}: ${death.world}")))
            message += Component.text("\n≫ ", GRAY).append(text(language, "event.backPrompt").clickEvent(ClickEvent.runCommand(death.command)))
        }
        result.seed?.let { seed ->
            message += line(language, seed, "Seed: ").clickEvent(ClickEvent.copyToClipboard(seed))
                .hoverEvent(HoverEvent.showText(text(language, "event.clickToCopy", seed)))
        }
        message += line(language, result.time, "event.playtime")
        return message.append(Component.newline()).append(DASH)
    }

    /** A line like `≫ Seed: 1234`, [label] is a key or a plain text */
    private fun line(language: String, value: String, label: String? = null): Component {
        val name = label?.let { if (TimerTexts.has(it)) TimerTexts.string(language, it) else it } ?: ""
        return Component.text("\n≫ ", GRAY).append(Component.text(name, GOLD)).append(Component.text(value, YELLOW))
    }

    private operator fun Component.plus(other: Component) = append(other)

    private companion object {
        val GRAY = NamedTextColor.DARK_GRAY
        val GOLD = NamedTextColor.GOLD
        val YELLOW = NamedTextColor.YELLOW
        val DASH: Component = miniMessage.deserialize("<dark_aqua><st>                                        </st>")
    }
}
