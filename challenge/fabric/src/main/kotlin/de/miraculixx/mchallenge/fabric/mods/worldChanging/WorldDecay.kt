package de.miraculixx.mchallenge.fabric.mods.worldChanging

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mcommons.text.msg
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import net.minecraft.core.Holder
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks

/** Every step more kinds of blocks become invisible for everyone, until the whole world is gone */
class WorldDecay(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val delay = ctx.int("delay")
    private val steps = ctx.int("steps")
    private val hidden = ctx.globalState("hidden", ListSerializer(String.serializer()), emptyList())
    private val left = BuiltInRegistries.BLOCK.filter { !it.defaultBlockState().isAir && it !in KEEP }.shuffled().toMutableList()
    private val display = ctx.display("next", "white_stained_glass")
    private var done = 0
    private var remaining = delay

    init {
        ctx.task(20, 20) {
            if (done >= steps) return@task
            if (--remaining <= 0) decay()
            updateDisplay()
        }
    }

    override fun start(): Boolean {
        decay()
        updateDisplay()
        return true
    }

    private fun decay() {
        val count = left.size / (steps - done)
        // The ground stays for the first half, so the world does not fall apart at once
        val pool = if (done * 2 > steps) left else left.filterNot { it in GROUND }
        val gone = pool.take(count).toSet()
        left.removeAll(gone)
        hidden.value += gone.map { BuiltInRegistries.BLOCK.getKey(it).toString() }
        done++
        remaining = delay
        ctx.players.forEach { display.cue(it, Cue.LOSS, "${done * 100 / steps}%", Holder.direct(SoundEvents.ILLUSIONER_MIRROR_MOVE)) }
    }

    private fun updateDisplay() = display.update(
        remaining / delay.toFloat(), remaining,
        note = { player -> if (done >= steps) player.locale.msg("event.worldDecay.done") else null }
    ) { it.msg("items.ch.WORLD_DECAY.n") }

    private companion object {
        val KEEP = setOf<Block>(Blocks.LAVA, Blocks.BEDROCK)
        val GROUND = setOf<Block>(Blocks.STONE, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.SAND, Blocks.RED_SAND, Blocks.DEEPSLATE, Blocks.NETHERRACK)
    }
}
