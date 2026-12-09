package de.miraculixx.mchallenge.fabric.mods.multiplayer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.utils.Trails
import de.miraculixx.mutils.fabric.event.*
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.DustParticleOptions
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.DyeColor
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import java.util.*

/** Every player leaves a trail in their own color on the blocks they walk on. Stepping on any trail kills. The world stays as it is */
class Tron(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val colors = HashMap<UUID, DyeColor>()
    private val last = HashMap<UUID, Pair<ServerLevel, BlockPos>>()
    private val trails = Trails(ctx) { look(it) }

    init {
        trails.visible = ctx.bool("visible")
        ctx.listen<PlayerMoveEvent> { event ->
            val player = event.player
            if (!player.playing || !player.onGround()) return@listen
            val level = player.level()
            val below = player.onPos
            val previous = last[player.uuid]
            if (previous?.first == level && previous.second == below) return@listen
            if (trails[level, below] != null) {
                level.sendParticles(DustParticleOptions(0xFF0000, 2f), below.x + 0.5, below.y + 1.1, below.z + 0.5, 20, 0.3, 0.1, 0.3, 0.0)
                last.remove(player.uuid)
                return@listen ctx.kill(player, "tron")
            }
            if (previous != null && previous.first == level) trails.set(level, previous.second, color(player).textureDiffuseColor or OPAQUE)
            last[player.uuid] = level to below.immutable()
        }
        ctx.listen<PlayerRespawnEvent>(whilePaused = true) { last.remove(it.player.uuid) }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) { trails.sync(it.player) }
        ctx.task(40, 40) { trails.refresh() }
    }

    override fun start(): Boolean {
        ctx.players.forEach { trails.sync(it) }
        return true
    }

    override fun stop() = trails.clear()

    private fun color(player: ServerPlayer) = colors.getOrPut(player.uuid) {
        (DyeColor.entries - colors.values.toSet()).ifEmpty { DyeColor.entries }.random()
    }

    private fun look(color: Int): BlockState {
        val dye = DyeColor.entries.firstOrNull { (it.textureDiffuseColor or OPAQUE) == color } ?: DyeColor.WHITE
        return Blocks.CONCRETE.pick(dye).defaultBlockState()
    }

    private companion object {
        const val OPAQUE = 0xFF shl 24
    }
}
