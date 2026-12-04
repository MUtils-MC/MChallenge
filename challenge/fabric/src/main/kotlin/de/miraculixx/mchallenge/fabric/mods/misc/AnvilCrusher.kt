package de.miraculixx.mchallenge.fabric.mods.misc

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mcommons.text.plus
import de.miraculixx.mutils.fabric.event.EntityDamageEvent
import de.miraculixx.mutils.fabric.event.FallingBlockLandEvent
import de.miraculixx.mutils.fabric.event.PlayerRespawnEvent
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.damagesource.DamageTypes
import net.minecraft.world.entity.item.FallingBlockEntity
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.AABB
import java.util.*
import kotlin.math.ceil

/**
 * Anvils fall from the sky on to players
 */
class AnvilCrusher(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val amplifierDelay = ctx.int("delay.amplifierDelay")
    private val amplifierDensity = ctx.int("density.amplifierDensity")
    private val radius = ctx.int("radius")
    private val height = ctx.int("height")
    private val anvils = HashSet<UUID>()
    private val display = ctx.display("next", "anvil")
    private var delay = ctx.int("delay.startDelay")
    private var density = ctx.int("density.startDensity")
    private var countdown = delay
    private val grace = HashMap<UUID, Int>()
    private var ticks = 0

    init {
        ctx.task(1, 1) {
            ticks++
            if (--countdown <= 0) {
                countdown = delay
                wave()
            }
            if (countdown % 20 == 0 || countdown == delay) update()
        }
        // Anvils and the kill of the challenge do not count
        ctx.listen<EntityDamageEvent> { event ->
            if (event.entity !is ServerPlayer || event.source.`is`(DamageTypes.FALLING_ANVIL) || event.source.`is`(DamageTypes.GENERIC_KILL)) return@listen
            val hearts = event.amount / 2
            delay = (delay - amplifierDelay * hearts).toInt().coerceAtLeast(20)
            density = (density + amplifierDensity * hearts).toInt().coerceAtMost(85)
        }
        ctx.listen<PlayerRespawnEvent> { grace[it.player.uuid] = ticks + GRACE }
        ctx.listen<FallingBlockLandEvent> { event ->
            if (!anvils.remove(event.entity.uuid)) return@listen
            event.cancelled = true
            val level = event.entity.level() as net.minecraft.server.level.ServerLevel
            level.setBlockAndUpdate(event.pos.below(), Blocks.AIR.defaultBlockState())
            level.playSound(null, event.pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1f, 1f)
            level.getEntitiesOfClass(ServerPlayer::class.java, AABB(event.pos).inflate(0.5)).forEach { ctx.kill(it, "crushedAnvils") }
        }
    }

    override fun start(): Boolean {
        update()
        return true
    }

    private fun wave() {
        val spots = HashSet<Pair<net.minecraft.server.level.ServerLevel, BlockPos>>()
        ctx.players.filter { it.playing && (grace[it.uuid] ?: 0) <= ticks }.forEach { player ->
            val center = player.blockPosition().above(height)
            val circle = (-radius..radius).flatMap { x -> (-radius..radius).map { z -> x to z } }.filter { (x, z) -> x * x + z * z <= radius * radius }
            circle.shuffled().take((circle.size * density / 100).coerceAtLeast(1)).forEach { (x, z) -> spots.add(player.level() to center.offset(x, 0, z)) }
        }
        spots.forEach { (level, pos) ->
            if (!level.getBlockState(pos).isAir) return@forEach
            val anvil = FallingBlockEntity.fall(level, pos, Blocks.DAMAGED_ANVIL.defaultBlockState())
            anvil.isSilent = true
            anvil.dropItem = false
            anvils.add(anvil.uuid)
        }
    }

    private companion object {
        const val GRACE = 5 * 20
    }

    private fun update() = display.update(countdown / delay.toFloat(), ceil(countdown / 20.0).toInt()) {
        it.msg("items.chS.ANVIL_CRUSHER.density.n") + cmp(" $density%")
    }
}
