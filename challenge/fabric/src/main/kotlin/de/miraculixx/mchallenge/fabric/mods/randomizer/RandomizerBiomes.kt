package de.miraculixx.mchallenge.fabric.mods.randomizer

import com.mojang.serialization.MapCodec
import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.WorldRule
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mutils.fabric.world.TempWorlds
import net.minecraft.core.Holder
import net.minecraft.core.registries.Registries
import net.minecraft.world.level.biome.Biome
import net.minecraft.world.level.biome.BiomeSource
import net.minecraft.world.level.biome.Biomes
import net.minecraft.world.level.biome.Climate
import net.minecraft.world.level.biome.NoiseBiomeResolver
import java.util.stream.Stream
import kotlin.random.Random

/**
 * New worlds with other biomes on the same land. Shuffled: every biome becomes another one, the same everywhere.
 * Full random: every few blocks a random biome
 */
class RandomizerBiomes(ctx: ChallengeContext) : FabricChallenge(ctx), WorldRule {
    private val random = ctx.bool("random")
    private val seed = Random.nextLong()
    private val pool: List<Holder<Biome>> = ctx.server.registryAccess().lookupOrThrow(Registries.BIOME).listElements()
        .filter { !it.`is`(Biomes.THE_VOID) }.toList()
    private val shuffled = ItemPools.shuffled(pool, pool, seed)

    override fun start(): Boolean {
        ctx.session.worlds.add(ctx.challenge, this)
        return true
    }

    override fun biomes(kind: TempWorlds.Kind, source: BiomeSource): BiomeSource = Randomized(source)

    private inner class Randomized(private val inner: BiomeSource) : BiomeSource() {
        override fun codec(): MapCodec<out BiomeSource> = MapCodec.unit(this)
        override fun collectPossibleBiomes(): Stream<Holder<Biome>> = pool.stream()

        override fun createResolver(sampler: Climate.Sampler) = wrap(inner.createResolver(sampler))

        override fun createResolverForChunk(sampler: Climate.Sampler, x: Int, y: Int, z: Int, sizeX: Int, sizeY: Int, sizeZ: Int) =
            wrap(inner.createResolverForChunk(sampler, x, y, z, sizeX, sizeY, sizeZ))

        private fun wrap(resolver: NoiseBiomeResolver) = NoiseBiomeResolver { x, y, z ->
            if (!random) return@NoiseBiomeResolver resolver.getNoiseBiome(x, y, z).let { shuffled[it] ?: it }
            val hash = (x * 73856093) xor (y * 19349663) xor (z * 83492791) xor seed.toInt()
            pool[Math.floorMod(hash, pool.size)]
        }
    }
}
