package de.miraculixx.mchallenge.fabric.client.mods.misc

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.client.display.HudColors
import de.miraculixx.mchallenge.fabric.display.formatTime
import de.miraculixx.mchallenge.fabric.mods.misc.InTime
import de.miraculixx.mutils.fabric.client.render.EntityMarks
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent

/** The time of every entity nearby next to its name, red when it is almost over, with the last change */
class InTimeClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    private var labels = emptyMap<Int, InTime.Label>()

    init {
        ctx.event("labels", MapSerializer(Int.serializer(), InTime.Label.serializer())) {
            labels = it
            show()
        }
    }

    override fun paused(paused: Boolean) = show()
    override fun stop() = EntityMarks.remove(ctx.id)

    private fun show() = EntityMarks.label(ctx.id, labels.filterValues { !it.named }.mapValues { (_, label) -> text(label) })

    private fun text(label: InTime.Label): Component {
        val color = when {
            ctx.paused -> HudColors.TEXT_PAUSED
            label.seconds <= 30 -> HudColors.RED
            else -> HudColors.BLUE
        }
        val text: MutableComponent = Component.literal("⌛ ${formatTime(label.seconds)}").withColor(color)
        if (label.change != 0) text.append(Component.literal(" ${if (label.change > 0) "+" else ""}${label.change}s").withColor(if (label.change > 0) HudColors.GREEN else HudColors.RED))
        return text
    }
}
