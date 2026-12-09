package de.miraculixx.mchallenge.fabric.mods.multiplayer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mchallenge.fabric.utils.play
import de.miraculixx.mcommons.text.cHighlight
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mcommons.text.msgString
import de.miraculixx.mutils.fabric.event.EntityDamageEvent
import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import de.miraculixx.mutils.fabric.event.PlayerUseEntityEvent
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.player.Player

/**
 * Half of the players see mobs but can not hurt them, the other half hurts them without seeing them.
 * Roles come by chance, or every player picks one and it starts when all have picked
 */
class LimitedSkills(ctx: ChallengeContext) : FabricChallenge(ctx) {
    @Serializable
    enum class Role { SEE, DAMAGE }

    private val random = ctx.bool("random")
    private val role = ctx.playerState("role", Role.serializer().nullable, null)
    private val picks = ctx.globalState("picks", MapSerializer(String.serializer(), Role.serializer()), emptyMap())
    private val locked = ctx.globalState("locked", Boolean.serializer(), false)
    private val badge = ctx.badge("role")

    init {
        ctx.request("pick", Role.serializer()) { player, picked ->
            if (locked.value || !player.playing) return@request
            picks.value = picks.value + (player.plainTextName to picked)
            role[player] = picked
            if (ctx.playing.all { role[it] != null }) lock()
        }
        ctx.listen<EntityDamageEvent> { event ->
            if (!locked.value || event.entity is Player) return@listen
            val attacker = event.source.entity as? ServerPlayer ?: return@listen
            if (role[attacker] != Role.DAMAGE) event.cancelled = true
        }
        ctx.listen<PlayerUseEntityEvent> { event -> if (locked.value && event.entity !is Player && role[event.player] != Role.DAMAGE) event.cancelled = true }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) { event ->
            val player = event.player
            if (locked.value && role[player] == null && player.playing) role[player] = Role.entries.minBy { r -> ctx.players.count { role[it] == r } }
            badge.show(player)
        }
        badge.updateEach { player ->
            val current = role[player] ?: return@updateEach null
            DisplayContent(cmp(player.locale.msgString("items.event.LIMITED_${current.name}.n")), 0f, icon = if (current == Role.SEE) "ender_eye" else "diamond_sword")
        }
    }

    override fun start(): Boolean {
        if (random) {
            ctx.playing.shuffled().forEachIndexed { index, player -> role[player] = if (index % 2 == 0) Role.DAMAGE else Role.SEE }
            lock()
        }
        return true
    }

    private fun lock() {
        locked.value = true
        ctx.players.forEach { player ->
            val current = role[player] ?: return@forEach
            player.connection.send(ClientboundSetTitleTextPacket(cmp(player.locale.msgString("items.event.LIMITED_${current.name}.n"), cHighlight).native()))
            player.play(SoundEvents.BEACON_ACTIVATE, pitch = 1.2f)
            badge.show(player)
        }
    }
}
