package de.miraculixx.mtimer.data

import kotlinx.serialization.Serializable

/** How the numbers are written, each with an example for 1 day, 2 hours, 5 minutes and 20 seconds */
@Serializable
enum class TimeFormat(val example: String) {
    CLOCK("1d 2:05:20"),
    DIGITAL("1d 02:05:20"),
    LETTERS("1d 2h 5m 20s"),
    SECONDS("93920s");
}

/** Everything the simple editor offers for one state of a design */
@Serializable
data class PartStyle(
    var format: TimeFormat = TimeFormat.CLOCK,
    var millis: Boolean = false,
    /** One color, or two and more for a gradient. Hex like `#FFAA00` */
    var colors: List<String> = listOf("#FFAA00"),
    var animated: Boolean = false,
    var bold: Boolean = true,
    var italic: Boolean = false,
    var before: String = "",
    var after: String = "",
) {
    fun copy() = PartStyle(format, millis, colors.toList(), animated, bold, italic, before, after)

    /** The design part this style stands for */
    fun build(): TimerDesignPart {
        fun value(two: Boolean, always: Boolean, suffix: String) = TimerDesignValue(two, always, "", suffix)
        val days = value(false, false, "d ")
        val (hours, minutes, seconds) = when (format) {
            TimeFormat.CLOCK -> Triple(value(false, false, ":"), value(true, true, ":"), value(true, true, ""))
            TimeFormat.DIGITAL -> Triple(value(true, true, ":"), value(true, true, ":"), value(true, true, ""))
            TimeFormat.LETTERS -> Triple(value(false, false, "h "), value(false, false, "m "), value(false, true, "s"))
            TimeFormat.SECONDS -> Triple(value(false, false, ""), value(false, false, ""), value(false, true, "s"))
        }
        val letters = format == TimeFormat.LETTERS
        val millis = TimerDesignValue(true, true, if (letters) " " else ".", if (letters) "ms" else "")
        val ms = if (this.millis) "<ms>" else ""
        val syntax = if (format == TimeFormat.SECONDS) "<prefix><total>${ms}s<suffix>" else "<prefix><d><h><m><s>$ms<suffix>"
        return TimerDesignPart(syntax, days, hours, minutes, seconds, millis, open() + escape(before), escape(after), if (animated && colors.size > 1) SPEED else 0f)
    }

    private fun open() = buildString {
        if (bold) append("<b>")
        if (italic) append("<i>")
        val valid = colors.filter { HEX.matches(it) }
        when {
            valid.size > 1 -> append("<gradient:${valid.joinToString(":")}${if (animated) ":<x>" else ""}>")
            valid.size == 1 -> append("<color:${valid[0]}>")
        }
    }

    companion object {
        const val SPEED = 0.03f
        val HEX = Regex("#[0-9a-fA-F]{6}")

        /** Text of the player is shown as it is, never read as a tag */
        fun escape(text: String) = text.replace("\\", "\\\\").replace("<", "\\<")

        /** Grey and quiet, like the paused look of the plate */
        fun paused(running: PartStyle) = running.copy().apply {
            colors = listOf("#AAAAAA")
            animated = false
            bold = false
            italic = true
        }
    }
}

/** A design made in the simple editor. Building it replaces the parts of the design */
@Serializable
data class TimerStyle(val running: PartStyle = PartStyle(), val idle: PartStyle = PartStyle.paused(PartStyle())) {
    fun apply(design: TimerDesign) = design.copy(running = running.build(), idle = idle.build(), style = this)
}
