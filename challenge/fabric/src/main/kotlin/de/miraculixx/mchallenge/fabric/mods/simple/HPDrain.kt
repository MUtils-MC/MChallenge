package de.miraculixx.mchallenge.fabric.mods.simple

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.send
import de.miraculixx.mchallenge.fabric.utils.sendVanilla
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import de.miraculixx.mutils.fabric.event.PlayerRespawnEvent
import de.miraculixx.mutils.fabric.network.CoreNetwork
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import java.util.*
import kotlin.time.Duration.Companion.seconds

class HPDrain(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val modifierId = Identifier.fromNamespaceAndPath("mchallenge", "hp_drain")
    private val percentage = ctx.int("percentage")
    private val interval = ctx.int("interval")
    private val factors = HashMap<UUID, Double>()
    private val display = ctx.display("next", "mchallenge:icon/hp_drain")
    private var remaining = interval

    init {
        ctx.listen<PlayerJoinEvent>(whilePaused = true) {
            apply(it.player)
            display.show(it.player)
        }
        ctx.listen<PlayerRespawnEvent>(whilePaused = true) { apply(it.player) }
        ctx.task(20, 20) {
            if (--remaining <= 0) drain()
            updateDisplay()
        }
    }

    override fun start(): Boolean {
        ctx.players.forEach {
            notifyHealth(it)
            notifyNext(it)
        }
        updateDisplay()
        return true
    }

    override fun stop() = ctx.players.forEach { it.getAttribute(Attributes.MAX_HEALTH)?.removeModifier(modifierId) }

    private fun drain() {
        ctx.players.filterNot { it.isDone }.forEach {
            factors[it.uuid] = (factors[it.uuid] ?: 1.0) * (1 - percentage / 100.0)
            val before = it.maxHealth
            apply(it)
            val hearts = (before - it.maxHealth) / 2
            val text = if (hearts >= 0.05f) "-%.1f".format(Locale.ROOT, hearts) else null
            display.cue(it, Cue.HURT, text, SoundEvents.RESPAWN_ANCHOR_DEPLETE)
            notifyHealth(it)
            if (!it.isDone && !CoreNetwork.hasMod(it)) notifyNext(it)
        }
        remaining = interval
    }

    // The game does not allow less than 1
    private val ServerPlayer.isDone get() = maxHealth <= 1f

    // Not saved with the player, so nobody keeps the low health when the challenge is over
    private fun apply(player: ServerPlayer) {
        val factor = factors[player.uuid] ?: return
        player.getAttribute(Attributes.MAX_HEALTH)
            ?.addOrUpdateTransientModifier(AttributeModifier(modifierId, factor - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL))
        if (player.health > player.maxHealth) player.health = player.maxHealth
    }

    private fun updateDisplay() = display.update(
        remaining / interval.toFloat(), remaining,
        note = { player -> if (player.isDone) player.locale.msg("event.hpDrain.minimum") else null }
    ) { it.msg("items.ch.HP_DRAIN.n") }

    private fun notifyHealth(player: ServerPlayer) =
        player.sendVanilla(player.locale.msg("event.hpDrain.current", listOf("%.1f".format(Locale.ROOT, player.maxHealth))))

    // The display does not show the percentage
    private fun notifyNext(player: ServerPlayer) =
        player.send(player.locale.msg("event.hpDrain.next", listOf(interval.seconds.toString(), percentage.toString())))
}
