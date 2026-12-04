package de.miraculixx.mutils.fabric.event

import de.miraculixx.mutils.fabric.ServerScope
import net.minecraft.advancements.AdvancementHolder
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ExperienceOrb
import net.minecraft.world.entity.item.FallingBlockEntity
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.Vec3

/** Called by the mixins. Boolean results mean "cancelled" */
object MixinHooks {
    private val Entity.server get() = (level() as? ServerLevel)?.server

    @JvmStatic
    fun move(player: ServerPlayer, to: Vec3): Boolean =
        player.position() != to && fire(player.server) { PlayerMoveEvent(player, player.position(), to) }?.cancelled == true

    @JvmStatic
    fun teleport(player: ServerPlayer, level: ServerLevel, to: Vec3) = fire(level.server) { PlayerTeleportEvent(player, level, to) }?.cancelled == true

    @JvmStatic
    fun sneak(player: ServerPlayer, sneaking: Boolean) {
        if (player.isShiftKeyDown != sneaking) fire(player.server) { PlayerSneakEvent(player, sneaking) }
    }

    @JvmStatic
    fun isHidden(player: ServerPlayer) = player.server?.let { ServerScope.of(it) }?.visibility?.isHidden(player) == true

    @JvmStatic
    fun swapHands(player: ServerPlayer) = fire(player.server) { PlayerSwapHandsEvent(player) }?.cancelled == true

    @JvmStatic
    fun selectSlot(player: ServerPlayer, slot: Int): Boolean {
        val from = player.inventory.selectedSlot
        return from != slot && fire(player.server) { PlayerSelectSlotEvent(player, from, slot) }?.cancelled == true
    }

    @JvmStatic
    fun drop(player: ServerPlayer, item: ItemStack) = !item.isEmpty && fire(player.server) { PlayerDropItemEvent(player, item) }?.cancelled == true

    @JvmStatic
    fun pickup(player: ServerPlayer, entity: ItemEntity): Boolean {
        val inventory = player.inventory
        val hasRoom = player.hasInfiniteMaterials() || inventory.freeSlot >= 0 || inventory.getSlotWithRemainingSpace(entity.item) >= 0
        return hasRoom && fire(player.server) { PlayerPickupItemEvent(player, entity) }?.cancelled == true
    }

    @JvmStatic
    fun consume(player: ServerPlayer, item: ItemStack) = fire(player.server) { PlayerConsumeEvent(player, item) }?.cancelled == true

    @JvmStatic
    fun click(player: ServerPlayer, slot: Int, button: Int, input: ContainerInput) =
        fire(player.server) { InventoryClickEvent(player, slot, button, input) }?.cancelled == true

    @JvmStatic
    fun advancement(player: ServerPlayer, advancement: AdvancementHolder) {
        fire(player.server) { PlayerAdvancementEvent(player, advancement) }
    }

    @JvmStatic
    fun place(player: ServerPlayer, pos: BlockPos, state: BlockState, item: ItemStack) =
        fire(player.server) { BlockPlaceEvent(player, pos, state, item) }?.cancelled == true

    @JvmStatic
    fun explode(level: ServerLevel, source: Entity?, center: Vec3, blocks: MutableList<BlockPos>) =
        fire(level.server) { ExplosionEvent(level, source, center, blocks) }?.cancelled == true

    /** @return the new damage, negative if cancelled */
    @JvmStatic
    fun damage(entity: LivingEntity, source: DamageSource, amount: Float): Float {
        val event = fire(entity.server) { EntityDamageEvent(entity, source, amount) } ?: return amount
        return if (event.cancelled) -1f else event.amount.coerceAtLeast(0f)
    }

    /** @return the new amount, 0 if cancelled */
    @JvmStatic
    fun heal(entity: LivingEntity, amount: Float): Float {
        val event = fire(entity.server) { EntityHealEvent(entity, amount) } ?: return amount
        return if (event.cancelled) 0f else event.amount
    }

    @JvmStatic
    fun spawn(level: ServerLevel, entity: Entity) = fire(level.server) { EntitySpawnEvent(level, entity) }?.cancelled == true

    @JvmStatic
    fun merge(entity: ItemEntity, other: ItemEntity) = fire(entity.server) { ItemMergeEvent(entity, other) }?.cancelled == true

    @JvmStatic
    fun pickupExperience(player: ServerPlayer, orb: ExperienceOrb) = fire(player.server) { PlayerPickupExperienceEvent(player, orb) }?.cancelled == true

    @JvmStatic
    fun inventoryChange(player: ServerPlayer, item: ItemStack) {
        fire(player.server) { InventoryChangeEvent(player, item) }
    }

    /** On the client [ClientRules.mining] decides, so a wrong tool does not even start the crack animation */
    @JvmStatic
    fun mining(player: Player, pos: BlockPos, state: BlockState, progress: Float): Float {
        if (player !is ServerPlayer) return if (player.level().isClientSide && ClientRules.mining?.invoke(player, state) == false) 0f else progress
        return fire(player.server) { BlockMiningEvent(player, pos, state, progress) }?.progress ?: progress
    }

    @JvmStatic
    fun land(entity: FallingBlockEntity, pos: BlockPos) = fire(entity.server) { FallingBlockLandEvent(entity, pos) }?.cancelled == true

    @JvmStatic
    fun spread(level: ServerLevel, pos: BlockPos) = fire(level.server) { FluidSpreadEvent(level, pos) }?.cancelled == true

    @JvmStatic
    fun loot(level: ServerLevel, items: MutableList<ItemStack>) {
        fire(level.server) { LootGenerateEvent(level, items) }
    }

    @JvmStatic
    fun deathMessage(entity: LivingEntity, message: Component): Component =
        fire(entity.server) { DeathMessageEvent(entity, message) }?.message ?: message
}

/** Rules the client part of a challenge sets for the own player */
object ClientRules {
    @Volatile
    var mining: ((Player, BlockState) -> Boolean)? = null

    /** true: the client follows a tick rate above normal too */
    @Volatile
    var fasterTicks = false
}
