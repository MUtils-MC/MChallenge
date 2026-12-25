package de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity

import de.miraculixx.mchallenge.modules.mods.misc.rhythm.input.RAction
import de.miraculixx.mchallenge.modules.mods.misc.rhythm.input.Timing
import de.miraculixx.mcommons.namespace
import org.bukkit.NamespacedKey
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.attribute.AttributeModifier
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.joml.Vector2f

/**
 * A player under the beat. Input never moves the player directly - it queues an [RAction]
 * that the clock performs on the beat.
 */
class RPlayer(val player: Player) : RActor(player) {
    private var pending: RAction? = null
    private var lastActedBeat = -1L
    private var breakGrant: Block? = null

    /** Last direction the player held, so holding a key does not act on every beat. */
    var lastDirection: BlockFace? = null

    var combo = 0
        private set

    override fun onSpawn() {
        normalize()
        player.setGravity(false)
        freeze()
    }

    override fun stop() {
        player.setGravity(true)
        unfreeze()
        pending = null
        lastDirection = null
        breakGrant = null
        lastActedBeat = -1L
        combo = 0
    }

    /**
     * Accept an input for the beat it belongs to. One action per beat: an input that finds the
     * slot already taken is refused, which is what keeps a held mining button from breaking a
     * block on every tick it fires an event.
     *
     * A queued step is the one thing that may still be swapped out, because it has not
     * happened yet - see [RAction.immediate].
     *
     * @param late the nearest beat already fired, so the action runs now instead of being queued
     * @return false if the input missed its window or its beat is spoken for, and has to be cancelled
     */
    fun queue(action: RAction, timing: Timing, beat: Long, late: Boolean): Boolean {
        if (timing == Timing.MISS) {
            breakCombo()
            return false
        }
        if (late) {
            if (lastActedBeat >= beat) return false
            perform(action, beat)
            return true
        }
        val claimed = pending
        if (claimed != null && (claimed.immediate || action.immediate)) return false
        pending = action
        return true
    }

    /** Perform whatever was queued for this beat, or break the combo if the player sat it out. */
    fun resolve(beat: Long) {
        if (lastActedBeat >= beat) return
        val action = pending
        pending = null
        if (action == null) {
            breakCombo()
            return
        }
        perform(action, beat)
    }

    /**
     * Let the break that a gated dig triggers through. The dig and the break arrive in the
     * same tick, so anything else reaching [consumeBreak] came from outside the beat.
     */
    fun grantBreak(block: Block) {
        breakGrant = block
    }

    fun consumeBreak(block: Block): Boolean {
        val granted = breakGrant == block
        breakGrant = null
        return granted
    }

    private fun perform(action: RAction, beat: Long) {
        lastActedBeat = beat
        combo++
        when (action) {
            is RAction.Move -> {
                val view = Vector2f(player.location.yaw, player.location.pitch)
                if (!step(action.direction, view, canDrop = true)) {
                    player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.5f, 0.5f)
                }
            }

            RAction.Interact -> Unit
        }
    }

    private fun breakCombo() {
        combo = 0
    }

    /**
     * Attack speed goes up rather than down: one swing per beat is faster than a sword
     * recharges, so without it every beat-timed hit would land at partial strength.
     */
    private fun freeze() {
        FROZEN_ATTRIBUTES.forEach { attribute ->
            val instance = player.getAttribute(attribute) ?: return@forEach
            instance.removeModifier(FREEZE_KEY)
            instance.addTransientModifier(AttributeModifier(FREEZE_KEY, -1.0, AttributeModifier.Operation.MULTIPLY_SCALAR_1))
        }
        player.getAttribute(Attribute.ATTACK_SPEED)?.let { instance ->
            instance.removeModifier(SWING_KEY)
            instance.addTransientModifier(AttributeModifier(SWING_KEY, 20.0, AttributeModifier.Operation.ADD_NUMBER))
        }
    }

    private fun unfreeze() {
        FROZEN_ATTRIBUTES.forEach { attribute -> player.getAttribute(attribute)?.removeModifier(FREEZE_KEY) }
        player.getAttribute(Attribute.ATTACK_SPEED)?.removeModifier(SWING_KEY)
    }

    companion object {
        private val FREEZE_KEY = NamespacedKey(namespace, "rhythm.freeze")
        private val SWING_KEY = NamespacedKey(namespace, "rhythm.swing")
        private val FROZEN_ATTRIBUTES = listOf(Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH, Attribute.STEP_HEIGHT)
    }
}
