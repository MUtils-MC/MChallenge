package de.miraculixx.mchallenge.fabric.mods.simple

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.modules.mods.simple.damager.DamagerType
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mutils.fabric.event.PlayerMoveEvent
import de.miraculixx.mutils.fabric.event.PlayerSelectSlotEvent
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerPlayer
import java.util.*

/** Damage on every chosen action */
class Damager(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val damage = ctx.int("damage").toFloat()
    private val interval = ctx.int("interval")
    private var remaining = interval

    init {
        when (DamagerType.valueOf(ctx.enum("mode"))) {
            DamagerType.SLOT_CHANGE -> ctx.listen<PlayerSelectSlotEvent> { damage(it.player) }
            DamagerType.BLOCK_MOVE -> ctx.listen<PlayerMoveEvent> { event ->
                val from = BlockPos.containing(event.from)
                val to = BlockPos.containing(event.to)
                if (from.x != to.x || from.z != to.z) damage(event.player)
            }
            DamagerType.VERTICAL_MOVE -> ctx.listen<PlayerMoveEvent> { event ->
                if (BlockPos.containing(event.from).y != BlockPos.containing(event.to).y) damage(event.player)
            }
            DamagerType.INTERVAL -> {
                val display = ctx.display("next", "diamond_sword")
                fun update() = display.update(remaining / interval.toFloat(), remaining) { it.msg("items.ch.DAMAGER.n") }
                update()
                ctx.task(20, 20) {
                    if (--remaining <= 0) {
                        remaining = interval
                        ctx.playing.forEach { player ->
                            damage(player)
                            display.cue(player, Cue.HURT, "-%.1f".format(Locale.ROOT, damage / 2))
                        }
                    }
                    update()
                }
            }
        }
    }

    private fun damage(player: ServerPlayer) {
        if (player.isAlive) ctx.hurt(player, damage, force = true)
    }
}
