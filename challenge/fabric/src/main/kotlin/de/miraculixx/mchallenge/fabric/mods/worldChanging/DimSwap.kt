package de.miraculixx.mchallenge.fabric.mods.worldChanging

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mutils.fabric.event.PortalEvent
import de.miraculixx.mutils.fabric.mixin.EnderDragonFightAccessor
import de.miraculixx.mutils.fabric.world.TempWorlds
import net.kyori.adventure.text.Component
import net.minecraft.core.BlockPos
import net.minecraft.core.component.DataComponents
import net.minecraft.data.worldgen.features.EndFeatures
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.util.RandomSource
import net.minecraft.util.Unit
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.FireBlock
import net.minecraft.world.level.block.IronBarsBlock
import net.minecraft.world.level.block.Portal
import net.minecraft.world.level.levelgen.Heightmap
import net.minecraft.world.level.levelgen.feature.EndSpikeFeature
import net.minecraft.world.level.portal.TeleportTransition
import net.minecraft.world.level.storage.LevelData
import net.minecraft.world.phys.Vec3
import java.util.UUID
import kotlin.math.max

/**
 * Nether -> End -> Overworld. Everyone starts in the nether, its portals lead to the far end. The exit portal of the end leads to the overworld,
 * where the dragon waits with its pillars around the spawn. Without a bed or anchor, players respawn where they arrived in the nether
 */
