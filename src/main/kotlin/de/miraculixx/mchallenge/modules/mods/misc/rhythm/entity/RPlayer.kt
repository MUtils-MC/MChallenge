package de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity

import de.miraculixx.mchallenge.modules.mods.misc.rhythm.input.RAction
import de.miraculixx.mchallenge.modules.mods.misc.rhythm.input.Timing
import de.miraculixx.mcommons.namespace
import org.bukkit.NamespacedKey
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.attribute.AttributeModifier
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.joml.Vector2f

/**
 * A player under the beat. Input never moves the player directly - it queues an [RAction]
 * that the clock performs on the beat.
 */
class RPlayer(val player: Player) : RLivingEntity(player) {
    private var pending: RAction? = null
    private var lastActedBeat = -1L

    /** Last direction the player held, so holding a key does not act on every beat. */
    var lastDirection: BlockFace? = null

    var combo = 0
        private set

    override fun tick() {} // driven by the clock, not by the actor loop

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
        lastActedBeat = -1L
        combo = 0
    }

    /**
     * Accept an input for the beat it belongs to.
     *
     * @param late the nearest beat already fired, so the action runs now instead of being queued
     * @return false if the input missed its window and has to be cancelled
     */
    fun queue(action: RAction, timing: Timing, beat: Long, late: Boolean): Boolean {
        if (timing == Timing.MISS) {
            breakCombo()
            return false
        }
        if (late && lastActedBeat < beat) {
            perform(action, beat)
            return true
        }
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

    private fun perform(action: RAction, beat: Long) {
        lastActedBeat = beat
        combo++
        when (action) {
            is RAction.Move -> {
                val view = Vector2f(player.location.yaw, player.location.pitch)
                if (!moveDirection(action.direction, view, true)) {
                    player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.5f, 0.5f)
                }
            }

            RAction.Interact -> Unit
        }
    }

    private fun breakCombo() {
        combo = 0
    }

    private fun freeze() {
        FROZEN_ATTRIBUTES.forEach { attribute ->
            val instance = player.getAttribute(attribute) ?: return@forEach
            instance.removeModifier(FREEZE_KEY)
            instance.addTransientModifier(AttributeModifier(FREEZE_KEY, -1.0, AttributeModifier.Operation.MULTIPLY_SCALAR_1))
        }
    }

    private fun unfreeze() {
        FROZEN_ATTRIBUTES.forEach { attribute -> player.getAttribute(attribute)?.removeModifier(FREEZE_KEY) }
    }

    companion object {
        private val FREEZE_KEY = NamespacedKey(namespace, "rhythm.freeze")
        private val FROZEN_ATTRIBUTES = listOf(Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH, Attribute.STEP_HEIGHT)
    }
}
