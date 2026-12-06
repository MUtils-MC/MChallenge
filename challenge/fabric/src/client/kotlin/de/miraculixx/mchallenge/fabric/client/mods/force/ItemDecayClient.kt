package de.miraculixx.mchallenge.fabric.client.mods.force

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.client.display.HudColors
import de.miraculixx.mchallenge.fabric.mods.force.ItemDecay
import de.miraculixx.mchallenge.fabric.utils.ItemData
import de.miraculixx.mutils.fabric.client.render.ItemMarks
import kotlinx.serialization.builtins.serializer

/** A bar on every item that runs down until it disappears */
class ItemDecayClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    private val total = ctx.state("total", Int.serializer(), 1)
    private val id = ctx.state("id", Int.serializer(), 0)
    private var since = 0
    private val clock = ctx.state("clock", Int.serializer(), 0) { since = 0 }

    override fun start() = ItemMarks.set(ctx.id) { stack ->
        val data = ItemData.get(stack, ItemDecay.KEY)?.takeIf { it.getIntOr("id", 0) == id.value } ?: return@set null
        val left = (data.getIntOr("end", 0) - clock.value - since).coerceAtLeast(0)
        val share = left / total.value.coerceAtLeast(1).toFloat()
        val color = when {
            left <= 10 * 20 -> HudColors.RED
            share <= 0.25f -> HudColors.AMBER
            else -> HudColors.BLUE
        }
        ItemMarks.Mark(bar = share, barColor = color)
    }

    // The clock only comes every second
    override fun tick() {
        if (since < 19) since++
    }

    override fun stop() = ItemMarks.remove(ctx.id)
}
