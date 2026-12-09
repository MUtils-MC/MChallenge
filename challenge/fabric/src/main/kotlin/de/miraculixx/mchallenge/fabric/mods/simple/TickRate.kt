package de.miraculixx.mchallenge.fabric.mods.simple

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mcommons.text.plus
import net.minecraft.sounds.SoundEvents
import net.minecraft.util.Util
import kotlin.math.roundToInt

/**
 * Tick speed changes up and down, client users are also from >20TPS effected
 */
class TickRate(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val ticks = range(ctx.int("ticks.min"), ctx.int("ticks.max"))
    private val timings = range(ctx.int("timings.min"), ctx.int("timings.max"))
    private val display = ctx.display("speed", "clock")
    private val manager get() = ctx.server.tickRateManager()
    private var rate = NORMAL
    private var from = NORMAL
    private var to = NORMAL
    private var changeStart = 0L
    private var nextChange = 0L
    private var last = 0L

    init {
        ctx.task(1, 1) { tick() }
    }

    override fun start(): Boolean {
        nextChange = timings.random() * SECOND
        updateDisplay()
        return true
    }

    // The rest of the game runs at normal speed while paused
    override fun register() {
        last = Util.getMillis()
        manager.setTickRate(rate)
    }

    override fun unregister() = manager.setTickRate(NORMAL)

    private fun tick() {
        val now = Util.getMillis()
        val passed = now - last
        last = now
        if (rate != to) {
            val step = (((now - changeStart) / TICK).toInt() + 1).coerceAtMost(STEPS)
            rate = from + (to - from) * step / STEPS
            manager.setTickRate(rate)
            updateDisplay()
        }
        nextChange -= passed
        if (nextChange > 0) return
        nextChange = timings.random() * SECOND
        val next = ticks.random().toFloat()
        if (next == rate) return
        from = rate
        to = next
        changeStart = now
        val up = to > from
        ctx.players.forEach { display.cue(it, Cue.NEWS, if (up) "↑" else "↓", if (up) SoundEvents.BEACON_POWER_SELECT else SoundEvents.BEACON_DEACTIVATE) }
    }

    private fun updateDisplay() = display.update(rate / ticks.last) { it.msg("event.tickRate.gameSpeed") + cmp(" ${(rate / NORMAL * 100).roundToInt()}%") }

    override fun stop() = manager.setTickRate(NORMAL)

    private companion object {
        const val NORMAL = 20f
        const val TICK = 50L
        const val SECOND = 1000L
        const val STEPS = 20
        fun range(a: Int, b: Int) = minOf(a, b)..maxOf(a, b)
    }
}
