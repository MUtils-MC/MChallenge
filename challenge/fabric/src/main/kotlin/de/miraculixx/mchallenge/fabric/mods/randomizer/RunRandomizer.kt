package de.miraculixx.mchallenge.fabric.mods.randomizer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mcommons.text.plus
import de.miraculixx.mutils.fabric.event.EntitySpawnEvent
import de.miraculixx.mutils.fabric.event.LootGenerateEvent
import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import de.miraculixx.mutils.fabric.event.PlayerMoveEvent
import de.miraculixx.mutils.fabric.event.PlayerUseEntityEvent
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.npc.villager.AbstractVillager
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.util.Prediction
import java.util.*

/** Running is the only way to get items. Nothing drops, chests are empty and traders do not trade */
class RunRandomizer(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val goal = ctx.int("goal").toDouble()
    private val global = ctx.bool("global")
    private val distances = HashMap<UUID?, Double>()
    private val display = ctx.display("goal", "golden_boots")

    init {
        ctx.listen<PlayerMoveEvent> { event ->
            val player = event.player
            if (player.isSpectator) return@listen
            val key = if (global) null else player.uuid
            val before = distances[key] ?: 0.0
            val total = before + event.from.distanceTo(event.to)
            distances[key] = total % goal
            if (total >= goal) (if (global) ctx.players else listOf(player)).forEach { reward(it) }
            if (total.toInt() == before.toInt()) return@listen
            if (global) ctx.players.forEach { display.show(it) } else display.show(player)
        }
        // Only items that a player dropped may exist
        ctx.listen<EntitySpawnEvent> { event ->
            val item = event.entity as? ItemEntity ?: return@listen
            if (item.owner !is Player) event.cancelled = true
        }
        ctx.listen<LootGenerateEvent> { it.items.clear() }
        ctx.listen<PlayerUseEntityEvent> { if (it.entity is AbstractVillager) it.cancelled = true }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) { display.show(it.player) }
        display.updateEach { player ->
            val done = distances[if (global) null else player.uuid] ?: 0.0
            DisplayContent(player.locale.msg("event.randomizer.goal") + cmp(" ${done.toInt()}/${goal.toInt()}"), (done / goal).toFloat())
        }
    }

    private fun reward(player: ServerPlayer) {
        val item = ItemStack(ItemPools.survival.random(), 64)
        item.count = item.maxStackSize.coerceAtMost(64)
        val text = "+${item.count}"
        if (!player.inventory.add(item)) player.drop(item, false, Prediction.SERVER_ONLY)
        display.cue(player, Cue.GAIN, text, SoundEvents.PUFFER_FISH_BLOW_UP)
    }
}
