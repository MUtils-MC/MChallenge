package de.miraculixx.mtimer.fabric

import com.mojang.serialization.Codec
import de.miraculixx.mcommons.serializer.jsonPretty
import de.miraculixx.mtimer.data.TimerData
import de.miraculixx.mtimer.data.TimerFormat
import de.miraculixx.mtimer.data.TimerPresets
import kotlinx.serialization.Serializable
import net.minecraft.resources.Identifier
import net.minecraft.util.datafix.DataFixTypes
import net.minecraft.world.level.saveddata.SavedData
import net.minecraft.world.level.saveddata.SavedDataType
import java.util.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** The global timer ([owner] null) or the personal timer of one player. Changes go through [TimerSession.change], so players see them */
class FabricTimer(val owner: UUID?) {
    var time = Duration.ZERO
        set(value) {
            field = if (value.isNegative()) Duration.ZERO else value
        }
    var running = false
        internal set
    var countUp = true
    var visible = true
    var designId: UUID = TimerPresets.CLASSIC.uuid
    var animator = 0f
        private set

    /** Time and direction to go back to, while a challenge uses the timer as its countdown */
    var own: Pair<Duration, Boolean>? = null
        internal set
    val synced get() = own != null

    val design get() = TimerConfig.designOrDefault(designId)
    val part get() = (if (running) design.running else design.idle) ?: TimerPresets.error.running!!
    val personal get() = owner != null

    fun miniMessage() = TimerFormat.miniMessage(part, time, animator)
    fun simple() = TimerFormat.simple(time)

    /** One tick of the game. @return true when a countdown just ran out */
    internal fun tick(): Boolean {
        animator = TimerFormat.animate(animator, part.animationSpeed)
        if (!running) return false
        if (countUp) {
            time += STEP
            return false
        }
        time -= STEP
        return time == Duration.ZERO
    }

    fun toData() = TimerData(designId, own?.first ?: time, visible, own?.second ?: countUp, owner)

    companion object {
        val STEP = 50.milliseconds

        fun of(data: TimerData) = FabricTimer(data.playerUUID).apply {
            designId = data.timerDesign
            time = data.time
            visible = data.isVisible
            countUp = data.countingUp
        }
    }
}

/** Time, direction, look and visibility of all timers, saved with the world. Running timers are paused when the world opens */
class TimerSave : SavedData() {
    var global = FabricTimer(null)
        private set
    val personal = HashMap<UUID, FabricTimer>()

    @Serializable
    private class Saved(val global: TimerData = TimerData(TimerPresets.CLASSIC.uuid), val personal: List<TimerData> = emptyList())

    companion object {
        val CODEC: Codec<TimerSave> = Codec.STRING.xmap({ text ->
            val saved = runCatching { jsonPretty.decodeFromString(Saved.serializer(), text) }.getOrElse { Saved() }
            TimerSave().apply {
                global = FabricTimer.of(saved.global.copy(playerUUID = null))
                saved.personal.forEach { data -> data.playerUUID?.let { personal[it] = FabricTimer.of(data) } }
            }
        }, { save -> jsonPretty.encodeToString(Saved.serializer(), Saved(save.global.toData(), save.personal.values.map { it.toData() })) })

        val TYPE = SavedDataType(Identifier.fromNamespaceAndPath("mtimer", "timers"), ::TimerSave, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE)
    }
}
