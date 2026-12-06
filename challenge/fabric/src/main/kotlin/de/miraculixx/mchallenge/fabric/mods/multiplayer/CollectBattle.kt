package de.miraculixx.mchallenge.fabric.mods.multiplayer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.utils.*
import de.miraculixx.mcommons.serializer.miniMessage
import de.miraculixx.mcommons.text.*
import de.miraculixx.mutils.fabric.event.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import net.minecraft.nbt.CompoundTag
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.inventory.CraftingMenu
import net.minecraft.world.inventory.InventoryMenu
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import java.util.*

/**
 * Each round every player registers an item they got in this round (F). Then everyone has to find the item of the next player,
 * in as much time as its owner needed
 */
class CollectBattle(ctx: ChallengeContext) : FabricChallenge(ctx) {
    @Serializable
    enum class Phase { SETTING, HUNTING, COOLDOWN }
    private class Preset(var item: Item? = null, var used: Int = 0)
    private class Goal(val item: Item, val owner: UUID, val time: Int, var left: Int, var done: Boolean = false)

    private val maxSetTime = ctx.int("maxSetTime")
    private val cooldownTime = ctx.int("cooldown")
    private val bufferTime = ctx.int("bufferTime")
    private val presets = LinkedHashMap<UUID, Preset>()
    private val goals = HashMap<UUID, Goal>()
    private var timeLeft = 0
    private var delay = 0
    private val changed = HashSet<ServerPlayer>()
    private val phaseState = ctx.globalState("phase", Phase.serializer(), Phase.COOLDOWN)
    private val roundState = ctx.globalState("round", Int.serializer(), 0)
    private val target = ctx.playerState("target", String.serializer().nullable, null)
    private val display = ctx.display("task", "heart_of_the_sea")
    private var phase by phaseState::value
    private var round by roundState::value

