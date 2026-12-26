package de.miraculixx.mchallenge.fabric.mods.worldChanging

import com.mojang.serialization.MapCodec
import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.ChallengeWorlds
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.WorldRule
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.utils.AreaIcons
import de.miraculixx.mutils.fabric.world.TempWorlds
import net.minecraft.core.Holder
import net.minecraft.core.registries.Registries
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.level.biome.Biome
import net.minecraft.world.level.biome.BiomeSource
import net.minecraft.world.level.biome.Biomes
import net.minecraft.world.level.biome.Climate
import net.kyori.adventure.text.Component as Text
import net.minecraft.world.level.biome.NoiseBiomeResolver
import java.util.stream.Stream

/** New worlds with only one biome. Every few seconds everyone moves to new worlds with the next biome, at the same spot */
class OneBiome(ctx: ChallengeContext) : FabricChallenge(ctx), WorldRule {
    private val delay = ctx.int("delay")
    private val all: List<Holder<Biome>> = ctx.server.registryAccess().lookupOrThrow(Registries.BIOME).listElements()
        .filter { !it.`is`(Biomes.THE_VOID) }.toList()
    private val queue = ArrayList<Holder<Biome>>()
    private var biome = next()
    private var shown = biome
    private var remaining = delay
    private var prepared: ChallengeWorlds.Next? = null
    private val display = ctx.display("next", "filled_map")

    init {
        ctx.task(20, 20) {
            remaining--
            if (remaining == PREPARE.coerceAtMost(delay / 2) && prepared == null) {
                biome = next()
                prepared = ctx.session.worlds.prepare()
            }
            if (remaining <= 0) swap()
            update()
        }
    }

    override fun start(): Boolean {
        ctx.session.worlds.add(ctx.challenge, this)
        update()
        return true
    }

    override fun biomes(kind: TempWorlds.Kind, source: BiomeSource): BiomeSource = Single(biome)

    private fun swap() {
        remaining = delay
        val next = prepared ?: run {
            biome = next()
            ctx.session.worlds.prepare()
        }
        prepared = null
        ctx.session.worlds.swap(next)
        shown = biome
        ctx.players.forEach { display.cue(it, Cue.NEWS, null, SoundEvents.ENDERMAN_TELEPORT) }
    }

    private fun update() = display.update(remaining / delay.toFloat(), remaining, icon = AreaIcons.biome(shown)) { name(shown) }

    private fun name(biome: Holder<Biome>): Text =
        biome.unwrapKey().map<Text> { Text.translatable("biome.${it.identifier().namespace}.${it.identifier().path}") }.orElse(Text.text("?"))

    private fun next(): Holder<Biome> {
        if (queue.isEmpty()) queue.addAll(all.shuffled())
        return queue.removeLast()
    }

    private class Single(private val biome: Holder<Biome>) : BiomeSource() {
        override fun codec(): MapCodec<out BiomeSource> = MapCodec.unit(this)
        override fun collectPossibleBiomes(): Stream<Holder<Biome>> = Stream.of(biome)
        override fun createResolver(sampler: Climate.Sampler) = NoiseBiomeResolver { _, _, _ -> biome }
    }

    private companion object {
        const val PREPARE = 10
    }
}
