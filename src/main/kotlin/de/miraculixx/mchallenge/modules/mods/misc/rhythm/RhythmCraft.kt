package de.miraculixx.mchallenge.modules.mods.misc.rhythm

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent
import de.miraculixx.challenge.api.modules.challenges.Challenge
import de.miraculixx.kpaper.event.listen
import de.miraculixx.kpaper.event.register
import de.miraculixx.kpaper.event.unregister
import de.miraculixx.kpaper.extensions.onlinePlayers
import de.miraculixx.kpaper.extensions.worlds
import de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity.ActorRegistry
import de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity.RMob
import de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity.RPlayer
import de.miraculixx.mchallenge.modules.mods.misc.rhythm.telegraph.DisplayTelegraph
import de.miraculixx.mchallenge.modules.mods.misc.rhythm.input.RAction
import org.bukkit.GameMode
import org.bukkit.Input
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.block.BlockFace
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.craftbukkit.inventory.CraftItemStack
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.Cancellable
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockDamageEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityShootBowEvent
import org.bukkit.event.player.PlayerInputEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.CrossbowMeta
import java.util.*

class RhythmCraft : Challenge {
    private val settings = RhythmSettings()
    private val context = RhythmContext(settings)
    private val players = mutableMapOf<UUID, RPlayer>()
    private val actors = ActorRegistry(context)
    private val bar = RhythmBar(settings.beatPeriod)
    private val clock = RhythmClock(settings, bar::render, ::onBeat)

    // Static values
    private val alwaysEdible = setOf(Material.CHORUS_FRUIT, Material.GOLDEN_APPLE, Material.ENCHANTED_GOLDEN_APPLE, Material.HONEY_BOTTLE)
    private val isArrow = setOf(Material.ARROW, Material.SPECTRAL_ARROW, Material.TIPPED_ARROW)
    private val isShootable = isArrow + setOf(Material.FIREWORK_ROCKET)

    /** Cardinal directions in yaw order - index 0 is yaw 0. */
    private val faces = listOf(BlockFace.SOUTH, BlockFace.WEST, BlockFace.NORTH, BlockFace.EAST)

    override fun start(): Boolean {
        worlds.forEach { world ->
            DisplayTelegraph.sweep(world)
            world.livingEntities.forEach { actors.register(it) }
        }
        onlinePlayers.forEach { p ->
            if (p.gameMode == GameMode.CREATIVE || p.gameMode == GameMode.SPECTATOR) return@forEach
            players[p.uniqueId] = RPlayer(p).apply { onSpawn() }
            if (!settings.patientMode) bar.show(p)
        }
        clock.start()
        return true
    }

    override fun stop() {
        clock.stop()
        actors.clear()
        context.projectiles.clear()
        players.forEach { (_, player) -> player.stop() }
        players.clear()
        onlinePlayers.forEach { p -> bar.hide(p) }
    }

    override fun register() {
        players.forEach { (_, player) -> player.onSpawn() }
        clock.start()
        onMove.register()
        onInput.register()
        onJoin.register()
        onQuit.register()
        onEntityAdd.register()
        onEntityRemove.register()
        onBlockDamage.register()
        onBlockBreak.register()
        onBlockPlace.register()
        onShoot.register()
        onInteract.register()
        onHit.register()
    }

    override fun unregister() {
        clock.stop()
        players.forEach { (_, player) -> player.stop() }
        onMove.unregister()
        onInput.unregister()
        onJoin.unregister()
        onQuit.unregister()
        onEntityAdd.unregister()
        onEntityRemove.unregister()
        onBlockDamage.unregister()
        onBlockBreak.unregister()
        onBlockPlace.unregister()
        onShoot.unregister()
        onInteract.unregister()
        onHit.unregister()
    }

    private fun onBeat(beat: Long) {
        bar.press()
        players.forEach { (_, player) -> player.resolve(beat) }
        context.projectiles.beatAll()
        actors.beatAll(beat)
    }

