package de.miraculixx.mchallenge.modules.mods.misc.rhythm.telegraph

import de.miraculixx.mchallenge.modules.mods.misc.rhythm.entity.RIntent
import de.miraculixx.mchallenge.modules.mods.misc.rhythm.grid.RhythmGrid
import org.bukkit.block.Block

/**
 * Shows the cell an actor will act on next beat.
 *
 * Minecraft's coloured debug markers are gone as of 26.2 - the debug protocol was replaced
 * by `DebugSubscriptions`, which has no marker entry and only pushes to clients that
 * subscribe. `ClientboundGameTestHighlightPosPacket` is the only highlight packet left and
 * carries neither a colour nor a lifetime. [DisplayTelegraph] is the stand-in; this
 * interface exists so swapping it out is a one-class change.
 */
interface Telegraph {
    fun show(block: Block, color: TelegraphColor)

    fun hide()

    /** Resolve where [intent] will land and mark it. */
    fun show(intent: RIntent, from: Block) {
        when (intent) {
            is RIntent.Step -> show(RhythmGrid.resolveStep(from, intent.direction, false).target, TelegraphColor.MOVE)
            is RIntent.Attack -> show(intent.target.location.block, TelegraphColor.ATTACK)
            is RIntent.Shoot -> show(from.getRelative(intent.direction), TelegraphColor.SHOOT)
            RIntent.Idle -> hide()
        }
    }
}
