package de.miraculixx.mchallenge.fabric.mods.worldChanging

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mchallenge.modules.mods.worldChanging.border.BorderMode
import de.miraculixx.mcommons.text.addCommand
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mutils.fabric.event.*
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.util.Mth
import net.minecraft.world.level.Level
import net.minecraft.world.level.levelgen.Heightmap
import net.minecraft.world.level.portal.TeleportTransition
import net.minecraft.world.phys.Vec3
import net.minecraft.world.level.border.WorldBorder
import net.minecraft.world.phys.Vec2
import kotlin.math.max

/**
 * Like captive MC, border around the player growths depending on the mode
 */
class Border(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val step = ctx.double("radius.step")
    private val mode = BorderMode.valueOf(ctx.enum("mode"))
    private val minutes = ctx.int("extra")
    private val startRadius = ctx.double("radius.start")
    private var radius = startRadius
    private val centers = HashMap<ResourceKey<Level>, Vec2>()
    private val badge = ctx.badge("size", "spectral_arrow")
    private var seconds = 0

    init {
        ctx.listen<PlayerJoinEvent>(whilePaused = true) { send(it.player, 0.0) }
        ctx.listen<PlayerRespawnEvent>(whilePaused = true) { send(it.player, 0.0) }
        ctx.listen<PlayerChangedWorldEvent>(whilePaused = true) { send(it.player, 0.0) }
        if (mode == BorderMode.ACHIEVEMENT) ctx.listen<PlayerAdvancementEvent> { event ->
            if (event.advancement.value().display().isPresent) resize(radius + step)
        }
        ctx.task(20, 20) {
            if (mode == BorderMode.TIMED && minutes > 0 && ++seconds >= minutes * 60) {
                seconds = 0
                resize(radius + step)
            }
            if (mode == BorderMode.LEVEL) {
                val target = startRadius + step * (ctx.playing.maxOfOrNull { it.experienceLevel } ?: 0)
                if (target != radius) resize(target)
            }
            ctx.playing.forEach { hurtOutside(it) }
        }
        badge.updateEach { DisplayContent(cmp("%.1f".format(radius * 2)), 0f) }
    }

    override fun start(): Boolean {
        ctx.players.forEach { player -> center(player.level()) }
        ctx.playing.forEach { toCenter(it) }
        if (mode == BorderMode.ACHIEVEMENT) ctx.players.forEach { it.sendSystemMessage(it.locale.msg("event.border.start").addCommand("/advancement revoke @a everything").native()) }
        ctx.players.forEach { send(it, 0.0) }
        return true
    }

    override fun stop() = ctx.players.forEach { it.connection.send(ClientboundInitializeBorderPacket(it.level().worldBorder)) }

    private fun center(level: ServerLevel) = centers.getOrPut(level.dimension()) {
        val first = ctx.players.firstOrNull { it.level() == level }?.blockPosition() ?: level.respawnData.pos()
        Vec2(first.x + 0.5f, first.z + 0.5f)
    }

    private fun border(level: ServerLevel, size: Double) = WorldBorder().apply {
        val center = center(level)
        setCenter(center.x.toDouble(), center.y.toDouble())
        setSize(size)
    }

    private fun toCenter(player: ServerPlayer) {
        val level = player.level()
        val center = center(level)
        if (border(level, 2.0).getDistanceToBorder(player.x, player.z) >= 0) return
        val y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(center.x), Mth.floor(center.y))
        player.teleport(TeleportTransition(level, Vec3(center.x.toDouble(), y.toDouble(), center.y.toDouble()), Vec3.ZERO, player.yRot, player.xRot, TeleportTransition.DO_NOTHING))
    }

    private fun resize(target: Double) {
        val change = target - radius
        ctx.players.forEach { player ->
            send(player, change)
            if (change > 0) badge.cue(player, Cue.GAIN, "+%.1f".format(change), SoundEvents.AMETHYST_BLOCK_RESONATE)
            else badge.cue(player, Cue.LOSS, "%.1f".format(change), SoundEvents.AMETHYST_BLOCK.breakSound().get())
        }
        radius = target
        ctx.players.forEach { badge.show(it) }
    }

    private fun send(player: ServerPlayer, change: Double) {
        val level = player.level()
        val border = border(level, radius * 2)
        if (change != 0.0) border.lerpSizeBetween(radius * 2, (radius + change) * 2, 60, level.gameTime)
        player.connection.send(ClientboundInitializeBorderPacket(border))
        badge.show(player)
    }

    private fun hurtOutside(player: ServerPlayer) {
        val border = border(player.level(), radius * 2)
        val distance = border.getDistanceToBorder(player.x, player.z)
        if (distance >= 0) return
        ctx.hurt(player, max(1.0, -distance).toFloat(), "border")
    }
}
