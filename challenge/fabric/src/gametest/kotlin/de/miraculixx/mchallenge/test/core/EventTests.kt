package de.miraculixx.mchallenge.test.core

import de.miraculixx.mchallenge.test.*
import de.miraculixx.mutils.fabric.ServerScope
import de.miraculixx.mutils.fabric.event.*
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps
import net.fabricmc.fabric.api.gametest.v1.GameTest
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.network.HashedStack
import net.minecraft.network.protocol.game.*
import net.minecraft.resources.Identifier
import net.minecraft.server.network.ServerGamePacketListenerImpl
import net.minecraft.util.Prediction
import net.minecraft.world.InteractionHand
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ExperienceOrb
import net.minecraft.world.entity.item.FallingBlockEntity
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.player.Input
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.ChestBlockEntity
import net.minecraft.world.level.gamerules.GameRules
import net.minecraft.world.level.storage.loot.BuiltInLootTables
import net.minecraft.network.chat.Component
import net.minecraft.world.level.portal.TeleportTransition
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3

/** One test for each mixin and the Fabric events we pass on */
class EventTests {
    @GameTest
    fun brokenListenerDoesNotStopOthers(helper: GameTestHelper) {
        val bus = EventBus()
        var called = 0
        val player = helper.player()
        bus.listen<PlayerJoinEvent> { error("expected by the test") }
        val second = bus.listen<PlayerJoinEvent> { called++ }
        bus.call(PlayerJoinEvent(player))
        second.unregister()
        bus.call(PlayerJoinEvent(player))
        checkEquals(1, called, "calls")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun joinQuitRespawn(helper: GameTestHelper) {
        checkEquals(1, helper.recording<PlayerJoinEvent> { helper.player().also { p ->
            p.health = 0f
            checkEquals(1, helper.recording<PlayerRespawnEvent> { helper.level.server.playerList.respawn(p, false, Entity.RemovalReason.KILLED) }.size, "respawn")
        } }.size, "join")
        helper.succeed()
    }

    @GameTest
    fun move(helper: GameTestHelper) {
        val player = helper.player()
        // Only one move per tick is allowed
        val received = ServerGamePacketListenerImpl::class.java.getDeclaredField("receivedPositionThisTick").apply { isAccessible = true }
        helper.cancelling<PlayerMoveEvent>({
            received.setBoolean(player.connection, false)
            val to = player.position().add(0.2, 0.0, 0.0)
            player.connection.handleMovePlayer(ServerboundMovePlayerPacket.Pos(to, true, false))
        }) { cancelled, events ->
            checkEquals(1, events.size, "events")
            checkEquals(!cancelled, player.position() == events.single().to, "moved")
            (1..20).forEach { runCatching { player.connection.handleAcceptTeleportPacket(ServerboundAcceptTeleportationPacket(it, player.x, player.y, player.z, 0f, 0f)) } }
        }
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun teleport(helper: GameTestHelper) {
        val player = helper.player()
        val start = player.position()
        val target = start.add(0.0, 5.0, 0.0)
        helper.cancelling<PlayerTeleportEvent>({
            player.teleport(TeleportTransition(helper.level, target, Vec3.ZERO, 0f, 0f, TeleportTransition.DO_NOTHING))
        }) { cancelled, events ->
            checkEquals(1, events.size, "events")
            checkEquals(if (cancelled) start else target, player.position(), "position")
        }
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun sneak(helper: GameTestHelper) {
        val player = helper.player()
        fun input(shift: Boolean) = player.connection.handlePlayerInput(ServerboundPlayerInputPacket(Input(false, false, false, false, false, shift, false)))
        val events = helper.recording<PlayerSneakEvent> {
            input(true)
            input(true)
            input(false)
        }
        checkEquals(listOf(true, false), events.map { it.sneaking }, "sneaking")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun swapHands(helper: GameTestHelper) {
        val player = helper.player()
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack(Items.STONE))
        helper.cancelling<PlayerSwapHandsEvent>({
            player.connection.handlePlayerAction(ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN))
        }) { cancelled, events ->
            checkEquals(1, events.size, "events")
            checkEquals(!cancelled, player.offhandItem.`is`(Items.STONE), "swapped")
        }
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun selectSlot(helper: GameTestHelper) {
        val player = helper.player()
        helper.cancelling<PlayerSelectSlotEvent>({ player.connection.handleSetCarriedItem(ServerboundSetCarriedItemPacket(4)) }) { cancelled, events ->
            checkEquals(1, events.size, "events")
            checkEquals(if (cancelled) 0 else 4, player.inventory.selectedSlot, "slot")
        }
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun click(helper: GameTestHelper) {
        val player = helper.player()
        player.inventory.setItem(0, ItemStack(Items.STONE, 3))
        helper.cancelling<InventoryClickEvent>({
            val menu = player.containerMenu
            player.connection.handleContainerClick(
                ServerboundContainerClickPacket(menu.containerId, menu.stateId, 36, 0, ContainerInput.PICKUP, Int2ObjectMaps.emptyMap(), HashedStack.EMPTY)
            )
        }) { cancelled, events ->
            checkEquals(36, events.single().slot, "slot")
            checkEquals(if (cancelled) 0 else 3, player.containerMenu.carried.count, "carried")
        }
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun drop(helper: GameTestHelper) {
        val player = helper.player()
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack(Items.STONE, 3))
        helper.cancelling<PlayerDropItemEvent>({ player.drop(true) }) { cancelled, events ->
            checkEquals(1, events.size, "events")
            checkEquals(if (cancelled) 3 else 0, player.inventory.countItem(Items.STONE), "kept")
        }
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun cancelledDropWithFullInventoryLosesNothing(helper: GameTestHelper) {
        val player = helper.player()
        (0 until 36).forEach { player.inventory.setItem(it, ItemStack(Items.DIRT, 64)) }
        player.inventory.setItem(0, ItemStack(Items.STONE, 62))
        var dropped: ItemEntity? = null
        helper.recording<PlayerDropItemEvent>(true) { dropped = player.drop(ItemStack(Items.STONE, 5), true, Prediction.SERVER_ONLY) }
        checkEquals(64, player.inventory.countItem(Items.STONE), "kept")
        checkEquals(3, dropped?.item?.count, "dropped")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun pickup(helper: GameTestHelper) {
        val player = helper.player()
        val item = ItemEntity(helper.level, player.x, player.y, player.z, ItemStack(Items.STONE, 2)).apply { setNoPickUpDelay() }
        helper.cancelling<PlayerPickupItemEvent>({ item.playerTouch(player) }) { cancelled, events ->
            checkEquals(1, events.size, "events")
            checkEquals(if (cancelled) 0 else 2, player.inventory.countItem(Items.STONE), "picked up")
        }
        (0 until 36).forEach { player.inventory.setItem(it, ItemStack(Items.DIRT, 64)) }
        val second = ItemEntity(helper.level, player.x, player.y, player.z, ItemStack(Items.STONE)).apply { setNoPickUpDelay() }
        checkEquals(0, helper.recording<PlayerPickupItemEvent> { second.playerTouch(player) }.size, "events with a full inventory")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest(maxTicks = 100)
    fun merge(helper: GameTestHelper) {
        val pos = helper.absoluteVec(Vec3(1.5, 1.0, 1.5))
        val items = listOf(1, 2).map { ItemEntity(helper.level, pos.x, pos.y, pos.z, ItemStack(Items.STONE), 0.0, 0.0, 0.0).also { e ->
            e.isNoGravity = true
            helper.level.addFreshEntity(e)
        } }
        val events = ArrayList<ItemMergeEvent>()
        val listener = ServerScope.of(helper.level.server)!!.events.listen<ItemMergeEvent> {
            if (it.entity in items) {
                events.add(it)
                it.cancelled = true
            }
        }
        helper.runAfterDelay(60) {
            listener.unregister()
            check(events.isNotEmpty(), "no event")
            check(items.all { it.isAlive && it.item.count == 1 }, "merged although cancelled")
            items.forEach { it.discard() }
            helper.succeed()
        }
    }

    @GameTest
    fun consume(helper: GameTestHelper) {
        val player = helper.player()
        val complete = LivingEntity::class.java.getDeclaredMethod("completeUsingItem").apply { isAccessible = true }
        helper.cancelling<PlayerConsumeEvent>({
            player.foodData.foodLevel = 10
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack(Items.APPLE, 2))
            player.startUsingItem(InteractionHand.MAIN_HAND)
            complete.invoke(player)
        }) { cancelled, events ->
            checkEquals(1, events.size, "events")
            checkEquals(if (cancelled) 2 else 1, player.mainHandItem.count, "apples")
            checkEquals(false, player.isUsingItem, "still eating")
        }
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun advancement(helper: GameTestHelper) {
        val player = helper.player()
        val advancement = helper.level.server.advancements.get(Identifier.withDefaultNamespace("story/root"))!!
        val events = helper.recording<PlayerAdvancementEvent> {
            advancement.value().criteria().keys.forEach { player.advancements.award(advancement, it) }
        }
        checkEquals(listOf(advancement), events.map { it.advancement }.filter { it.id() == advancement.id() }, "advancements")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun place(helper: GameTestHelper) {
        val player = helper.player()
        val floor = helper.absolutePos(BlockPos(3, 0, 3))
        helper.level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState())
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack(Items.DIRT, 2))
        helper.cancelling<BlockPlaceEvent>({
            val hit = BlockHitResult(Vec3.atCenterOf(floor).add(0.0, 0.5, 0.0), Direction.UP, floor, false)
            player.gameMode.useItemOn(player, helper.level, player.mainHandItem, InteractionHand.MAIN_HAND, hit)
        }) { cancelled, events ->
            checkEquals(floor.above(), events.single().pos, "position")
            checkEquals(!cancelled, helper.level.getBlockState(floor.above()).`is`(Blocks.DIRT), "placed")
            checkEquals(if (cancelled) 2 else 1, player.mainHandItem.count, "blocks left")
        }
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun breakBlock(helper: GameTestHelper) {
        val player = helper.player()
        val pos = helper.absolutePos(BlockPos(3, 1, 3))
        helper.level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState())
        helper.cancelling<BlockBreakEvent>({ player.gameMode.destroyBlock(pos) }) { cancelled, events ->
            checkEquals(1, events.size, "events")
            checkEquals(cancelled, helper.level.getBlockState(pos).`is`(Blocks.DIRT), "still there")
        }
        helper.level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState())
        checkEquals(1, helper.recording<BlockBrokenEvent> { player.gameMode.destroyBlock(pos) }.size, "broken")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun interact(helper: GameTestHelper) {
        val player = helper.player()
        val pos = helper.absolutePos(BlockPos(3, 1, 3))
        val hit = BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)
        checkEquals(1, helper.recording<PlayerUseBlockEvent> { player.gameMode.useItemOn(player, helper.level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit) }.size, "use block")
        checkEquals(1, helper.recording<PlayerUseItemEvent> { player.gameMode.useItem(player, helper.level, ItemStack(Items.SNOWBALL), InteractionHand.MAIN_HAND) }.size, "use item")
        val pig = helper.spawn(EntityTypes.PIG, BlockPos(2, 1, 2))
        helper.cancelling<PlayerAttackEntityEvent>({ player.attack(pig) }) { cancelled, events ->
            checkEquals(1, events.size, "attack")
            checkEquals(cancelled, pig.health == pig.maxHealth, "unhurt")
        }
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun explosion(helper: GameTestHelper) {
        val pos = helper.absolutePos(BlockPos(3, 2, 3))
        helper.cancelling<ExplosionEvent>({
            helper.level.setBlockAndUpdate(pos.east(), Blocks.DIRT.defaultBlockState())
            helper.level.explode(null, pos.x + 0.5, pos.y + 0.5, pos.z + 0.5, 1.5f, Level.ExplosionInteraction.TNT)
        }) { cancelled, events ->
            check(pos.east() in events.single().blocks, "block missing")
            checkEquals(cancelled, helper.level.getBlockState(pos.east()).`is`(Blocks.DIRT), "still there")
        }
        val bus = ServerScope.of(helper.level.server)!!.events
        val listener = bus.listen<ExplosionEvent> { it.blocks.clear() }
        helper.level.setBlockAndUpdate(pos.east(), Blocks.DIRT.defaultBlockState())
        helper.level.explode(null, pos.x + 0.5, pos.y + 0.5, pos.z + 0.5, 1.5f, Level.ExplosionInteraction.TNT)
        listener.unregister()
        check(helper.level.getBlockState(pos.east()).`is`(Blocks.DIRT), "block list is ignored")
        helper.succeed()
    }

    @GameTest
    fun damage(helper: GameTestHelper) {
        val pig = helper.spawn(EntityTypes.PIG, BlockPos(2, 1, 2))
        fun source(): DamageSource = helper.level.damageSources().generic()
        helper.cancelling<EntityDamageEvent>({
            pig.health = 10f
            pig.resetCooldown()
            pig.hurtServer(helper.level, source(), 2f)
        }) { cancelled, events ->
            checkEquals(1, events.size, "events")
            checkEquals(if (cancelled) 10f else 8f, pig.health, "health")
        }
        val listener = ServerScope.of(helper.level.server)!!.events.listen<EntityDamageEvent> { if (it.entity === pig) it.amount *= 3 }
        pig.health = 10f
        pig.resetCooldown()
        pig.hurtServer(helper.level, source(), 2f)
        listener.unregister()
        checkEquals(4f, pig.health, "health with changed damage")
        helper.succeed()
    }

    @GameTest
    fun heal(helper: GameTestHelper) {
        val pig = helper.spawn(EntityTypes.PIG, BlockPos(2, 1, 2))
        helper.cancelling<EntityHealEvent>({
            pig.health = 5f
            pig.heal(2f)
        }) { cancelled, events ->
            checkEquals(1, events.size, "events")
            checkEquals(if (cancelled) 5f else 7f, pig.health, "health")
        }
        helper.succeed()
    }

    @GameTest
    fun death(helper: GameTestHelper) {
        val pig = helper.spawn(EntityTypes.PIG, BlockPos(2, 1, 2))
        val listener = ServerScope.of(helper.level.server)!!.events.listen<EntityDeathEvent> {
            it.entity.health = 5f
            it.cancelled = true
        }
        pig.hurtServer(helper.level, helper.level.damageSources().generic(), 100f)
        listener.unregister()
        checkEquals(5f, pig.health, "health")
        pig.resetCooldown()
        checkEquals(1, helper.recording<EntityDiedEvent> { pig.hurtServer(helper.level, helper.level.damageSources().generic(), 100f) }.size, "died")
        helper.succeed()
    }

    @GameTest
    fun spawn(helper: GameTestHelper) {
        val pos = helper.absoluteVec(Vec3(2.0, 1.0, 2.0))
        helper.cancelling<EntitySpawnEvent>({
            helper.level.addFreshEntity(ItemEntity(helper.level, pos.x, pos.y, pos.z, ItemStack(Items.EMERALD)))
        }) { cancelled, events ->
            checkEquals(1, events.size, "events")
            checkEquals(cancelled, helper.level.getEntity(events.single().entity.uuid) == null, "missing")
        }
        val listener = ServerScope.of(helper.level.server)!!.events.listen<EntitySpawnEvent> {
            it.cancelled = true
            it.replaced = true
        }
        val item = ItemEntity(helper.level, pos.x, pos.y, pos.z, ItemStack(Items.EMERALD))
        check(helper.level.addFreshEntity(item), "replaced counts as spawned")
        listener.unregister()
        check(helper.level.getEntity(item.uuid) == null, "replaced entity is not there")
        helper.succeed()
    }

    @GameTest
    fun experience(helper: GameTestHelper) {
        val player = helper.player()
        fun kill(): List<ExperienceOrb> {
            val zombie = helper.spawn(EntityTypes.ZOMBIE, BlockPos(2, 1, 2))
            zombie.hurtServer(helper.level, helper.level.damageSources().playerAttack(player), 1000f)
            return helper.level.getEntitiesOfClass(ExperienceOrb::class.java, zombie.boundingBox.inflate(3.0)).also { list -> list.forEach { it.discard() } }
        }
        val events = helper.recording<EntityExperienceEvent> { check(kill().isNotEmpty(), "normal experience") }
        check(events.single().amount > 0 && events.single().killer == player, "amount and killer in the event")
        val listener = ServerScope.of(helper.level.server)!!.events.listen<EntityExperienceEvent> { it.amount = 0 }
        val orbs = kill()
        listener.unregister()
        checkEquals(0, orbs.size, "orbs without experience")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun pickupExperience(helper: GameTestHelper) {
        val player = helper.player()
        helper.cancelling<PlayerPickupExperienceEvent>({
            player.takeXpDelay = 0
            player.totalExperience = 0
            val orb = ExperienceOrb(helper.level, player.x, player.y, player.z, 5)
            helper.level.addFreshEntity(orb)
            orb.playerTouch(player)
            orb.discard()
        }) { cancelled, events ->
            checkEquals(1, events.size, "events")
            checkEquals(if (cancelled) 0 else 5, player.totalExperience, "experience")
        }
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun inventoryChange(helper: GameTestHelper) {
        val player = helper.player()
        val events = helper.recording<InventoryChangeEvent> {
            player.inventory.add(ItemStack(Items.EMERALD))
            player.inventoryMenu.broadcastChanges()
        }
        check(events.any { it.item.`is`(Items.EMERALD) }, "no event for the emerald: ${events.map { it.item }}")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun mining(helper: GameTestHelper) {
        val player = helper.player()
        val pos = helper.absolutePos(BlockPos(2, 1, 2))
        helper.level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState())
        val state = helper.level.getBlockState(pos)
        val events = helper.recording<BlockMiningEvent> { check(state.getDestroyProgress(player, helper.level, pos) > 0f, "normal progress") }
        checkEquals(pos, events.single().pos, "position")
        val listener = ServerScope.of(helper.level.server)!!.events.listen<BlockMiningEvent> { it.progress = 0f }
        val progress = state.getDestroyProgress(player, helper.level, pos)
        listener.unregister()
        checkEquals(0f, progress, "changed progress")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest(maxTicks = 100)
    fun fallingBlockLand(helper: GameTestHelper) {
        val events = ArrayList<FallingBlockLandEvent>()
        val listener = ServerScope.of(helper.level.server)!!.events.listen<FallingBlockLandEvent> {
            events.add(it)
            if (events.size == 1) it.cancelled = true
        }
        val first = helper.absolutePos(BlockPos(1, 4, 1))
        val second = helper.absolutePos(BlockPos(3, 4, 3))
        FallingBlockEntity.fall(helper.level, first, Blocks.SAND.defaultBlockState())
        helper.runAfterDelay(20) { FallingBlockEntity.fall(helper.level, second, Blocks.SAND.defaultBlockState()) }
        helper.succeedWhen {
            check(events.size == 2, "landed ${events.size}")
            listener.unregister()
            check(helper.level.getBlockState(events[0].pos).isAir, "cancelled block was placed")
            check(helper.level.getBlockState(events[1].pos).`is`(Blocks.SAND), "block was not placed")
        }
    }

    @GameTest
    fun fluidSpread(helper: GameTestHelper) {
        val pos = helper.absolutePos(BlockPos(2, 1, 2))
        val around = Direction.entries.filter { it != Direction.UP }.map { pos.relative(it) }
        helper.cancelling<FluidSpreadEvent>({
            around.forEach { helper.level.setBlock(it, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS) }
            helper.level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS)
            helper.level.getFluidState(pos).tick(helper.level, pos, helper.level.getBlockState(pos))
        }) { cancelled, events ->
            checkEquals(pos, events.firstOrNull()?.pos, "position")
            checkEquals(cancelled, around.all { helper.level.getFluidState(it).isEmpty }, "no water around it")
        }
        around.plus(pos).forEach { helper.level.setBlock(it, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS) }
        helper.succeed()
    }

    @GameTest
    fun fireSpread(helper: GameTestHelper) {
        val pos = helper.absolutePos(BlockPos(2, 1, 2))
        val rules = helper.level.server.gameRules
        val radius = rules.get(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER)
        rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, -1, helper.level.server)
        try {
            listOf(true, false).forEach { cancel ->
                var spread = true
                val events = helper.recording<FireSpreadEvent>(cancel) { spread = helper.level.canSpreadFireAround(pos) }
                checkEquals(pos, events.firstOrNull()?.pos, "position")
                checkEquals(!cancel, spread, "fire spreads")
            }
        } finally {
            rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, radius, helper.level.server)
        }
        helper.succeed()
    }

    @GameTest
    fun lootGenerate(helper: GameTestHelper) {
        val pos = helper.absolutePos(BlockPos(2, 1, 2))
        fun open(): List<ItemStack> {
            helper.level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())
            helper.level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState())
            val chest = helper.level.getBlockEntity(pos) as ChestBlockEntity
            chest.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON, 1L)
            chest.unpackLootTable(null)
            return (0 until chest.containerSize).map { chest.getItem(it) }.filterNot { it.isEmpty }
        }
        val events = helper.recording<LootGenerateEvent> { check(open().isNotEmpty(), "normal loot") }
        check(events.single().items.isNotEmpty(), "items in the event")
        val listener = ServerScope.of(helper.level.server)!!.events.listen<LootGenerateEvent> { it.items.clear() }
        val loot = open()
        listener.unregister()
        checkEquals(emptyList(), loot, "cleared loot")
        helper.setBlock(BlockPos(2, 1, 2), Blocks.AIR)
        helper.succeed()
    }

    @GameTest
    fun deathMessage(helper: GameTestHelper) {
        val pig = helper.spawn(EntityTypes.PIG, BlockPos(2, 1, 2))
        val events = helper.recording<DeathMessageEvent> { pig.combatTracker.deathMessage }
        checkEquals(pig, events.single().entity, "entity")
        val listener = ServerScope.of(helper.level.server)!!.events.listen<DeathMessageEvent> { it.message = Component.literal("changed") }
        val message = pig.combatTracker.deathMessage.string
        listener.unregister()
        checkEquals("changed", message, "message")
        helper.succeed()
    }

    @GameTest
    fun glide(helper: GameTestHelper) {
        val player = helper.player()
        player.snapTo(player.x, player.y + 20, player.z)
        player.setOnGround(false)
        check(helper.recording<PlayerGlideEvent> { check(!player.tryToStartFallFlying(), "glides without elytra") }.isNotEmpty(), "no glide event")
        val listener = ServerScope.of(helper.level.server)!!.events.listen<PlayerGlideEvent> { it.allowed = true }
        check(player.tryToStartFallFlying(), "does not glide when allowed")
        LivingEntity::class.java.getDeclaredMethod("updateFallFlying").apply { isAccessible = true }.invoke(player)
        listener.unregister()
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun stackLimit(helper: GameTestHelper) {
        val player = helper.player()
        val listener = ServerScope.of(helper.level.server)!!.events.listen<StackLimitEvent> { it.limit = 16 }
        player.inventory.add(ItemStack(Items.COBBLESTONE, 40))
        listener.unregister()
        val counts = player.inventory.nonEquipmentItems.filterNot { it.isEmpty }.map { it.count }
        checkEquals(listOf(16, 16, 8), counts, "stacks")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun floating(helper: GameTestHelper) {
        val player = helper.player()
        val method = ServerGamePacketListenerImpl::class.java.getDeclaredMethod("getMaximumFlyingTicks", Entity::class.java).apply { isAccessible = true }
        val allowed = helper.recording<PlayerFloatEvent>(true) { checkEquals(Int.MAX_VALUE, method.invoke(player.connection, player), "allowed ticks") }
        checkEquals(1, allowed.size, "events")
        check((method.invoke(player.connection, player) as Int) < Int.MAX_VALUE, "normal ticks")
        helper.remove(player)
        helper.succeed()
    }

    @GameTest
    fun blockDrops(helper: GameTestHelper) {
        val pos = helper.absolutePos(BlockPos(2, 1, 2))
        val state = Blocks.OAK_LOG.defaultBlockState()
        val events = helper.recording<BlockDropsEvent> { check(Block.getDrops(state, helper.level, pos, null, null, ItemStack.EMPTY).isNotEmpty(), "normal drops") }
        checkEquals(pos, events.single().pos, "position")
        val listener = ServerScope.of(helper.level.server)!!.events.listen<BlockDropsEvent> { it.items.clear() }
        val drops = Block.getDrops(state, helper.level, pos, null, null, ItemStack.EMPTY)
        listener.unregister()
        checkEquals(emptyList(), drops, "cleared drops")
        helper.succeed()
    }

    @GameTest
    fun entityLoot(helper: GameTestHelper) {
        fun kill(): List<ItemEntity> {
            val pig = helper.spawn(EntityTypes.PIG, BlockPos(2, 1, 2))
            pig.hurtServer(helper.level, helper.level.damageSources().generic(), 100f)
            return helper.level.getEntitiesOfClass(ItemEntity::class.java, pig.boundingBox.inflate(3.0)).also { list -> list.forEach { it.discard() } }
        }
        val events = helper.recording<EntityLootEvent> { check(kill().isNotEmpty(), "normal loot") }
        check(events.single().table != null, "table in the event")
        val listener = ServerScope.of(helper.level.server)!!.events.listen<EntityLootEvent> { it.table = null }
        val loot = kill()
        listener.unregister()
        checkEquals(0, loot.size, "loot without table")
        helper.succeed()
    }

    @GameTest
    fun effect(helper: GameTestHelper) {
        val pig = helper.spawn(EntityTypes.PIG, BlockPos(2, 1, 2))
        val events = helper.recording<EntityEffectEvent> {
            pig.addEffect(MobEffectInstance(MobEffects.SPEED, 100))
            pig.removeAllEffects()
        }
        checkEquals(listOf(false, true), events.map { it.removed }, "added, removed")
        helper.succeed()
    }

    @GameTest(maxTicks = 200)
    fun chunkLoad(helper: GameTestHelper) {
        val events = ArrayList<ChunkLoadEvent>()
        val listener = ServerScope.of(helper.level.server)!!.events.listen<ChunkLoadEvent> { events.add(it) }
        val x = 20000 + (0..1000).random()
        helper.level.getChunk(x, x)
        helper.succeedWhen {
            check(events.any { it.chunk.pos.x == x && it.chunk.pos.z == x }, "no event for the chunk")
            listener.unregister()
        }
    }

    private fun LivingEntity.resetCooldown() {
        damageCooldownTime = 0
    }
}
