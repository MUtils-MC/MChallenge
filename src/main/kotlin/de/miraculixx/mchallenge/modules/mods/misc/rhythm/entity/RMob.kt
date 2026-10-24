package de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity

import de.miraculixx.mchallenge.modules.mods.misc.rhythm.RhythmContext
import de.miraculixx.mchallenge.modules.mods.misc.rhythm.grid.RhythmGrid
import de.miraculixx.mchallenge.modules.mods.misc.rhythm.telegraph.DisplayTelegraph
import org.bukkit.GameMode
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import kotlin.random.Random

/**
 * A mob under the beat. Vanilla AI is off - the mob decides an [RIntent] one beat ahead,
 * shows it, and performs it on the next beat it is due.
 */
abstract class RMob(protected val mob: Mob, protected val context: RhythmContext) : RActor(mob) {
    private val telegraph = DisplayTelegraph()
    private var intent: RIntent = RIntent.Idle

    /** Beats between two actions. 1 acts every beat, 2 every other one. */
    protected open val beatInterval: Int = 1

    /**
     * Spreads mobs of the same interval over different beats so they do not act in lockstep.
     * Lazy because [beatInterval] is an override - reading it from this constructor would see
     * the base class default, not the subclass value.
     */
    private val beatOffset by lazy { Random.nextInt(beatInterval.coerceAtLeast(1)) }

    private var attackCooldown = 0

    /** False on the beat right after a hit, so no mob attacks on two beats in a row. */
    protected val canAttack get() = attackCooldown == 0

    var isStunned = false

    override fun onSpawn() {
        mob.setAI(false)
        mob.setGravity(false)
    }

    override fun stop() {
        telegraph.hide()
        mob.setAI(true)
        mob.setGravity(true)
    }

    final override fun beat(beat: Long) {
        if ((beat + beatOffset) % beatInterval.coerceAtLeast(1) != 0L) return
        if (attackCooldown > 0) attackCooldown--
        if (mob.fireTicks > 0) mob.damage(1.0)

        act(intent)

        intent = when {
            isStunned -> {
                isStunned = false
                RIntent.Idle
            }

            else -> decide()
        }
        if (context.settings.telegraphs) telegraph.show(intent, block) else telegraph.hide()
    }

    /** Pick what to do on the next beat. Called after acting, so it sees the new position. */
    protected abstract fun decide(): RIntent

    protected open fun act(intent: RIntent) {
        when (intent) {
            is RIntent.Step -> step(intent.direction)

            is RIntent.Attack -> {
                if (!intent.target.isValid) return
                RhythmGrid.towards(block, intent.target.location.block)?.let { face(it) }
                mob.attack(intent.target)
                attackCooldown = context.settings.attackCooldownBeats
            }

            is RIntent.Shoot -> {
                face(intent.direction)
                context.projectiles.launch(mob, block, intent.direction)
                attackCooldown = context.settings.attackCooldownBeats
            }

            RIntent.Idle -> Unit
        }
    }

    protected fun nearestPlayer(): Player? = mob.location.getNearbyPlayers(context.settings.mobRange)
        .filter { it.gameMode == GameMode.SURVIVAL || it.gameMode == GameMode.ADVENTURE }
        .minByOrNull { it.location.distanceSquared(mob.location) }

    /** Step towards [target] on the dominant axis, falling back to the other when blocked. */
    protected fun stepTowards(target: Block) = stepOn(RhythmGrid.towards(block, target), RhythmGrid.secondary(block, target))

    /** Back away from [target], keeping the same dominant/fallback rule. */
    protected fun stepAwayFrom(target: Block) =
        stepOn(RhythmGrid.away(block, target), RhythmGrid.secondary(block, target)?.oppositeFace)

    /**
     * Step onto [target]'s row or column. Takes the minor axis first, which is the one that
     * has to reach zero for the two cells to line up - and, unlike [stepTowards], leaves the
     * Chebyshev distance alone, so a mob holding a range band cannot oscillate in and out of it.
     */
    protected fun stepAligning(target: Block) = stepOn(RhythmGrid.secondary(block, target), RhythmGrid.towards(block, target))

    protected fun wander(): RIntent =
        if (Random.nextBoolean()) RIntent.Idle else RIntent.Step(RhythmGrid.CARDINALS.random())

    private fun stepOn(primary: BlockFace?, fallback: BlockFace?): RIntent {
        primary?.let { if (!RhythmGrid.resolveStep(block, it, false).blocked) return RIntent.Step(it) }
        fallback?.let { if (!RhythmGrid.resolveStep(block, it, false).blocked) return RIntent.Step(it) }
        return RIntent.Idle
    }
}
