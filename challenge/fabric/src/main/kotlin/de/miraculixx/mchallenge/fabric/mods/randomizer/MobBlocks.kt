package de.miraculixx.mchallenge.fabric.mods.randomizer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mutils.fabric.event.*
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.animal.rabbit.Rabbit
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks

/**
 * A broken block releases a mob that carries the block. It drops when the mob dies. Explosions drop nothing.
 * Blocks without an own item carry what picking them would give, like a torch for a wall torch
 */
class MobBlocks(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val random = ctx.bool("rnd")
    private val map = ItemPools.shuffled(BuiltInRegistries.BLOCK.toList(), ItemPools.randomMobs, ctx.server.overworld().seed)
    private var breaking: Block? = null

    init {
        ctx.listen<BlockBreakEvent> { breaking = if (it.player.playing) it.state.block else null }
        // The other half of doors and beds drops while the player breaks this one
        ctx.listen<BlockDropsEvent> { if ((it.entity as? ServerPlayer)?.playing == true || it.state.block == breaking) it.items.clear() }
        ctx.listen<BlockBrokenEvent> { event ->
            breaking = null
            if (event.player.playing) release(event.player.level(), event)
        }
        ctx.listen<ExplosionEvent> { event ->
            event.blocks.forEach { event.level.setBlock(it, Blocks.AIR.defaultBlockState(), 3) }
            event.blocks.clear()
        }
        ctx.listen<PlayerPickupItemEvent> { if (it.entity.isPassenger) it.cancelled = true }
        ctx.listen<ItemMergeEvent> { if (it.entity.isPassenger || it.other.isPassenger) it.cancelled = true }
        ctx.listen<EntityDiedEvent> { event -> event.entity.passengers.filterIsInstance<ItemEntity>().forEach { it.stopRiding() } }
    }

    private fun release(level: ServerLevel, event: BlockBrokenEvent) {
        val type = if (random) ItemPools.randomMobs.random() else map.getValue(event.state.block)
        val item = event.state.getCloneItemStack(level, event.pos, false)
        val mob = type.spawn(level, event.pos, EntitySpawnReason.EVENT)
        if (mob is Rabbit) mob.setComponent(DataComponents.RABBIT_VARIANT, Rabbit.Variant.EVIL)
        if (item.isEmpty) return
        val drop = ItemEntity(level, event.pos.x + 0.5, event.pos.y + 0.5, event.pos.z + 0.5, item)
        if (mob == null) return run { level.addFreshEntity(drop) }
        drop.setPickUpDelay(60)
        level.addFreshEntity(drop)
        drop.startRiding(mob, true, false)
    }
}
