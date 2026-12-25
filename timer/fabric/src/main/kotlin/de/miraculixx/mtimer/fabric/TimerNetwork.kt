package de.miraculixx.mtimer.fabric

import de.miraculixx.mcommons.serializer.jsonPretty
import de.miraculixx.mtimer.data.*
import de.miraculixx.mutils.fabric.network.Channel
import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.server.level.ServerPlayer
import java.util.*
import kotlin.time.Duration.Companion.milliseconds

/** What the HUD of a player with the mod shows. [time] in ms, the client counts on by itself while [running]. With [synced] the challenge plays the ticks */
@Serializable
data class TimerHudState(
    val visible: Boolean, val running: Boolean = false, val countUp: Boolean = true, val time: Long = 0, val design: TimerDesign? = null,
    val personal: Boolean = false, val animator: Float = 0f, val synced: Boolean = false
)

@Serializable
data class TimerInfo(val time: Long, val running: Boolean, val countUp: Boolean, val visible: Boolean, val design: String)

/** @param editable the player may change or delete it: own designs, or every design for admins. Presets never */
@Serializable
data class DesignEntry(val id: String, val design: TimerDesign, val preset: Boolean, val editable: Boolean)

/** @param open false to only refresh a menu that is already open. @param challenges MChallenge is installed, so they are synced */
@Serializable
data class TimerMenuState(
    val open: Boolean, val admin: Boolean, val personalTab: Boolean, val global: TimerInfo, val personal: TimerInfo, val designs: List<DesignEntry>,
    val rules: Rules, val goals: Goals, val slot: TimerDisplaySlot, val challenges: Boolean
)

/**
 * End of the global timer, players with the mod see it on screen and in chat.
 * @param subject the player who died or the boss that was killed. @param face uuid of the dead player, @param item the boss as an item
 * @param seed only if announced. @param death only if announced
 */
@Serializable
data class TimerResult(
    val success: Boolean, val subject: String, val time: String, val face: String? = null, val item: String? = null,
    val seed: String? = null, val death: DeathSpot? = null
)

@Serializable
data class DeathSpot(val world: String, val x: Int, val y: Int, val z: Int) {
    val command get() = "/execute in $world run teleport @s $x $y $z"
}

@Serializable
enum class TimerAction { START, PAUSE, RESET, SET_TIME, ADD_TIME, DIRECTION, VISIBLE, DESIGN, RULE, GOAL, SLOT, SAVE_DESIGN, DELETE_DESIGN }

/** @param key name of a rule or goal, or the id of a design. @param value new value, time in ms or a design as json */
@Serializable
data class TimerMenuAction(val action: TimerAction, val personal: Boolean = false, val key: String = "", val value: String = "")

object TimerChannels {
    val HUD = Channel("mtimer:hud", serializer<TimerHudState>())
    val MENU = Channel("mtimer:menu", serializer<TimerMenuState>())
    val MENU_ACTION = Channel("mtimer:menu_action", serializer<TimerMenuAction>())
    val RESULT = Channel("mtimer:result", serializer<TimerResult>())
}

object TimerNetwork {
    /** Players who opened the menu, a change is sent to all of them */
    private val viewers = HashSet<UUID>()

    internal fun register() = CoreNetwork.receive(TimerChannels.MENU_ACTION) { player, action ->
        val session = TimerSession.of(player.level().server) ?: return@receive
        if (handle(session, player, action)) update(session)
    }

    /** @return false if nothing changed */
    fun openMenu(player: ServerPlayer, personal: Boolean): Boolean {
        val session = TimerSession.of(player.level().server) ?: return false
        if (!CoreNetwork.hasMod(player)) return false
        viewers += player.uuid
        CoreNetwork.send(player, TimerChannels.MENU, state(session, player, true, personal || !player.isAdmin))
        return true
    }

    fun update(session: TimerSession) = session.server.playerList.players.forEach { player ->
        if (player.uuid in viewers) CoreNetwork.send(player, TimerChannels.MENU, state(session, player, false, !player.isAdmin))
    }

    private fun state(session: TimerSession, player: ServerPlayer, open: Boolean, personal: Boolean): TimerMenuState {
        val admin = player.isAdmin
        val designs = TimerConfig.designs.map { (id, design) ->
            val preset = TimerConfig.isPreset(id)
            DesignEntry(id.toString(), design, preset, !preset && (admin || design.owner == player.plainTextName))
        }
        return TimerMenuState(open, admin, personal, info(session.global), info(session.personal(player.uuid)), designs, TimerConfig.rules,
            TimerConfig.goals, TimerConfig.settings.displaySlot, FabricLoader.getInstance().isModLoaded("mchallenge"))
    }

    private fun info(timer: FabricTimer) = TimerInfo(timer.time.inWholeMilliseconds, timer.running, timer.countUp, timer.visible, timer.designId.toString())

