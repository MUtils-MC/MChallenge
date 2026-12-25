package de.miraculixx.mchallenge.fabric.mods.multiplayer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.utils.*
import de.miraculixx.mcommons.serializer.miniMessage
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mcommons.text.plus
import de.miraculixx.mutils.fabric.event.EntityDiedEvent
import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import de.miraculixx.mutils.fabric.event.PlayerPickupItemEvent
import de.miraculixx.mutils.fabric.event.PlayerQuitEvent
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.item.Item
import java.util.*

/** The first pickup sets a task: everyone else has to pick up the same item and amount in time. Nothing else may be picked up meanwhile */
class PartnerItems(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val maxTime = ctx.int("time")
    private val prevent = ctx.bool("prevent")
    private val collected = LinkedHashMap<UUID, Int>()
    private val display = ctx.display("task", "barrel")
    private val targetState = ctx.globalState("target", String.serializer().nullable, null)
    private var target: Item? = null
        set(value) {
            field = value
            targetState.value = value?.let { ItemPools.id(it) }
        }
    private var amount = 0
    private var timeLeft = 0

    init {
        ctx.listen<PlayerPickupItemEvent> { event ->
            val player = event.player
            if (!player.playing) return@listen
            val stack = event.entity.item
            val goal = target ?: return@listen startRound(player, stack.item, stack.count)
            val current = collected[player.uuid] ?: return@listen
            if (stack.item != goal) {
                if (prevent) event.cancelled = true else fail(player, "wrongItem")
                return@listen
            }
            if (current >= amount) return@listen
            collected[player.uuid] = current + stack.count
            if (current + stack.count >= amount) {
                player.sendVanilla(player.locale.msg("event.partnerItems.finished"))
                display.cue(player, Cue.GAIN, null, SoundEvents.NOTE_BLOCK_PLING.value())
            }
            update()
            checkComplete()
        }
        ctx.listen<PlayerQuitEvent> { drop(it.player) }
        ctx.listen<EntityDiedEvent> { (it.entity as? ServerPlayer)?.let { player -> drop(player) } }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) { display.show(it.player) }
        ctx.task(20, 20) {
            if (target == null) return@task
            if (--timeLeft <= 0) {
                collected.filterValues { it < amount }.keys.mapNotNull { ctx.server.playerList.getPlayer(it) }.forEach { fail(it, "timeout") }
                return@task reset()
            }
            update()
        }
        display.updateEach { player ->
            val goal = target ?: return@updateEach null
            val count = collected[player.uuid] ?: return@updateEach null
            val name = miniMessage.deserialize("<lang:${goal.descriptionId}>") + cmp(" ${count.coerceAtMost(amount)}/$amount")
            val note = if (count >= amount) player.locale.msg("event.partnerItems.done") else null
            DisplayContent(name, timeLeft / maxTime.toFloat(), timeLeft, note, ItemPools.id(goal))
        }
    }

    override fun start(): Boolean {
        if (participants().size >= 2) return true
        ctx.server.broadcast("event.partnerItems.players")
        return false
    }

    private fun participants() = ctx.playing
    private fun update() = ctx.players.forEach { display.show(it) }

    private fun startRound(leader: ServerPlayer, item: Item, count: Int) {
        val players = participants()
        if (players.size < 2) return
        target = item
        amount = count
        timeLeft = maxTime
        collected.clear()
        players.forEach { collected[it.uuid] = if (it == leader) count else 0 }
        players.forEach { player ->
            player.send(player.locale.msg("event.partnerItems.newTask", listOf(leader.plainTextName, "$count", "<lang:${item.descriptionId}>", "$maxTime")))
            display.cue(player, Cue.NEWS, null, SoundEvents.PUFFER_FISH_BLOW_OUT)
        }
        update()
    }

    private fun checkComplete() {
        if (target == null || collected.values.any { it < amount }) return
        collected.keys.mapNotNull { ctx.server.playerList.getPlayer(it) }.forEach { player ->
            player.send(player.locale.msg("event.partnerItems.success"))
            display.cue(player, Cue.GAIN, null, SoundEvents.NOTE_BLOCK_CHIME.value())
        }
        reset()
    }

    private fun reset() {
        target = null
        amount = 0
        timeLeft = 0
        collected.clear()
        update()
    }

    private fun drop(player: ServerPlayer) {
        if (collected.remove(player.uuid) == null) return
        if (collected.size < 2) reset() else checkComplete()
        update()
    }

    private fun fail(player: ServerPlayer, reason: String) {
        display.cue(player, Cue.HURT, null, SoundEvents.BEACON_DEACTIVATE)
        ctx.kill(player, "partnerItems.$reason")
    }
}
