package de.miraculixx.mutils.fabric.event

import net.minecraft.advancements.AdvancementHolder
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ExperienceOrb
import net.minecraft.world.entity.item.FallingBlockEntity
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3

abstract class CancellableEvent : GameEvent, Cancellable {
    override var cancelled = false
}

// Players
class PlayerJoinEvent(val player: ServerPlayer) : GameEvent
class PlayerQuitEvent(val player: ServerPlayer) : GameEvent
class PlayerRespawnEvent(val old: ServerPlayer, val player: ServerPlayer, val alive: Boolean) : GameEvent
class PlayerChangedWorldEvent(val player: ServerPlayer, val from: ServerLevel, val to: ServerLevel) : GameEvent
class PlayerMoveEvent(val player: ServerPlayer, val from: Vec3, val to: Vec3) : CancellableEvent() {
    val changedBlock get() = BlockPos.containing(from) != BlockPos.containing(to)
}
class PlayerTeleportEvent(val player: ServerPlayer, val level: ServerLevel, val to: Vec3) : CancellableEvent()
class PlayerSneakEvent(val player: ServerPlayer, val sneaking: Boolean) : GameEvent
class PlayerSwapHandsEvent(val player: ServerPlayer) : CancellableEvent()
class PlayerSelectSlotEvent(val player: ServerPlayer, val from: Int, val to: Int) : CancellableEvent()
class PlayerDropItemEvent(val player: ServerPlayer, val item: ItemStack) : CancellableEvent()
class PlayerPickupItemEvent(val player: ServerPlayer, val entity: ItemEntity) : CancellableEvent()
class PlayerConsumeEvent(val player: ServerPlayer, val item: ItemStack) : CancellableEvent()
class PlayerAdvancementEvent(val player: ServerPlayer, val advancement: AdvancementHolder) : GameEvent
class PlayerPickupExperienceEvent(val player: ServerPlayer, val orb: ExperienceOrb) : CancellableEvent()

/** Any change of a slot in the own inventory: pickup, crafting, moving items from a chest, commands */
class InventoryChangeEvent(val player: ServerPlayer, val item: ItemStack) : GameEvent
class InventoryClickEvent(val player: ServerPlayer, val slot: Int, val button: Int, val input: ContainerInput) : CancellableEvent()

// Interactions
class PlayerUseBlockEvent(val player: ServerPlayer, val hand: InteractionHand, val hit: BlockHitResult) : CancellableEvent()
class PlayerUseItemEvent(val player: ServerPlayer, val hand: InteractionHand) : CancellableEvent()
class PlayerUseEntityEvent(val player: ServerPlayer, val hand: InteractionHand, val entity: Entity) : CancellableEvent()
class PlayerAttackBlockEvent(val player: ServerPlayer, val pos: BlockPos, val face: Direction) : CancellableEvent()
class PlayerAttackEntityEvent(val player: ServerPlayer, val entity: Entity) : CancellableEvent()

// Blocks
class BlockBreakEvent(val player: ServerPlayer, val pos: BlockPos, val state: BlockState) : CancellableEvent()
class BlockBrokenEvent(val player: ServerPlayer, val pos: BlockPos, val state: BlockState) : GameEvent
/** @param progress share of the block mined per tick, can be changed. 0 stops mining */
class BlockMiningEvent(val player: ServerPlayer, val pos: BlockPos, val state: BlockState, var progress: Float) : GameEvent
class BlockPlaceEvent(val player: ServerPlayer, val pos: BlockPos, val state: BlockState, val item: ItemStack) : CancellableEvent()

/** A falling block is about to become a block again */
class FallingBlockLandEvent(val entity: FallingBlockEntity, val pos: BlockPos) : CancellableEvent()

/** Fluid at [pos] is about to flow on */
class FluidSpreadEvent(val level: ServerLevel, val pos: BlockPos) : CancellableEvent()

/** Loot that fills a chest or another container. @param items can be changed */
class LootGenerateEvent(val level: ServerLevel, val items: MutableList<ItemStack>) : GameEvent

/** @param blocks can be changed */
class ExplosionEvent(val level: ServerLevel, val source: Entity?, val center: Vec3, val blocks: MutableList<BlockPos>) : CancellableEvent()

// Entities
/** @param amount before armor, can be changed */
class EntityDamageEvent(val entity: LivingEntity, val source: DamageSource, var amount: Float) : CancellableEvent()
class EntityHealEvent(val entity: LivingEntity, var amount: Float) : CancellableEvent()

/** Can be cancelled, the entity stays alive if its health was raised */
class EntityDeathEvent(val entity: LivingEntity, val source: DamageSource) : CancellableEvent()
/** Every time the game builds the death message, also for pets and named mobs. @param message can be changed */
class DeathMessageEvent(val entity: LivingEntity, var message: Component) : GameEvent
class EntityDiedEvent(val entity: LivingEntity, val source: DamageSource) : GameEvent

/** Only for new entities, not when loaded with a chunk */
class EntitySpawnEvent(val level: ServerLevel, val entity: Entity) : CancellableEvent()
class ItemMergeEvent(val entity: ItemEntity, val other: ItemEntity) : CancellableEvent()
