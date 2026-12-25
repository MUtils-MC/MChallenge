package de.miraculixx.mchallenge.fabric.mods.simple

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mutils.fabric.event.EntityDiedEvent
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntityType
import java.util.*

/** Killing the same kind of mob twice in a row kills you */
class NoDoubleKill(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val global = ctx.bool("global")
    private val last = HashMap<UUID?, EntityType<*>>()

    init {
        ctx.listen<EntityDiedEvent> { event ->
            val player = event.source.entity as? ServerPlayer ?: return@listen
            val key = if (global) null else player.uuid
            val type = event.entity.type
            if (last.put(key, type) == type) ctx.kill(player, "noDoubleKill")
        }
    }
}
