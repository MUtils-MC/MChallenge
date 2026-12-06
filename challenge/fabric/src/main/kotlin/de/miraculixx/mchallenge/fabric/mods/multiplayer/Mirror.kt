package de.miraculixx.mchallenge.fabric.mods.multiplayer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.send
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mutils.fabric.event.*
import net.kyori.adventure.text.Component
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.effect.MobEffectInstance
import java.util.*

/** Health, food, potion effects and the selected slot are the same for every player */
class Mirror(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val hearts = ctx.bool("hearts")
    private val food = ctx.bool("food")
    private val potions = ctx.bool("potions")
    private val hotbar = ctx.bool("hotbar")
    private val badge = ctx.badge("shared", "glass")
    private val health = HashMap<UUID, Float>()
    private val foodLevel = HashMap<UUID, Int>()
    private val causes = HashMap<UUID, String>()
    private var applying = false

    init {
        val icons = listOfNotNull("beetroot".takeIf { hearts }, "bread".takeIf { food }, "potion".takeIf { potions }, "white_shulker_box".takeIf { hotbar })
        if (icons.isNotEmpty()) badge.updateEach { DisplayContent(Component.empty(), 0f, icons = icons) }
        ctx.task(1, 1) {
            if (hearts) syncHealth()
            if (food) syncFood()
        }
        ctx.listen<EntityDamageEvent> { event -> (event.entity as? ServerPlayer)?.let { causes[it.uuid] = event.source.type().msgId() } }
        ctx.listen<PlayerRespawnEvent>(whilePaused = true) { remember(it.player) }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) { remember(it.player) }
        if (potions) ctx.listen<EntityEffectEvent> { event ->
            val source = event.entity as? ServerPlayer ?: return@listen
            val targets = others(source)
            apply { targets.forEach { if (event.removed) it.removeEffect(event.effect.effect) else it.addEffect(MobEffectInstance(event.effect)) } }
        }
        if (hotbar) ctx.listen<PlayerSelectSlotEvent> { event ->
            others(event.player).forEach {
                it.inventory.selectedSlot = event.to
                it.connection.send(ClientboundSetHeldSlotPacket(event.to))
            }
        }
    }

    override fun register() = ctx.players.forEach { remember(it) }

    private fun remember(player: ServerPlayer) {
        health[player.uuid] = player.health
        foodLevel[player.uuid] = player.foodData.foodLevel
    }

    /** Everyone else who plays, nothing while the mirror itself changes something */
    private fun others(source: ServerPlayer): List<ServerPlayer> =
        if (applying || !source.playing) emptyList() else ctx.playing.filter { it != source }

    private fun <T> apply(action: () -> T): T {
        applying = true
        try {
            return action()
        } finally {
            applying = false
        }
    }

    // The biggest change of this tick wins
    private fun syncHealth() {
        val players = ctx.playing.filter { it.isAlive }
        val source = players.filter { health[it.uuid] != null && health[it.uuid] != it.health }.maxByOrNull { kotlin.math.abs(it.health - health.getValue(it.uuid)) }
        if (source != null) {
            val before = health.getValue(source.uuid)
            val lost = before - source.health
            if (lost > 0) ctx.server.playerList.players.forEach {
                it.send(it.locale.msg("event.mirror.damage", listOf(source.plainTextName, "%.1f".format(Locale.ROOT, lost / 2), causes[source.uuid] ?: "?")))
            }
            players.filter { it != source }.forEach { player ->
                val new = source.health.coerceAtMost(player.maxHealth)
                if (lost > 0) {
                    badge.cue(player, Cue.HURT, "-%.1f".format(Locale.ROOT, lost / 2))
                    if (new <= 0f) return@forEach apply { ctx.kill(player, "mirror") }
                    apply { ctx.hurt(player, 0.01f, force = true) }
                }
                player.health = new
            }
        }
        causes.clear()
        ctx.players.forEach { health[it.uuid] = it.health }
    }

    private fun syncFood() {
        val players = ctx.playing
        val source = players.firstOrNull { foodLevel[it.uuid] != null && foodLevel[it.uuid] != it.foodData.foodLevel }
        if (source != null) players.filter { it != source }.forEach { it.foodData.foodLevel = source.foodData.foodLevel }
        ctx.players.forEach { foodLevel[it.uuid] = it.foodData.foodLevel }
    }
}
