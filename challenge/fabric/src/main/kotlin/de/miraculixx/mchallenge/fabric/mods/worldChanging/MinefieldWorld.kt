package de.miraculixx.mchallenge.fabric.mods.worldChanging

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.WorldRule
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mutils.fabric.event.BlockBreakEvent
import de.miraculixx.mutils.fabric.event.BlockDropsEvent
import de.miraculixx.mutils.fabric.event.PlayerMoveEvent
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.chunk.ChunkAccess
import kotlin.math.abs
import kotlin.random.Random

/** New worlds with mines (gold pressure plates) on every surface, also in caves. Stepping on one or breaking it in any way explodes */
class MinefieldWorld(ctx: ChallengeContext) : FabricChallenge(ctx), WorldRule {
    private val density = ctx.int("density")
    private val seed = Random.nextLong()
    private val mine = Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState()

    init {
        ctx.listen<PlayerMoveEvent> { event ->
            val player = event.player
            if (!player.playing) return@listen
            val pos = BlockPos.containing(event.to)
            if (player.level().getBlockState(pos).`is`(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE)) {
                player.addEffect(MobEffectInstance(MobEffects.RESISTANCE, 10, 1, false, false, false))
                explode(player.level(), pos)
            }
        }
        ctx.listen<BlockBreakEvent> { event ->
            if (!event.state.`is`(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE)) return@listen
            event.cancelled = true
            explode(event.player.level(), event.pos)
        }
        // Water, a broken block below, pistons, other explosions. A tick later, the block is still being removed
        ctx.listen<BlockDropsEvent> { event ->
            if (!event.state.`is`(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE)) return@listen
            event.items.clear()
            val level = event.level
            val pos = event.pos.immutable()
            ctx.task(1) { explode(level, pos) }
        }
    }

    override fun start(): Boolean {
        ctx.session.worlds.add(ctx.challenge, this)
        return true
    }

    private fun explode(level: ServerLevel, pos: BlockPos) {
        if (level.getBlockState(pos).`is`(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL)
        level.explode(null, pos.x + 0.5, pos.y + 0.0, pos.z + 0.5, 4f, Level.ExplosionInteraction.NONE)
    }

    // After Block World, so mines lie on its blocks
    override val order get() = 1

    override fun finish(chunk: ChunkAccess) {
        val chunkPos = chunk.pos
        // The spawn stays free
        if (abs(chunkPos.x) <= 1 && abs(chunkPos.z) <= 1) return
        val random = Random(seed xor chunkPos.pack())
        val below = BlockPos.MutableBlockPos()
        val pos = BlockPos.MutableBlockPos()
        for (index in chunk.sections.indices.reversed()) {
            if (chunk.sections[index].hasOnlyAir()) continue
            val baseY = chunk.getSectionYFromSectionIndex(index) shl 4
            for (y in baseY + 15 downTo baseY) for (x in chunkPos.minBlockX..chunkPos.maxBlockX) for (z in chunkPos.minBlockZ..chunkPos.maxBlockZ) {
                if (y + 1 > chunk.maxY) continue
                pos.set(x, y + 1, z)
                val above = chunk.getBlockState(pos)
                if (!above.isAir && !(above.canBeReplaced() && above.fluidState.isEmpty)) continue
                below.set(x, y, z)
                if (!chunk.getBlockState(below).isFaceSturdy(chunk, below, Direction.UP)) continue
                if (random.nextInt(100) < density) chunk.setBlockState(pos, mine, 0)
            }
        }
    }
}
