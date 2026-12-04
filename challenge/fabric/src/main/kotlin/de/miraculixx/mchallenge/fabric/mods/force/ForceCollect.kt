package de.miraculixx.mchallenge.fabric.mods.force

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.utils.AreaIcons
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mchallenge.fabric.utils.broadcast
import de.miraculixx.mcommons.serializer.miniMessage
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mcommons.text.plus
import net.minecraft.core.Holder
import net.minecraft.core.registries.Registries
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.tags.BiomeTags
import net.minecraft.world.item.Item
import net.minecraft.world.level.biome.Biome

/** After a break a goal appears. Who has not reached it when the time is up dies */
class ForceCollect(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private sealed interface Goal {
        val key: String
        val icon: String
        val name: String
        fun reached(player: ServerPlayer): Boolean
    }

    private class Height(val y: Int) : Goal {
        override val key = "event.forceHunt.height"
        override val icon = "ladder"
        override val name = "$y"
        override fun reached(player: ServerPlayer) = player.blockY == y
    }

    private class InBiome(val biome: Holder.Reference<Biome>) : Goal {
        private val id = biome.key().identifier()
        override val key = "event.forceHunt.biome"
        override val icon = AreaIcons.biome(biome)
        override val name = "<lang:biome.${id.namespace}.${id.path}>"
        override fun reached(player: ServerPlayer) = player.level().getBiome(player.blockPosition()).`is`(biome.key())
    }

    private class Collect(val item: Item) : Goal {
        override val key = "event.forceHunt.item"
        override val icon = ItemPools.id(item)
        override val name = "<lang:${item.descriptionId}>"
        override fun reached(player: ServerPlayer) = player.inventory.contains { it.item == item }
    }

    private val cooldown = range(ctx.int("times.minCooldown"), ctx.int("times.maxCooldown"))
    private val huntTime = range(ctx.int("times.minTime"), ctx.int("times.maxTime"))
    private val types = listOfNotNull("items".takeIf { ctx.bool("objects.items") }, "biomes".takeIf { ctx.bool("objects.biomes") }, "height".takeIf { ctx.bool("objects.height") })
    private val display = ctx.display("goal", "chest")
    private var goal: Goal? = null
    private var total = cooldown.random()
    private var remaining = total

    init {
        ctx.task(20, 20) {
            if (--remaining <= 0) if (goal == null) newGoal() else endGoal()
            update()
        }
    }

    override fun start(): Boolean {
        if (types.isEmpty()) {
            ctx.server.broadcast("event.forceHunt.noGoals")
            return false
        }
        update()
        return true
    }

    private fun newGoal() {
        val level = ctx.server.overworld()
        goal = when (types.random()) {
            "height" -> Height((level.minY..level.maxY).random())
            "biomes" -> InBiome(ctx.server.registryAccess().lookupOrThrow(Registries.BIOME).listElements().toList()
                .filterNot { it.`is`(BiomeTags.IS_END) }.random())
            else -> Collect(ItemPools.survival.random())
        }
        total = huntTime.random()
        remaining = total
        ctx.players.forEach { display.cue(it, Cue.NEWS, null, SoundEvents.PUFFER_FISH_BLOW_OUT) }
    }

    private fun endGoal() {
        val goal = goal ?: return
        ctx.playing.forEach { player ->
            if (goal.reached(player)) display.cue(player, Cue.GAIN, null, SoundEvents.NOTE_BLOCK_FLUTE.value())
            else ctx.kill(player, "forceHunt")
        }
        this.goal = null
        total = cooldown.random()
        remaining = total
    }

    private fun update() {
        val goal = goal
        if (goal == null) display.update(remaining / total.toFloat()) { it.msg("event.forceHunt.waiting") }
        else display.update(remaining / total.toFloat(), remaining, icon = goal.icon) { it.msg(goal.key) + cmp(" ") + miniMessage.deserialize(goal.name) }
    }

    private companion object {
        fun range(a: Int, b: Int) = minOf(a, b)..maxOf(a, b)
    }
}
