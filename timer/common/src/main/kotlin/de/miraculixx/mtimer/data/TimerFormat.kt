package de.miraculixx.mtimer.data

import kotlin.time.Duration

/** Turns a time into the MiniMessage text of a design part. Same result on Paper, the Fabric server and the client */
object TimerFormat {
    /** @param animator phase of animated gradients, from -1 to 1 */
    fun miniMessage(part: TimerDesignPart, time: Duration, animator: Float): String {
        var syntax = part.syntax
        val shown = if (time.isNegative()) Duration.ZERO else time
        shown.toComponents { days, hours, minutes, seconds, nanos ->
            syntax = digit(syntax, "<d>", part.days, days.toInt())
            syntax = digit(syntax, "<h>", part.hours, hours)
            syntax = digit(syntax, "<m>", part.minutes, minutes)
            syntax = digit(syntax, "<s>", part.seconds, seconds)
            syntax = digit(syntax, "<ms>", part.millis, nanos / 1_000_000, 3)
        }
        // Prefix and suffix come last, so their text is never taken for a number
        syntax = syntax.replace("<total>", shown.inWholeSeconds.toString()).replace("<prefix>", part.prefix).replace("<suffix>", part.suffix)
        syntax = GRADIENT.replace(syntax) { gradient(it.groupValues[1].split(':'), animator) }
        return syntax.replace("<x>", number(animator.toDouble()))
    }

    private val GRADIENT = Regex("<gradient:([^<>]+):<x>>")

    /**
     * MiniMessage only loops a gradient of 2 colors smoothly: a negative phase reverses the colors, and a positive one moves them by
     * at most one color less than a full round. So the colors are moved by whole steps here and MiniMessage only gets the rest
     */
    private fun gradient(colors: List<String>, animator: Float): String {
        if (colors.size < 2) return "<gradient:${colors.joinToString(":")}:${number(animator.toDouble())}>"
        val shift = (animator + 1.0) / 2 * colors.size
        val whole = kotlin.math.floor(shift)
        val steps = whole.toInt().mod(colors.size)
        val phase = ((shift - whole) / (colors.size - 1)).coerceIn(0.0, 0.9999)
        return "<gradient:${(colors.drop(steps) + colors.take(steps)).joinToString(":")}:${number(phase)}>"
    }

    private fun number(value: Double) = "%.4f".format(java.util.Locale.ROOT, value)

    /** Plain text like `1:05:20`, for chat */
    fun simple(time: Duration) = buildString {
        val shown = if (time.isNegative()) Duration.ZERO else time
        shown.toComponents { days, hours, minutes, seconds, _ ->
            if (days > 0) append("${days}d ")
            if (shown.inWholeHours > 0) append("${pad(hours, 2)}:")
            append("${pad(minutes, 2)}:${pad(seconds, 2)}")
        }
    }

    /** Next phase of an animated gradient, it wraps around between -1 and 1 */
    fun animate(animator: Float, speed: Float): Float {
        val next = animator + speed
        return if (next > 1f) next - 2f else if (next < -1f) next + 2f else next
    }

    private fun digit(base: String, key: String, value: TimerDesignValue, number: Int, length: Int = 2): String {
        if (key !in base) return base
        val text = if (value.visibleOnNull || number > 0) "${value.prefix}${if (value.forcedTwoDigits) pad(number, length) else number}${value.suffix}" else ""
        return base.replace(key, text)
    }

    private fun pad(number: Int, length: Int) = number.toString().padStart(length, '0')
}