class DimSwap(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val starter = ctx.bool("starter")
    private val display = ctx.display("dragon", "dragon_head")
    private var dragon: EnderDragon? = null
    private var endWasKilled = true
    private val spawns = HashMap<UUID, Pair<ServerPlayer.RespawnConfig?, ServerPlayer.RespawnConfig>>()

    init {
        ctx.listen<PortalEvent> { event ->
            val from = event.from
            val target = event.transition?.newLevel() ?: return@listen
            when {
                TempWorlds.isNether(from) && !TempWorlds.isEnd(target) && !TempWorlds.isNether(target) -> event.transition = farEnd(from, event.entity.yRot)
                TempWorlds.isEnd(from) && !TempWorlds.isEnd(target) -> event.transition = arena(event.entity.yRot)
            }
        }
        ctx.task(10, 10) {
            val dragon = dragon ?: return@task
            if (!dragon.isAlive) {
                this.dragon = null
                return@task display.hide()
            }
            display.update(dragon.health / dragon.maxHealth) { Component.translatable("entity.minecraft.ender_dragon") }
        }
    }

    override fun start(): Boolean {
        val end = ctx.server.getLevel(Level.END) ?: return false
        buildArena(end)
        openExit(end)
        ctx.playing.forEach { toNether(it) }
        if (starter) ctx.playing.forEach { it.inventory.add(pickaxe()) }
        return true
    }

    override fun stop() {
        val end = ctx.server.getLevel(Level.END) ?: return
        val fight = end.dragonFight as? EnderDragonFightAccessor ?: return
        if (!endWasKilled) {
            fight.`mutils$setDragonKilled`(false)
            fight.`mutils$spawnExitPortal`(false)
        }
        // Only spawns nobody changed since, a new bed stays
        spawns.forEach { (uuid, saved) ->
            val player = ctx.server.playerList.getPlayer(uuid) ?: return@forEach
            if (player.respawnConfig == saved.second) player.setRespawnPosition(saved.first, false)
        }
        spawns.clear()
    }

    private fun pickaxe() = ItemStack(Items.WOODEN_PICKAXE).apply { set(DataComponents.UNBREAKABLE, Unit.INSTANCE) }

    /** Through a new portal like vanilla, which is removed again so nobody goes straight on */
    private fun toNether(player: ServerPlayer) {
        val transition = (Blocks.NETHER_PORTAL as Portal).getPortalDestination(player.level(), player, player.blockPosition()) ?: return
        player.teleport(transition)
        val level = transition.newLevel()
        val center = BlockPos.containing(transition.position())
        BlockPos.betweenClosed(center.offset(-4, -1, -4), center.offset(4, 4, 4)).forEach { pos ->
            val state = level.getBlockState(pos)
            if (state.`is`(Blocks.NETHER_PORTAL) || state.`is`(Blocks.OBSIDIAN)) {
                level.setBlock(pos, if (pos.y < center.y) Blocks.NETHERRACK.defaultBlockState() else Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL)
            }
        }
        val spawn = ServerPlayer.RespawnConfig(LevelData.RespawnData.of(level.dimension(), center, player.yRot, 0f), true)
        spawns[player.uuid] = (spawns[player.uuid]?.first ?: player.respawnConfig) to spawn
        player.setRespawnPosition(spawn, false)
    }

    /** The outer islands of the end, on a small platform if there is no land */
    private fun farEnd(from: ServerLevel, yRot: Float): TeleportTransition? {
        val end = ctx.server.getLevel(Level.END) ?: return null
        val x = 0
        val z = 1130
        end.getChunk(x shr 4, z shr 4)
        var y = end.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)
        if (y < 30) {
            y = 61
            for (dx in -2..2) for (dz in -2..2) end.setBlock(BlockPos(x + dx, y - 1, z + dz), Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL)
        }
        return TeleportTransition(end, Vec3(x + 0.5, y.toDouble(), z + 0.5), Vec3.ZERO, yRot, 0f, TeleportTransition.PLAY_PORTAL_SOUND)
    }

    /** Next to the exit portal in the overworld. The first player who arrives wakes the dragon */
    private fun arena(yRot: Float): TeleportTransition {
        val level = ctx.server.overworld()
        val ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 6, 0)
        if (dragon?.isAlive != true) spawnDragon(level)
        return TeleportTransition(level, Vec3(6.5, ground.toDouble(), 0.5), Vec3.ZERO, yRot, 0f, TeleportTransition.PLAY_PORTAL_SOUND)
    }

    private fun spawnDragon(level: ServerLevel) {
        val dragon = EntityTypes.ENDER_DRAGON.create(level, EntitySpawnReason.EVENT) ?: return
        dragon.snapTo(0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0) + 40.0, 0.5, 0f, 0f)
        dragon.phaseManager.setPhase(EnderDragonPhase.HOLDING_PATTERN)
        level.addFreshEntity(dragon)
        this.dragon = dragon
    }

    /** Without a dragon in the end, its exit portal is open from the start */
    private fun openExit(end: ServerLevel) {
        end.getChunk(0, 0)
        end.getDragons().toList().forEach { it.discard() }
        val fight = end.dragonFight as? EnderDragonFightAccessor ?: return
        endWasKilled = fight.`mutils$dragonKilled`()
        fight.`mutils$setDragonKilled`(true)
        fight.`mutils$spawnExitPortal`(true)
    }

    /** The pillars of the end around the spawn of the overworld, as high above the ground as in the end */
    private fun buildArena(end: ServerLevel) {
        val level = ctx.server.overworld()
        for (x in -4..4) for (z in -4..4) level.getChunk(x, z)
        val base = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0)
        EndSpikeFeature.getSpikesForLevel(end).forEach { spike ->
            val cx = spike.centerX
            val cz = spike.centerZ
            val ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz)
            val top = max(base + spike.height - END_GROUND, ground + 8)
            val radius = spike.radius
            BlockPos.betweenClosed(BlockPos(cx - radius, ground - 3, cz - radius), BlockPos(cx + radius, top + 10, cz + radius)).forEach { pos ->
                val inside = pos.distToLowCornerSqr(cx.toDouble(), pos.y.toDouble(), cz.toDouble()) <= radius * radius + 1
                if (inside && pos.y < top) level.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_CLIENTS)
                else if (pos.y >= top) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS)
            }
            if (spike.isGuarded) cage(level, cx, top, cz)
            val crystal = EntityTypes.END_CRYSTAL.create(level, EntitySpawnReason.STRUCTURE) ?: return@forEach
            crystal.snapTo(cx + 0.5, top + 1.0, cz + 0.5, 0f, 0f)
            level.addFreshEntity(crystal)
            level.setBlock(BlockPos(cx, top, cz), Blocks.BEDROCK.defaultBlockState(), Block.UPDATE_CLIENTS)
            level.setBlock(BlockPos(cx, top + 1, cz), FireBlock.getState(level, BlockPos(cx, top + 1, cz)), Block.UPDATE_CLIENTS)
        }
        val podium = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.ZERO).below()
        level.registryAccess().getOrThrow(EndFeatures.END_PODIUM_INACTIVE).value().place(level, level.chunkSource.generator, RandomSource.create(), podium)
    }

    private fun cage(level: ServerLevel, cx: Int, top: Int, cz: Int) {
        for (dx in -2..2) for (dz in -2..2) for (dy in 0..3) {
            val xSide = dx == -2 || dx == 2
            val zSide = dz == -2 || dz == 2
            val roof = dy == 3
            if (!xSide && !zSide && !roof) continue
            val xEdge = xSide || roof
            val zEdge = zSide || roof
            val state = Blocks.IRON_BARS.defaultBlockState()
                .setValue(IronBarsBlock.NORTH, xEdge && dz != -2).setValue(IronBarsBlock.SOUTH, xEdge && dz != 2)
                .setValue(IronBarsBlock.WEST, zEdge && dx != -2).setValue(IronBarsBlock.EAST, zEdge && dx != 2)
            level.setBlock(BlockPos(cx + dx, top + dy, cz + dz), state, Block.UPDATE_CLIENTS)
        }
    }

    private companion object {
        /** About the height of the end island around its pillars */
        const val END_GROUND = 64
    }
}
