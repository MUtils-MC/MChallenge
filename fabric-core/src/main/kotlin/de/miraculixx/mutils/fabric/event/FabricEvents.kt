package de.miraculixx.mutils.fabric.event

import de.miraculixx.mutils.fabric.ServerScope
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents
import net.fabricmc.fabric.api.event.player.*
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player

/** Creates the event only if someone listens */
internal inline fun <reified T : GameEvent> fire(server: MinecraftServer?, create: () -> T): T? {
    val bus = server?.let { ServerScope.of(it) }?.events ?: return null
    return if (bus.has<T>()) bus.call(create()) else null
}

private inline fun <reified T : CancellableEvent> interact(player: Player, create: (ServerPlayer) -> T): InteractionResult {
    if (player !is ServerPlayer || player.isSpectator) return InteractionResult.PASS
    return if (fire(player.level().server) { create(player) }?.cancelled == true) InteractionResult.FAIL else InteractionResult.PASS
}

internal fun registerFabricEvents() {
    ServerPlayConnectionEvents.JOIN.register { listener, _, server -> fire(server) { PlayerJoinEvent(listener.player) } }
    ServerPlayConnectionEvents.DISCONNECT.register { listener, server -> fire(server) { PlayerQuitEvent(listener.player) } }
    ServerPlayerEvents.AFTER_RESPAWN.register { old, new, alive -> fire(new.level().server) { PlayerRespawnEvent(old, new, alive) } }
    ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register { player, from, to -> fire(to.server) { PlayerChangedWorldEvent(player, from, to) } }

    UseBlockCallback.EVENT.register { player, _, hand, hit -> interact(player) { PlayerUseBlockEvent(it, hand, hit) } }
    UseItemCallback.EVENT.register { player, _, hand -> interact(player) { PlayerUseItemEvent(it, hand) } }
    UseEntityCallback.EVENT.register { player, _, hand, entity, _ -> interact(player) { PlayerUseEntityEvent(it, hand, entity) } }
    AttackBlockCallback.EVENT.register { player, _, _, pos, face -> interact(player) { PlayerAttackBlockEvent(it, pos, face) } }
    AttackEntityCallback.EVENT.register { player, _, _, entity, _ -> interact(player) { PlayerAttackEntityEvent(it, entity) } }

    PlayerBlockBreakEvents.BEFORE.register { level, player, pos, state, _ ->
        player !is ServerPlayer || fire(level.server) { BlockBreakEvent(player, pos, state) }?.cancelled != true
    }
    PlayerBlockBreakEvents.AFTER.register { level, player, pos, state, _ ->
        if (player is ServerPlayer) fire(level.server) { BlockBrokenEvent(player, pos, state) }
    }

    ServerChunkEvents.CHUNK_LOAD.register { level, chunk, _ -> fire(level.server) { ChunkLoadEvent(level, chunk) } }

    ServerLivingEntityEvents.ALLOW_DEATH.register { entity, source, _ ->
        fire((entity.level() as? ServerLevel)?.server) { EntityDeathEvent(entity, source) }?.cancelled != true
    }
    ServerLivingEntityEvents.AFTER_DEATH.register { entity, source ->
        fire((entity.level() as? ServerLevel)?.server) { EntityDiedEvent(entity, source) }
    }
}
