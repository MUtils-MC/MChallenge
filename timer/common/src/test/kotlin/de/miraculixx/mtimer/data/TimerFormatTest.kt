package de.miraculixx.mtimer.data

import net.kyori.adventure.text.minimessage.MiniMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class TimerFormatTest {
    private val time = 1.days + 2.hours + 5.minutes + 20.seconds + 50.milliseconds
    private fun plain(style: PartStyle, time: kotlin.time.Duration = this.time) =
        MiniMessage.miniMessage().stripTags(TimerFormat.miniMessage(style.build(), time, 0f)).replace("\\<", "<")

    @Test
    fun formats() {
        assertEquals("1d 2:05:20", plain(PartStyle(TimeFormat.CLOCK)))
        assertEquals("1d 02:05:20", plain(PartStyle(TimeFormat.DIGITAL)))
        assertEquals("1d 2h 5m 20s", plain(PartStyle(TimeFormat.LETTERS)))
        assertEquals("93920s", plain(PartStyle(TimeFormat.SECONDS)))
        assertEquals("05:20", plain(PartStyle(TimeFormat.CLOCK), 5.minutes + 20.seconds))
        assertEquals("00:00", plain(PartStyle(TimeFormat.CLOCK), (-3).seconds))
    }

    @Test
    fun millis() {
        assertEquals("1d 2:05:20.050", plain(PartStyle(TimeFormat.CLOCK, millis = true)))
        assertEquals("1d 2h 5m 20s 050ms", plain(PartStyle(TimeFormat.LETTERS, millis = true)))
        assertEquals("93920.050s", plain(PartStyle(TimeFormat.SECONDS, millis = true)))
    }

    @Test
    fun textIsNeverATag() {
        val style = PartStyle(before = "<red>Time <s> ", after = " \\o/")
        assertEquals("<red>Time <s> 1d 2:05:20 \\o/", MiniMessage.miniMessage().deserialize(TimerFormat.miniMessage(style.build(), time, 0f)).let {
            net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(it)
        })
    }

    @Test
    fun colors() {
        assertEquals("<b><color:#FFAA00>", PartStyle().build().prefix)
        val gradient = PartStyle(colors = listOf("#707CF7", "#F658CF"), animated = true, bold = false).build()
        assertEquals("<gradient:#707CF7:#F658CF:<x>>", gradient.prefix)
        assertEquals(PartStyle.SPEED, gradient.animationSpeed)
        assertEquals("<gradient:#F658CF:#707CF7:0.5000>05:20", TimerFormat.miniMessage(gradient, 5.minutes + 20.seconds, 0.5f))
    }

    @Test
    fun presetsKeepTheirLook() {
        assertEquals("<b><gold>02:05:20", TimerFormat.miniMessage(TimerPresets.CLASSIC.design.running!!, 2.hours + 5.minutes + 20.seconds, 0f))
        assertEquals("1d 2h 5m 20s", MiniMessage.miniMessage().stripTags(TimerFormat.miniMessage(TimerPresets.GALAXY.design.running!!, time, 0f)))
    }

    @Test
    fun animatorWraps() {
        assertEquals(-0.98f, TimerFormat.animate(0.99f, 0.03f), 0.0001f)
        assertEquals(0.98f, TimerFormat.animate(-0.99f, -0.03f), 0.0001f)
    }

    /** Every frame of an animated gradient only changes the colors a little, also with many colors and where the animator wraps */
    @Test
    fun gradientLoopsSmoothly() {
        listOf(2, 3, 5).forEach { count ->
            val colors = listOf("#FF0000", "#00FF00", "#0000FF", "#FFFF00", "#FF00FF").take(count)
            val part = PartStyle(format = TimeFormat.LETTERS, colors = colors, animated = true, bold = false).build()
            var animator = -1f
            var last: List<Int>? = null
            repeat(200) {
                val component = MiniMessage.miniMessage().deserialize(TimerFormat.miniMessage(part, time, animator))
                val frame = ArrayList<Int>()
                fun collect(c: net.kyori.adventure.text.Component) {
                    if (c is net.kyori.adventure.text.TextComponent && c.content().isNotEmpty()) frame += c.color()!!.value()
                    c.children().forEach(::collect)
                }
                collect(component)
                last?.zip(frame)?.forEach { (a, b) ->
                    val jump = listOf(16, 8, 0).maxOf { shift -> kotlin.math.abs((a shr shift and 0xFF) - (b shr shift and 0xFF)) }
                    kotlin.test.assertTrue(jump <= 40, "$count colors jump by $jump at animator $animator")
                }
                last = frame
                animator = TimerFormat.animate(animator, 0.01f)
            }
        }
    }
}