    private fun handle(session: TimerSession, player: ServerPlayer, action: TimerMenuAction): Boolean {
        val admin = player.isAdmin
        // Only admins change the global timer and everything that is shared
        if (!action.personal && !admin && action.action !in listOf(TimerAction.SAVE_DESIGN, TimerAction.DELETE_DESIGN)) return false
        val timer = if (action.personal) session.personal(player.uuid) else session.global
        val name = player.plainTextName
        when (action.action) {
            TimerAction.START -> startTimer(session, timer, player.createCommandSourceStack())
            TimerAction.PAUSE -> pauseTimer(session, timer, player.createCommandSourceStack())
            TimerAction.RESET -> {
                session.reset(timer)
                player.send("command.reset")
            }
            TimerAction.SET_TIME -> session.change(timer) { time = (action.value.toLongOrNull() ?: return false).milliseconds }
            TimerAction.ADD_TIME -> session.change(timer) { time += (action.value.toLongOrNull() ?: return false).milliseconds }
            TimerAction.DIRECTION -> session.change(timer) { countUp = action.value.toBoolean() }
            TimerAction.VISIBLE -> session.change(timer) { visible = action.value.toBoolean() }
            TimerAction.DESIGN -> {
                val id = runCatching { UUID.fromString(action.key) }.getOrNull()?.takeIf { TimerConfig.design(it) != null } ?: return false
                session.change(timer) { designId = id }
            }
            TimerAction.RULE -> TimerConfig.changeRules { setRule(this, action.key, action.value) ?: return false }.also { session.rules.update() }
            TimerAction.GOAL -> TimerConfig.changeGoals { setGoal(this, action.key, action.value.toBoolean()) ?: return false }
            TimerAction.SLOT -> TimerConfig.changeSettings { displaySlot = enumValues<TimerDisplaySlot>().firstOrNull { it.name == action.value } ?: return false }
            TimerAction.SAVE_DESIGN -> {
                val id = runCatching { UUID.fromString(action.key) }.getOrNull() ?: return false
                val old = TimerConfig.design(id)
                if (old != null && (TimerConfig.isPreset(id) || (!admin && old.owner != name))) return false
                val design = runCatching { jsonPretty.decodeFromString(TimerDesign.serializer(), action.value) }.getOrNull() ?: return false
                if (design.running == null || design.idle == null) return false
                TimerConfig.saveDesign(id, design.copy(name = design.name.take(30).ifBlank { "Design" }, owner = old?.owner ?: name))
                session.global.takeIf { it.designId == id }?.let { session.changed(it) }
                session.personal.values.filter { it.designId == id }.forEach { session.changed(it) }
            }
            TimerAction.DELETE_DESIGN -> {
                val id = runCatching { UUID.fromString(action.key) }.getOrNull() ?: return false
                val old = TimerConfig.design(id) ?: return false
                if (!admin && old.owner != name) return false
                if (!TimerConfig.deleteDesign(id)) return false
                (listOf(session.global) + session.personal.values).filter { it.designId == id }.forEach { session.change(it) { designId = TimerPresets.CLASSIC.uuid } }
            }
        }
        return true
    }

    /** @return null for an unknown rule */
    fun setRule(rules: Rules, key: String, value: String): Unit? = when (key) {
        "freezeWorld" -> rules.freezeWorld = value.toBoolean()
        "announce" -> rules.announce = value.toBoolean()
        "announceSeed" -> rules.announceSeed = value.toBoolean()
        "announceLocation" -> rules.announceLocation = value.toBoolean()
        "specOnDeath" -> rules.specOnDeath = value.toBoolean()
        "specOnJoin" -> rules.specOnJoin = value.toBoolean()
        "punishment" -> when (value) {
            "OFF", "false" -> rules.punishmentSetting.active = false
            else -> {
                rules.punishmentSetting.type = enumValues<Punishment>().firstOrNull { it.name == value } ?: return null
                rules.punishmentSetting.active = true
            }
        }
        else -> null
    }

    fun setGoal(goals: Goals, key: String, value: Boolean): Unit? = when (key) {
        "enderDragon" -> goals.enderDragon = value
        "wither" -> goals.wither = value
        "elderGuardian" -> goals.elderGuardian = value
        "warden" -> goals.warden = value
        "playerDeath" -> goals.playerDeath = value
        "emptyServer" -> goals.emptyServer = value
        else -> null
    }

    val ruleKeys = listOf("freezeWorld", "announce", "announceSeed", "announceLocation", "specOnDeath", "specOnJoin", "punishment")
    val goalKeys = listOf("enderDragon", "wither", "elderGuardian", "warden", "playerDeath", "emptyServer")

    internal fun forget(player: ServerPlayer) = viewers.remove(player.uuid)
}
