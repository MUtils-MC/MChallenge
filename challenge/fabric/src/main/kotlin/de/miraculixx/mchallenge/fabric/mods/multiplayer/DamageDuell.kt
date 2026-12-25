package de.miraculixx.mchallenge.fabric.mods.multiplayer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mutils.fabric.event.EntityDamageEvent
import net.minecraft.server.level.ServerPlayer

/** Damage a player deals is also taken by all other players, as a share. Never kills */
class DamageDuell(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val share = ctx.int("percent") / 100f

    init {
        ctx.listen<EntityDamageEvent> { event ->
            val attacker = event.source.entity as? ServerPlayer ?: return@listen
            val damage = event.amount * share
            // The small hit has no attacker, so it does not spread again
            ctx.playing.filter { it != attacker && it.isAlive }.forEach { player ->
                val health = (player.health - damage).coerceAtLeast(1f)
                ctx.hurt(player, 0.01f, force = true)
                player.health = health
            }
        }
    }
}
