package de.miraculixx.mtimer.module

import de.miraculixx.mcommons.serializer.miniMessage
import de.miraculixx.mcommons.text.cError
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mtimer.data.TimerFormat
import de.miraculixx.mtimer.data.TimerPresets
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.text.Component
import java.util.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

abstract class Timer(
    designID: UUID? = null,
    val playerID: UUID? = null,
) {
    var animator = 0.0f
    var time = Duration.ZERO
    abstract var running: Boolean
    var countUp = true
    var visible = true
    var design = designID?.let { TimerManager.getDesign(it) } ?: TimerManager.getDesign(TimerPresets.CLASSIC.uuid) ?: TimerPresets.error
        set(value) {
            bossBar.color(value.barColor)
            field = value
        }
    var remove = false
    val bossBar = BossBar.bossBar(cmp("Loading...", cError), 1f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS)

    val tickLogics: MutableList<((Duration) -> Unit)> = mutableListOf()
    val stopLogics: MutableList<(() -> Unit)> = mutableListOf()
    val startLogics: MutableList<(() -> Unit)> = mutableListOf()

    fun addTickLogic(onTick: (Duration) -> Unit) {
        tickLogics.add(onTick)
    }

    fun addStopLogic(onStop: () -> Unit) {
        stopLogics.add(onStop)
    }

    fun addStartLogic(onStart: () -> Unit) {
        startLogics.add(onStart)
    }

    fun disableTimer() {
        remove = true
        visible = false
        disableListener()
    }

    abstract fun disableListener()

    fun addTime(day: Int = 0, hour: Int = 0, min: Int = 0, sec: Int = 0): Boolean {
        val adder = day.days.plus(hour.hours).plus(min.minutes).plus(sec.seconds)
        return if (!(adder + time).isNegative()) {
            time += adder
            true
        } else false
    }

    fun buildSimple() = TimerFormat.simple(time)

    fun buildFormatted(running: Boolean): Component {
        val formatter = (if (running) design.running else design.idle) ?: return cmp("<invalid-design>", cError)
        return miniMessage.deserialize(TimerFormat.miniMessage(formatter, time, animator))
    }
}