    init {
        ctx.listen<InventoryChangeEvent> { event -> changed.add(event.player) }
        ctx.task(1, 1) {
            changed.forEach { player ->
                player.containerMenu.slots.forEach { tag(it.item) }
                if (phase == Phase.HUNTING) check(player)
            }
            changed.clear()
        }
        // Results crafted from items of earlier rounds are old too
        ctx.listen<InventoryClickEvent> { event ->
            val menu = event.player.containerMenu
            if (event.slot != 0 || (menu !is CraftingMenu && menu !is InventoryMenu)) return@listen
            val result = menu.slots[0].item
            val old = menu.slots.drop(1).take(if (menu is CraftingMenu) 9 else 4).any { !it.item.isEmpty && round(it.item) != round }
            if (!result.isEmpty && old) ItemData.set(result, KEY, CompoundTag().apply { putInt("round", -1) })
        }
        ctx.listen<PlayerSwapHandsEvent> { event ->
            if (phase != Phase.SETTING) return@listen
            val player = event.player
            val preset = presets[player.uuid]?.takeIf { it.item == null } ?: return@listen
            event.cancelled = true
            val stack = player.mainHandItem
            if (stack.isEmpty) return@listen
            tag(stack)
            if (round(stack) != round) {
                player.send(cmp(player.locale.msgString("event.collectBattle.notAllowed"), cError))
                return@listen display.cue(player, Cue.HURT, null, SoundEvents.VILLAGER_NO)
            }
            preset.item = stack.item
            preset.used = maxSetTime - timeLeft
            player.send(player.locale.msg("event.collectBattle.register", listOf("<lang:${stack.item.descriptionId}>")))
            display.cue(player, Cue.GAIN, null, SoundEvents.NOTE_BLOCK_CHIME.value())
            update()
        }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) { display.show(it.player) }
        ctx.task(20, 20) { second() }
        display.updateEach { player ->
            val locale = player.locale
            when (phase) {
                Phase.SETTING -> {
                    val preset = presets[player.uuid] ?: return@updateEach null
                    val item = preset.item
                    if (item != null) DisplayContent(miniMessage.deserialize("<lang:${item.descriptionId}>"), 1f, note = locale.msg("event.collectBattle.finished"), icon = ItemPools.id(item))
                    else DisplayContent(locale.msg("event.collectBattle.choose"), timeLeft / maxSetTime.toFloat(), timeLeft)
                }
                Phase.HUNTING -> {
                    val goal = goals[player.uuid] ?: return@updateEach null
                    val note = if (goal.done) locale.msg("event.collectBattle.finished") else null
                    DisplayContent(miniMessage.deserialize("<lang:${goal.item.descriptionId}>"), goal.left / goal.time.toFloat(), goal.left, note, ItemPools.id(goal.item))
                }
                Phase.COOLDOWN -> DisplayContent(locale.msg("event.collectBattle.cooldown"), timeLeft / cooldownTime.toFloat().coerceAtLeast(1f), timeLeft)
            }
        }
    }

    override fun start(): Boolean {
        if (ctx.playing.size < 2) {
            ctx.server.broadcast("event.collectBattle.players")
            return false
        }
        newRound()
        return true
    }

    override fun stop() = ctx.players.forEach { player -> player.containerMenu.slots.forEach { ItemData.remove(it.item, KEY) } }

    private fun update() = ctx.players.forEach { display.show(it) }
    private fun round(stack: ItemStack) = ItemData.get(stack, KEY)?.getIntOr("round", -1)

    private fun tag(stack: ItemStack) {
        if (stack.isEmpty || round(stack) != null) return
        ItemData.set(stack, KEY, CompoundTag().apply { putInt("round", if (phase == Phase.SETTING) round else -1) })
    }

    private fun second() {
        when (phase) {
            Phase.SETTING -> {
                timeLeft--
                if (timeLeft <= 0 || presets.values.all { it.item != null }) startHunt()
            }
            Phase.HUNTING -> {
                if (delay > 0) delay--
                else goals.forEach { (uuid, goal) ->
                    if (goal.done) return@forEach
                    val player = ctx.server.playerList.getPlayer(uuid)
                    player?.let { check(it) }
                    if (goal.done || --goal.left > 0) return@forEach
                    goal.done = true
                    player?.let {
                        it.play(SoundEvents.BEACON_DEACTIVATE)
                        ctx.kill(it, "collectBattle.timeout")
                    }
                }
                if (goals.values.all { it.done }) {
                    ctx.server.broadcast("event.collectBattle.startCooldown", "$round")
                    phase = Phase.COOLDOWN
                    timeLeft = cooldownTime
                }
            }
            Phase.COOLDOWN -> if (--timeLeft <= 0) newRound()
        }
        update()
    }

    private fun newRound() {
        round++
        presets.clear()
        goals.clear()
        ctx.playing.shuffled().forEach { presets[it.uuid] = Preset() }
        phase = Phase.SETTING
        timeLeft = maxSetTime
        ctx.players.forEach { target[it] = null }
        presets.keys.mapNotNull { ctx.server.playerList.getPlayer(it) }.forEach { display.cue(it, Cue.NEWS, null, SoundEvents.NOTE_BLOCK_PLING.value()) }
        update()
    }

    // Who has no item is out for this round, everyone else hunts the item of the next one
    private fun startHunt() {
        presets.filterValues { it.item == null }.keys.mapNotNull { ctx.server.playerList.getPlayer(it) }.forEach {
            it.play(SoundEvents.BEACON_DEACTIVATE)
            ctx.kill(it, "collectBattle.noPreset")
        }
        val ready = presets.filterValues { it.item != null }.toList()
        ready.forEachIndexed { index, (uuid, _) ->
            val (owner, preset) = ready[(index + 1) % ready.size]
            val time = preset.used + bufferTime
            goals[uuid] = Goal(preset.item!!, owner, time, time)
            val player = ctx.server.playerList.getPlayer(uuid) ?: return@forEachIndexed
            target[player] = ItemPools.id(preset.item!!)
            player.send(player.locale.msg("event.collectBattle.startHunt", listOf("<lang:${preset.item!!.descriptionId}>", ctx.session.teams.playerName(owner) ?: "?", "${time}s")))
            display.cue(player, Cue.NEWS, null, SoundEvents.NOTE_BLOCK_PLING.value())
        }
        phase = Phase.HUNTING
        delay = 5
    }

    private fun check(player: ServerPlayer) {
        val goal = goals[player.uuid]?.takeIf { !it.done } ?: return
        if (player.containerMenu.slots.none { it.item.`is`(goal.item) } && !player.containerMenu.carried.`is`(goal.item)) return
        goal.done = true
        player.send(cmp(player.locale.msgString("event.collectBattle.finished"), cSuccess))
        display.cue(player, Cue.GAIN, null, SoundEvents.PLAYER_LEVELUP)
        target[player] = null
    }

    companion object {
        const val KEY = "battle"
    }
}
