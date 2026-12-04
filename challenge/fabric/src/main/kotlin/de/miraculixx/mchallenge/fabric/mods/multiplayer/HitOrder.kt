package de.miraculixx.mchallenge.fabric.mods.multiplayer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.playerIcon
import de.miraculixx.mcommons.text.cHighlight
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mcommons.text.plus
import de.miraculixx.mutils.fabric.event.EntityDamageEvent
import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import de.miraculixx.mutils.fabric.event.PlayerQuitEvent
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import java.util.*

/** Only one player may deal damage, every hit passes it on */
class HitOrder(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val wrongDamage = ctx.double("wrongDamage").toFloat()
    private val random = ctx.bool("randomOrder")
    private val visual = ctx.bool("visual")
    private val order = ctx.players.shuffled().map { it.uuid }.toMutableList()
    private val display = ctx.display("current", "diamond_axe")
    var current: UUID? = order.firstOrNull()
        private set

    init {
        ctx.listen<EntityDamageEvent> { event ->
            val player = event.source.entity as? ServerPlayer ?: return@listen
            if (event.entity == player) return@listen
            if (player.uuid == current) return@listen next()
            event.cancelled = true
            ctx.hurt(player, wrongDamage, "hitOrder")
            display.cue(player, Cue.HURT, "-%.1f".format(Locale.ROOT, wrongDamage / 2))
        }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) { order.add(it.player.uuid) }
        ctx.listen<PlayerQuitEvent>(whilePaused = true) {
            order.remove(it.player.uuid)
            if (current == it.player.uuid) next()
        }
    }

    override fun start(): Boolean {
        update()
        return true
    }

    private fun next() {
        current = if (random) order.randomOrNull() else order.getOrNull((order.indexOf(current) + 1) % order.size.coerceAtLeast(1))
        update()
        ctx.players.forEach { display.cue(it, Cue.NEWS, null, SoundEvents.ENDER_EYE_DEATH) }
    }

    private fun update() {
        if (!visual) return
        val name = current?.let { ctx.server.playerList.getPlayer(it)?.plainTextName } ?: "-"
        display.update(1f, icon = current?.let { playerIcon(it) }) { it.msg("event.hitOrder.nextPlayer") + cmp(name, cHighlight) }
    }
}
