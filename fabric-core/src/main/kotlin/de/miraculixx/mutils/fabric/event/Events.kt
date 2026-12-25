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
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.resources.ResourceKey
import net.minecraft.world.level.chunk.LevelChunk
import net.minecraft.world.level.storage.loot.LootTable
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.level.portal.TeleportTransition
import net.minecraft.world.phys.Vec3
import kotlin.time.Duration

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
/** A nether or end portal. Set [transition] to null to stay */
class PortalEvent(val entity: Entity, val from: ServerLevel, var transition: TeleportTransition?) : GameEvent
class PlayerTeleportEvent(val player: ServerPlayer, val level: ServerLevel, val to: Vec3) : CancellableEvent()
class PlayerSneakEvent(val player: ServerPlayer, val sneaking: Boolean) : GameEvent
class PlayerSwapHandsEvent(val player: ServerPlayer) : CancellableEvent()
class PlayerSelectSlotEvent(val player: ServerPlayer, val from: Int, val to: Int) : CancellableEvent()
class PlayerDropItemEvent(val player: ServerPlayer, val item: ItemStack) : CancellableEvent()
class PlayerPickupItemEvent(val player: ServerPlayer, val entity: ItemEntity) : CancellableEvent()
class PlayerConsumeEvent(val player: ServerPlayer, val item: ItemStack) : CancellableEvent()
class PlayerAdvancementEvent(val player: ServerPlayer, val advancement: AdvancementHolder) : GameEvent
class PlayerPickupExperienceEvent(val player: ServerPlayer, val orb: ExperienceOrb) : CancellableEvent()

/** The player glides like with an elytra if [allowed] */
class PlayerGlideEvent(val player: ServerPlayer) : GameEvent {
    var allowed = false
}

/** Most items in one slot of the own inventory */
class StackLimitEvent(val player: ServerPlayer, var limit: Int) : GameEvent

/** Canceled: the player is not kicked for floating in the air */
class PlayerFloatEvent(val player: ServerPlayer) : CancellableEvent()

/** Any change of a slot in the own inventory: pickup, crafting, moving items from a chest, commands. [item] is a copy. Changes of the inventory here do not reach the client, make them in the next tick */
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

/** Drops of a block, broken by a player, an explosion or anything else. @param entity who broke it, if known. @param items can be changed */
class BlockDropsEvent(val level: ServerLevel, val pos: BlockPos, val state: BlockState, val entity: Entity?, val items: MutableList<ItemStack>) : GameEvent

/** Fluid at [pos] is about to flow on */
class FluidSpreadEvent(val level: ServerLevel, val pos: BlockPos) : CancellableEvent()

/** Fire at [pos] spreads or burns blocks, or lava sets something on fire. Canceled: fire stays as it is */
class FireSpreadEvent(val level: ServerLevel, val pos: BlockPos) : CancellableEvent()

/** Loot that fills a chest or another container. @param items can be changed */
class LootGenerateEvent(val level: ServerLevel, val items: MutableList<ItemStack>) : GameEvent

/** @param blocks can be changed */
class ExplosionEvent(val level: ServerLevel, val source: Entity?, val center: Vec3, val blocks: MutableList<BlockPos>) : CancellableEvent()

// Entities
/** @param amount before armor, can be changed */
class EntityDamageEvent(val entity: LivingEntity, val source: DamageSource, var amount: Float) : CancellableEvent()
/** @param table loot table of the death drops, can be changed. null drops nothing */
class EntityLootEvent(val entity: LivingEntity, var table: ResourceKey<LootTable>?) : GameEvent

/** Experience a dying entity drops, only when it drops some. @param amount can be changed */
class EntityExperienceEvent(val entity: LivingEntity, val killer: Entity?, var amount: Int) : GameEvent

/** A potion effect was added, changed or [removed] */
class EntityEffectEvent(val entity: LivingEntity, val effect: MobEffectInstance, val removed: Boolean) : GameEvent

class EntityHealEvent(val entity: LivingEntity, var amount: Float) : CancellableEvent()

/** Can be cancelled, the entity stays alive if its health was raised */
class EntityDeathEvent(val entity: LivingEntity, val source: DamageSource) : CancellableEvent()
/** Every time the game builds the death message, also for pets and named mobs. @param message can be changed */
class DeathMessageEvent(val entity: LivingEntity, var message: Component) : GameEvent
class EntityDiedEvent(val entity: LivingEntity, val source: DamageSource) : GameEvent

/** Only for new entities, not when loaded with a chunk */
class EntitySpawnEvent(val level: ServerLevel, val entity: Entity) : CancellableEvent() {
    /** With [cancelled]: the game thinks the entity spawned, so it does not try again. Use it when another entity takes its place */
    var replaced = false
}
class ItemMergeEvent(val entity: ItemEntity, val other: ItemEntity) : CancellableEvent()

// Levels
/** Also for new chunks */
class ChunkLoadEvent(val level: ServerLevel, val chunk: LevelChunk) : GameEvent

// Between MUtils mods. Only called by the mods, never by the game. Lets MChallenge and MTimer start and stop each other when both are installed
/** @param running false for paused and stopped. @param deathsCount false when players just respawn, the timer ignores its death rules then */
class ChallengeStatusEvent(val running: Boolean, val deathsCount: Boolean = true) : GameEvent
/** Only the global timer, never personal ones */
class TimerStatusEvent(val running: Boolean) : GameEvent
/**
 * A challenge makes the global timer its countdown, called every second. The end of it belongs to the challenge, the timer does nothing at 0.
 * @param time zero hides the timer while there is nothing to count, null gives it back with its old time
 */
class TimerSyncEvent(val time: Duration?) : GameEvent