    //
    // Input
    //

    /**
     * Queue [action] for the player behind [event]. Cancels the event and reports the miss
     * when the input was off beat.
     */
    private fun gate(event: Cancellable, player: Player, action: RAction): Boolean {
        val rhythmPlayer = players[player.uniqueId] ?: return true
        val accepted = rhythmPlayer.queue(action, clock.grade(), clock.beat, clock.isLate())
        if (!accepted) {
            event.isCancelled = true
            player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.5f, 0.5f)
            return false
        }
        if (clock.isPatient) clock.requestBeat()
        return true
    }

    /**
     * Raw key state, so walking into a wall still registers as an action. Only a newly
     * pressed direction counts. Holding a key does not act on every beat, and unrelated
     * input changes (sneak, sprint, jump) do not re-fire the held direction.
     */
    private val onInput = listen<PlayerInputEvent>(register = false) {
        val player = it.player
        val rhythmPlayer = players[player.uniqueId] ?: return@listen
        val direction = inputToDirection(player.location.yaw, it.input)
        val previous = rhythmPlayer.lastDirection
        rhythmPlayer.lastDirection = direction
        if (direction == null || direction == previous) return@listen

        val accepted = rhythmPlayer.queue(RAction.Move(direction), clock.grade(), clock.beat, clock.isLate())
        if (!accepted) {
            player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.5f, 0.5f)
            return@listen
        }
        if (clock.isPatient) clock.requestBeat()
    }

    private fun inputToDirection(yaw: Float, input: Input): BlockFace? {
        val offset = when {
            input.isForward && !input.isBackward -> 0
            input.isBackward && !input.isForward -> 2
            input.isLeft && !input.isRight -> -1
            input.isRight && !input.isLeft -> 1
            else -> return null
        }
        val facing = Math.floorMod(Math.round(yaw / 90f), 4)
        return faces[Math.floorMod(facing + offset, 4)]
    }

    /**
     * Catch what is left (e.g. knockback, liquids, pistons)
     */
    private val onMove = listen<PlayerMoveEvent>(register = false) {
        if (it is PlayerTeleportEvent) return@listen
        if (!it.hasChangedBlock()) return@listen
        if (players.containsKey(it.player.uniqueId)) it.isCancelled = true
    }

    //
    // Player actions - still resolved by vanilla, only beat gated
    //

    private val onInteract = listen<PlayerInteractEvent>(register = false) {
        if (it.action.isLeftClick) return@listen
        val item = it.item ?: return@listen
        val player = it.player
        if (!players.containsKey(player.uniqueId)) return@listen
        val material = item.type
        val edible = material.isEdible
        if (!edible && material != Material.CROSSBOW && material != Material.BOW) return@listen
        if (!gate(it, player, RAction.Interact)) return@listen

        when {
            edible -> {
                if (player.foodLevel >= 20 && !alwaysEdible.contains(material)) return@listen
                it.isCancelled = true
                eat(player, it.hand ?: EquipmentSlot.HAND, item)
            }

            material == Material.CROSSBOW -> {
                val meta = item.itemMeta as CrossbowMeta
                if (meta.chargedProjectiles.isEmpty()) {
                    // Load crossbow
                    val arrow = player.inventory.itemInOffHand.takeIf { i -> isShootable.contains(i.type) } ?: player.inventory.find { i -> i != null && isShootable.contains(i.type) }
                    if (arrow != null) {
                        it.isCancelled = true
                        val arrowCopy = arrow.clone().apply { amount = 1 }
                        item.editMeta(CrossbowMeta::class.java) { m -> m.addChargedProjectile(arrowCopy) }
                        arrow.amount--
                    }
                }
            }
            // A bow draws the vanilla way. Only the release is on the beat - see onShoot.
        }
    }

    /**
     * Finish the food in one go instead of over the vanilla use duration. Bukkit has no call
     * for "apply this item's consume effects now", so this goes through the item's own finish
     * handler and hands back whatever it leaves behind - a bowl, a bottle.
     */
    private fun eat(player: Player, hand: EquipmentSlot, item: ItemStack) {
        val stack = (item as? CraftItemStack)?.handle ?: return
        val remainder = stack.finishUsingItem((player.world as CraftWorld).handle, (player as CraftPlayer).handle)
        if (remainder === stack) return
        val leftover = CraftItemStack.asBukkitCopy(remainder)
        if (leftover.type.isAir) return
        if (player.inventory.getItem(hand).type.isAir) player.inventory.setItem(hand, leftover)
        else player.inventory.addItem(leftover).values.forEach { rest -> player.world.dropItem(player.location, rest) }
    }

    private val onBlockPlace = listen<BlockPlaceEvent>(register = false) {
        gate(it, it.player, RAction.Interact)
    }

    /**
     * The dig. A block only comes out on a beat, and only when the held tool would leave
     * something behind - otherwise the punch is refused outright rather than mined down over
     * several beats, which is what makes mining a single timed action.
     */
    private val onBlockDamage = listen<BlockDamageEvent>(register = false) {
        val player = it.player
        val rhythmPlayer = players[player.uniqueId] ?: return@listen
        val block = it.block
        val tool = it.itemInHand
        if (!block.isPreferredTool(tool) && block.getDrops(tool, player).isEmpty()) {
            it.isCancelled = true
            player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.5f, 0.5f)
            return@listen
        }
        if (!gate(it, player, RAction.Interact)) return@listen
        rhythmPlayer.grantBreak(block)
        it.instaBreak = true
    }

    /** Only the break [onBlockDamage] authorised this tick gets through. */
    private val onBlockBreak = listen<BlockBreakEvent>(register = false) {
        val rhythmPlayer = players[it.player.uniqueId] ?: return@listen
        if (!rhythmPlayer.consumeBreak(it.block)) it.isCancelled = true
    }

    /** Mobs fire through [RMob]; a player's bow shot is gated and taken onto the grid instead. */
    private val onShoot = listen<EntityShootBowEvent>(register = false) {
        val shooter = it.entity
        if (shooter !is Player) {
            it.isCancelled = true
            return@listen
        }
        if (!gate(it, shooter, RAction.Interact)) return@listen
        val projectile = it.projectile as? Projectile ?: return@listen
        context.projectiles.adopt(projectile, faces[Math.floorMod(Math.round(shooter.location.yaw / 90f), 4)])
    }

    private val onHit = listen<EntityDamageByEntityEvent>(register = false) {
        val damager = it.damager
        if (damager !is Player) return@listen
        if (!gate(it, damager, RAction.Interact)) return@listen
        val entity = it.entity as? LivingEntity ?: return@listen
        val actor = actors[entity.uniqueId]
        if (actor is RMob) actor.isStunned = true
    }

    //
    // Actor management
    //

    private val onJoin = listen<PlayerJoinEvent>(register = false) {
        val player = it.player
        if (player.gameMode == GameMode.CREATIVE || player.gameMode == GameMode.SPECTATOR) return@listen
        players[player.uniqueId] = RPlayer(player).apply { onSpawn() }
        if (!settings.patientMode) bar.show(player)
    }

    private val onQuit = listen<PlayerQuitEvent>(register = false) {
        val player = it.player
        players.remove(player.uniqueId)?.stop()
        bar.hide(player)
    }

    /** Covers spawning, chunk loading and world changes in one. */
    private val onEntityAdd = listen<EntityAddToWorldEvent>(register = false) {
        val entity = it.entity as? LivingEntity ?: return@listen
        actors.register(entity)
    }

    /** Restores the entity so a chunk unload does not persist `NoAI` to disk. */
    private val onEntityRemove = listen<EntityRemoveFromWorldEvent>(register = false) {
        actors.unregister(it.entity.uniqueId)
    }
}
