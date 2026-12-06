package de.miraculixx.mchallenge.fabric.mods.misc

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mutils.fabric.event.*
import de.miraculixx.mutils.fabric.mixin.MannequinAccessor
import net.minecraft.core.BlockPos
import net.minecraft.core.component.DataComponents
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.nbt.CompoundTag
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.util.ProblemReporter
import net.minecraft.world.Container
import net.minecraft.world.entity.*
import net.minecraft.world.entity.decoration.Mannequin
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.ResolvableProfile
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.portal.TeleportTransition
import net.minecraft.world.level.storage.TagValueInput
import net.minecraft.world.level.storage.TagValueOutput
import java.util.*

/**
 * F sets a checkpoint, shown by a ghost of the player. F again goes back and reverts changes
 */
class Checkpoints(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private class Snapshot(val state: BlockState, val data: CompoundTag?)

    private inner class Checkpoint(player: ServerPlayer, val ghost: Mannequin) {
        val level = player.level()
        val pos = player.position()
        val yRot = player.yRot
        val xRot = player.xRot
        val health = player.health
        val food = player.foodData.foodLevel
        val saturation = player.foodData.saturationLevel
        val levels = player.experienceLevel
        val progress = player.experienceProgress
        val inventory = (0 until player.inventory.containerSize).map { player.inventory.getItem(it).copy() }
        val blocks = LinkedHashMap<Pair<ServerLevel, BlockPos>, Snapshot>()
        val entities = ArrayList<Pair<ServerLevel, CompoundTag>>()
        val since = ctx.server.tickCount
    }

    private val onlyTeleport = ctx.bool("onlyTP")
    private val checkpoints = HashMap<UUID, Checkpoint>()
    private val display = ctx.display("checkpoint", "ender_pearl")

    init {
        ctx.listen<PlayerSwapHandsEvent> { event ->
            val player = event.player
            if (!player.playing) return@listen
            event.cancelled = true
            val checkpoint = checkpoints.remove(player.uuid)
            if (checkpoint == null) create(player) else restore(player, checkpoint)
            display.show(player)
        }
        ctx.listen<BlockBreakEvent> { remember(it.player.level(), it.pos) }
        ctx.listen<BlockPlaceEvent> { remember(it.player.level(), it.pos) }
        ctx.listen<PlayerUseBlockEvent> { event ->
            val level = event.player.level()
            if (level.getBlockEntity(event.hit.blockPos) is Container) remember(level, event.hit.blockPos)
        }
        ctx.listen<ExplosionEvent> { event -> event.blocks.forEach { remember(event.level, it) } }
        ctx.listen<EntityDeathEvent> { event ->
            if (event.entity is ServerPlayer) return@listen
            val killer = event.source.entity as? ServerPlayer ?: return@listen
            val checkpoint = checkpoints[killer.uuid] ?: return@listen
            val level = event.entity.level() as? ServerLevel ?: return@listen
            val output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess())
            if (event.entity.save(output)) checkpoint.entities.add(level to output.buildResult().apply { putFloat("Health", event.entity.maxHealth) })
        }
        ctx.listen<EntityDamageEvent> { if (GHOST in it.entity.entityTags()) it.cancelled = true }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) { display.show(it.player) }
        display.updateEach { player ->
            val checkpoint = checkpoints[player.uuid] ?: return@updateEach null
            val seconds = (ctx.server.tickCount - checkpoint.since) / 20
            DisplayContent(player.locale.msg("event.checkpoints.active"), 1f, seconds)
        }
        ctx.task(20, 20) { ctx.players.forEach { if (checkpoints.containsKey(it.uuid)) display.show(it) } }
    }

    override fun stop() {
        checkpoints.forEach { (uuid, checkpoint) ->
            val player = ctx.server.playerList.getPlayer(uuid)
            if (player != null) restore(player, checkpoint) else checkpoint.ghost.discard()
        }
        checkpoints.clear()
    }

    private fun remember(level: ServerLevel, pos: BlockPos) {
        if (onlyTeleport || checkpoints.isEmpty()) return
        val key = level to pos.immutable()
        val snapshot by lazy { Snapshot(level.getBlockState(pos), level.getBlockEntity(pos)?.saveWithFullMetadata(level.registryAccess())) }
        checkpoints.values.forEach { it.blocks.getOrPut(key) { snapshot } }
    }

    private fun create(player: ServerPlayer) {
        val level = player.level()
        val ghost = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.COMMAND) ?: return
        ghost.snapTo(player.x, player.y, player.z, player.yRot, player.xRot)
        ghost.yHeadRot = player.yHeadRot
        ghost.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(player.gameProfile))
        (ghost as MannequinAccessor).`mutils$hideDescription`(true)
        (ghost as MannequinAccessor).`mutils$immovable`(true)
        ghost.isNoGravity = true
        ghost.isPermanentlyInvulnerable = true
        ghost.isSilent = true
        ghost.setGlowingTag(true)
        ghost.addTag(GHOST)
        level.addFreshEntity(ghost)
        checkpoints[player.uuid] = Checkpoint(player, ghost)
        level.playSound(null, player.blockPosition(), SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.PLAYERS, 1f, 1.4f)
        display.cue(player, Cue.NEWS, null)
    }

    private fun restore(player: ServerPlayer, checkpoint: Checkpoint) {
        val level = checkpoint.level
        player.level().sendParticles(ParticleTypes.REVERSE_PORTAL, player.x, player.y + 1, player.z, 40, 0.3, 0.6, 0.3, 0.05)
        player.teleport(TeleportTransition(level, checkpoint.pos, net.minecraft.world.phys.Vec3.ZERO, checkpoint.yRot, checkpoint.xRot, TeleportTransition.DO_NOTHING))
        checkpoint.ghost.discard()
        player.health = checkpoint.health.coerceAtMost(player.maxHealth)
        player.foodData.foodLevel = checkpoint.food
        player.foodData.setSaturation(checkpoint.saturation)
        player.setExperienceLevels(checkpoint.levels)
        player.experienceProgress = checkpoint.progress
        player.fallDistance = 0.0
        player.clearFire()
        level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 0.6f)
        display.cue(player, Cue.NEWS, null)
        if (onlyTeleport) return
        checkpoint.inventory.forEachIndexed { slot, stack -> player.inventory.setItem(slot, stack) }
        player.containerMenu.carried = ItemStack.EMPTY
        checkpoint.blocks.entries.reversed().forEach { (key, snapshot) ->
            val (blockLevel, pos) = key
            blockLevel.getBlockEntity(pos)?.let { (it as? Container)?.clearContent() }
            blockLevel.setBlock(pos, snapshot.state, Block.UPDATE_ALL)
            val data = snapshot.data ?: return@forEach
            val entity = blockLevel.getBlockEntity(pos) ?: return@forEach
            entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, blockLevel.registryAccess(), data))
            entity.setChanged()
            blockLevel.sendBlockUpdated(pos, snapshot.state, snapshot.state, Block.UPDATE_ALL)
        }
        level.getEntitiesOfClass(ItemEntity::class.java, player.boundingBox.inflate(100.0)) { it.tickCount <= ctx.server.tickCount - checkpoint.since }.forEach { it.discard() }
        checkpoint.entities.forEach { (entityLevel, tag) ->
            val input = TagValueInput.create(ProblemReporter.DISCARDING, entityLevel.registryAccess(), tag)
            EntityType.loadEntityRecursive(input, entityLevel, EntitySpawnReason.LOAD, EntityProcessor.NOP)?.let { entityLevel.addFreshEntityWithPassengers(it) }
        }
    }

    private companion object {
        const val GHOST = "mchallenge.ghost"
    }
}
