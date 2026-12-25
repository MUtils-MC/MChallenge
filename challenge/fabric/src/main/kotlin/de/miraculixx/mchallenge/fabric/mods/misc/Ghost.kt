package de.miraculixx.mchallenge.fabric.mods.misc

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.play
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mutils.fabric.event.PlayerQuitEvent
import de.miraculixx.mutils.fabric.event.PlayerSwapHandsEvent
import de.miraculixx.mutils.fabric.event.PlayerUseBlockEvent
import de.miraculixx.mutils.fabric.world.PassableBlocks
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import net.kyori.adventure.text.format.TextColor
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Items
import net.minecraft.world.level.GameType
import net.minecraft.world.level.block.Block
import java.util.UUID

/**
 * Select blocks to ghost through them (transparent & walkable), only for the selected player
 */
class Ghost(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val radius = ctx.int("radius")
    private val adventure = ctx.bool("adventure")
    private val glide = ctx.bool("glide")
    private val selected = HashMap<UUID, Block>()
    private val block = ctx.playerState("block", String.serializer().nullable, null)
    private val badge = ctx.badge("keys")

    init {
        ctx.globalState("radius", Int.serializer(), radius)
        ctx.listen<PlayerUseBlockEvent> { event ->
            val player = event.player
            if (!player.isShiftKeyDown || !player.playing) return@listen
            val type = player.level().getBlockState(event.hit.blockPos).block
            event.cancelled = true
            if (selected[player.uuid] == type) return@listen
            select(player, type)
        }
        ctx.listen<PlayerSwapHandsEvent> { event ->
            if (event.player.uuid !in selected) return@listen
            event.cancelled = true
            deselect(event.player)
        }
        ctx.listen<PlayerQuitEvent>(whilePaused = true) { deselect(it.player) }
        badge.updateEach { player ->
            if (!player.playing) return@updateEach null
            val type = selected[player.uuid]
            val text = if (type == null) keys("key.sneak", "key.use").append(player.locale.msg("event.ghost.become"))
            else keys("key.swapOffhand").append(player.locale.msg("event.ghost.solid"))
            DisplayContent(text, 0f, icon = BuiltInRegistries.ITEM.getKey(type?.asItem()?.takeIf { it != Items.AIR } ?: Items.PHANTOM_MEMBRANE).toString())
        }
        if (glide) ctx.task(1, 1) { selected.keys.forEach { uuid -> ctx.server.playerList.getPlayer(uuid)?.let { glide(it) } } }
    }

    override fun register() = selected.forEach { (uuid, type) -> rule(uuid, type) }

    override fun unregister() = PassableBlocks.removeAll(ctx.challenge.name)

    override fun stop() = selected.keys.toList().forEach { uuid -> ctx.server.playerList.getPlayer(uuid)?.let { deselect(it) } }

    private fun select(player: ServerPlayer, type: Block) {
        selected[player.uuid] = type
        rule(player.uuid, type)
        block[player] = BuiltInRegistries.BLOCK.getKey(type).toString()
        player.level().sendParticles(ParticleTypes.END_ROD, player.x, player.y, player.z, 50, 0.3, 0.1, 0.3, 0.2)
        player.play(SoundEvents.SCULK_CLICKING, pitch = 0.8f)
        if (adventure && player.gameMode() == GameType.SURVIVAL) player.setGameMode(GameType.ADVENTURE)
        badge.show(player)
    }

    private fun deselect(player: ServerPlayer) {
        selected.remove(player.uuid) ?: return
        PassableBlocks.set(player.uuid, ctx.challenge.name, rule = null)
        block[player] = null
        player.play(SoundEvents.SCULK_CLICKING_STOP, pitch = 0.8f)
        if (adventure && player.gameMode() == GameType.ADVENTURE) player.setGameMode(GameType.SURVIVAL)
        badge.show(player)
    }

    private fun keys(vararg keys: String) = Component.join(JoinConfiguration.separator(Component.text(" + ")), keys.map { Component.keybind(it, KEY) }).append(Component.space())

    // The client checks the same, with its own position of the player
    private fun rule(uuid: UUID, type: Block) = PassableBlocks.set(uuid, ctx.challenge.name) { _, pos, state ->
        val player = ctx.server.playerList.getPlayer(uuid)
        state.`is`(type) && player != null && isNear(player, pos, radius)
    }

    /** Slowly sinking inside ghost blocks */
    private fun glide(player: ServerPlayer) {
        val box = player.boundingBox.deflate(0.01)
        if (BlockPos.betweenClosedStream(box).noneMatch { PassableBlocks.passable(player, it, player.level().getBlockState(it)) }) return
        player.addEffect(MobEffectInstance(MobEffects.SLOW_FALLING, 5, 0, false, false, false))
    }

    companion object {
        private val KEY = TextColor.color(0x9AD8FF)
        fun isNear(player: Player, pos: BlockPos, radius: Int) = pos.distToCenterSqr(player.position()) < radius * radius
    }
}
