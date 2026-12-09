package de.miraculixx.mchallenge.fabric.mods.misc

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.Urgency
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mchallenge.fabric.utils.play
import de.miraculixx.mutils.fabric.network.CoreNetwork
import de.miraculixx.mutils.fabric.world.EntityGravity
import kotlinx.serialization.builtins.serializer
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket
import net.minecraft.core.Holder
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.Attribute
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes

/**
 * The gravity switches between normal and one of four others. It changes the real gravity of players and mobs around them,
 * so the client moves smoothly without the mod. Items, projectiles and vehicles follow it too, water and boats push in its direction.
 * Players without the mod only get the push in water, from the server
 */
class Gravity(ctx: ChallengeContext) : FabricChallenge(ctx) {
    /** @param gravity factor of the normal gravity, [sneaking] while the player sneaks. @param water push per tick in water, up is positive */
    enum class State(val key: String, val icon: String, val gravity: Double, val fall: Double, val water: Double, val sneaking: Double = gravity) {
        NORMAL("normal", "apple", 1.0, 1.0, 0.0),
        HIGH("high", "anvil", 3.0, 1.0, -0.03),
        LOW("low", "phantom_membrane", 0.2, 0.2, 0.0),
        // About 4 blocks per second at most, like levitation
        ANTI("anti", "shulker_shell", -0.05, 0.0, 0.03),
        NONE("none", "feather", 0.0, 0.0, 0.0, 0.2);

        val values get() = if (this == NORMAL) null else EntityGravity.Values(gravity, water)
    }

    private val delay = ctx.int("delay")
    private val duration = ctx.int("duration")
    private val display = ctx.display("gravity", State.NORMAL.icon)
    private var state = State.NORMAL
    private var last = State.NORMAL
    private var remaining = delay
    private val synced = ctx.globalState("state", String.serializer(), State.NORMAL.name)

    init {
        ctx.task(20, 20) { second() }
        ctx.task(4, 4) { pushVanilla() }
        ctx.task(1, 1) { ctx.playing.forEach { apply(it, if (it.isShiftKeyDown) state.sneaking else state.gravity) } }
        ctx.task(10, 20) { mobs() }
    }

    override fun start(): Boolean {
        update()
        return true
    }

    override fun register() = EntityGravity.set(state.values)

    override fun unregister() {
        EntityGravity.set(null)
        ctx.server.allLevels.forEach { level -> level.allEntities.forEach { if (it is LivingEntity) reset(it) } }
    }

    private fun second() {
        remaining--
        if (state == State.NORMAL && remaining in 1..WARN) ctx.playing.forEach { it.play(SoundEvents.NOTE_BLOCK_PLING, 0.3f, 1f + remaining / WARN.toFloat()) }
        if (remaining <= 0) switch()
        update()
        // Who rises too high freezes
        if (state == State.ANTI) ctx.playing.filter { it.y > it.level().maxY + SPACE }.forEach { ctx.hurt(it, 2f, "gravity") }
    }

    private fun switch() {
        if (state == State.NORMAL) {
            state = State.entries.filter { it != State.NORMAL && it != last }.random()
            last = state
            remaining = duration
            ctx.playing.forEach { display.cue(it, Cue.NEWS, null, SoundEvents.BEACON_POWER_SELECT) }
        } else {
            state = State.NORMAL
            remaining = delay
            ctx.playing.forEach { display.cue(it, Cue.NEWS, null, SoundEvents.ENDER_EYE_DEATH) }
        }
        EntityGravity.set(state.values)
        synced.value = state.name
        mobs()
    }

    /** The client of the mod pushes itself every tick, this is only close */
    private fun pushVanilla() {
        if (state.water == 0.0) return
        ctx.playing.filter { it.isInWater && it.vehicle == null && !CoreNetwork.hasMod(it) }.forEach { player ->
            player.connection.send(ClientboundSetEntityMotionPacket(player.id, player.knownMovement.add(0.0, state.water * 4, 0.0)))
        }
    }

    private fun update() {
        val total = if (state == State.NORMAL) delay else duration
        val tone = if (state == State.NORMAL && remaining <= WARN) Urgency.WARN else null
        display.update(remaining / total.toFloat(), remaining, icon = state.icon, tone = tone) { it.msg("event.gravity.${state.key}") }
    }

    private fun mobs() = ctx.playing.forEach { player ->
        player.level().getEntitiesOfClass(LivingEntity::class.java, player.boundingBox.inflate(RANGE)) { it !is ServerPlayer }.forEach { apply(it, state.gravity) }
    }

    private fun apply(entity: LivingEntity, gravity: Double) {
        modify(entity, Attributes.GRAVITY, gravity)
        modify(entity, Attributes.FALL_DAMAGE_MULTIPLIER, state.fall)
    }

    private fun reset(entity: LivingEntity) {
        entity.getAttribute(Attributes.GRAVITY)?.removeModifier(MODIFIER)
        entity.getAttribute(Attributes.FALL_DAMAGE_MULTIPLIER)?.removeModifier(MODIFIER)
    }

    // Only changed values, every change is sent to the client
    private fun modify(entity: LivingEntity, attribute: Holder<Attribute>, factor: Double) {
        val instance = entity.getAttribute(attribute) ?: return
        if (factor == 1.0) return run { instance.removeModifier(MODIFIER) }
        if (instance.getModifier(MODIFIER)?.amount() == factor - 1) return
        instance.addOrUpdateTransientModifier(AttributeModifier(MODIFIER, factor - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL))
    }

    private companion object {
        val MODIFIER: Identifier = Identifier.fromNamespaceAndPath("mchallenge", "gravity")
        const val WARN = 10
        const val RANGE = 96.0
        const val SPACE = 32
    }
}
