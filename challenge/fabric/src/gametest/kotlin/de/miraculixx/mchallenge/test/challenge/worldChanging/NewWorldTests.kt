@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.worldChanging

import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import de.miraculixx.mutils.fabric.ServerScope
import de.miraculixx.mutils.fabric.world.TempWorlds.Kind
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.world.level.biome.Biomes
import net.minecraft.world.level.biome.FixedBiomeSource
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.Portal
import net.minecraft.world.level.storage.LevelResource
import java.io.File

/** Challenges that play in new worlds. They share one set of worlds, so they are tested together and alone */
object NewWorldTests : ChallengeTestGroup(Challenges.BLOCK_WORLD, Challenges.MINEFIELD_WORLD, Challenges.RANDOMIZER_BIOMES, Challenges.ONE_BIOME) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 100)
        combined(test, arena)
        oneBiome(test, arena)
        palette(test)
    }

    private fun MinecraftServer.worlds() = ChallengeSession.of(this)!!.worlds
    private fun MinecraftServer.temp() = ServerScope.of(this)!!.worlds

    private fun waitInside(test: ChallengeTestContext) = test.server.waitFor({ s -> s.playerList.players.first().level() in s.temp().all }, 1200)

    private fun combined(test: ChallengeTestContext, arena: Arena) {
        test.configure(Challenges.MINEFIELD_WORLD, "density" to 30)
        test.configure(Challenges.RANDOMIZER_BIOMES)
        test.start(Challenges.BLOCK_WORLD)
        waitInside(test)
        test.context.waitTicks(40)
        test.context.takeScreenshot("block-world")

        var top = ""
        val (main, mines, biomes) = test.server.computeOnServer<Triple<Float, Int, Int>, Exception> { s ->
            val level = s.worlds()[Kind.OVERWORLD]!!
            // A chunk away from the spawn, generated now
            val chunk = level.getChunk(4, 4)
            val counts = HashMap<net.minecraft.world.level.block.Block, Int>()
            var mines = 0
            for (x in 0..15) for (z in 0..15) for (y in level.minY until level.maxY) {
                val state = chunk.getBlockState(BlockPos(64 + x, y, 64 + z))
                if (state.`is`(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE)) mines++
                if (state.isAir || !state.fluidState.isEmpty || state.`is`(Blocks.BEDROCK) || state.`is`(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE)) continue
                counts.merge(state.block, 1, Int::plus)
            }
            top = counts.entries.sortedByDescending { it.value }.take(6).joinToString { "${it.key}=${it.value}" }
            val share = (counts.values.maxOrNull() ?: 0) / counts.values.sum().coerceAtLeast(1).toFloat()
            Triple(share, mines, level.chunkSource.generator.biomeSource.possibleBiomes().size)
        }
        check(main > 0.8f, "Block World: the main block is only ${main * 100}% of the chunk: $top")
        check(mines > 0, "Minefield: no mines in a chunk away from the spawn")
        check(biomes > 60, "Biome Randomizer: only $biomes biomes possible")

        portals(test)
        minefield(test)
        respawn(test)

        val folder = test.server.computeOnServer<File, Exception> { s -> s.getWorldPath(LevelResource.ROOT).resolve("dimensions/mutils/temp").toFile() }
        test.stop()
        val back = test.player { it.level().dimension() to it.blockPosition() }
        checkEquals(Level.OVERWORLD to arena.center, back, "back where the player was")
        checkEquals(0, test.server.computeOnServer<Int, Exception> { it.temp().all.size }, "temporary worlds left")
        check(folder.listFiles().isNullOrEmpty(), "temporary world folders left: ${folder.listFiles()?.map { it.name }}")
        arena.heal()
    }

    private fun portals(test: ChallengeTestContext) {
        val result = test.server.computeOnServer<List<String?>, Exception> { s ->
            val worlds = s.worlds()
            val player = s.playerList.players.first()
            fun go(block: net.minecraft.world.level.block.Block, from: ServerLevel) =
                (block as Portal).getPortalDestination(from, player, player.blockPosition())?.newLevel()?.dimension()?.identifier()?.path
            listOf(
                go(Blocks.NETHER_PORTAL, worlds[Kind.OVERWORLD]!!), go(Blocks.NETHER_PORTAL, worlds[Kind.NETHER]!!),
                go(Blocks.END_PORTAL, worlds[Kind.OVERWORLD]!!), go(Blocks.END_PORTAL, worlds[Kind.END]!!)
            )
        }
        val expected = test.server.computeOnServer<List<String?>, Exception> { s ->
            s.worlds().let { w -> listOf(Kind.NETHER, Kind.OVERWORLD, Kind.END, Kind.OVERWORLD).map { w[it]?.dimension()?.identifier()?.path } }
        }
        checkEquals(expected, result, "portal targets")
    }

    private fun minefield(test: ChallengeTestContext) {
        test.player {
            val level = it.level()
            val pos = it.blockPosition().east(2)
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState())
            level.setBlockAndUpdate(pos, Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState())
            it.setGameMode(net.minecraft.world.level.GameType.SURVIVAL)
        }
        test.context.runOnClient<Exception> { client -> client.player!!.let { it.setPos(it.x + 2, it.y, it.z) } }
        test.server.waitFor({ it.playerList.players.first().let { p -> p.health < 20f || !p.isAlive } }, 40)
        if (!test.player { it.isAlive }) test.waitForRespawn()
        // Broken by losing the block below
        test.player {
            val level = it.level()
            val pos = it.blockPosition().west(2)
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState())
            level.setBlockAndUpdate(pos, Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState())
            it.health = it.maxHealth
            level.destroyBlock(pos.below(), false)
        }
        test.server.waitFor({ it.playerList.players.first().let { p -> p.health < 20f || !p.isAlive } }, 40)
        if (!test.player { it.isAlive }) test.waitForRespawn()
    }

    private fun respawn(test: ChallengeTestContext) {
        test.player { it.kill(it.level()) }
        test.waitForRespawn()
        val level = test.player { it.level() }
        checkEquals(test.server.computeOnServer<ServerLevel?, Exception> { it.worlds()[Kind.OVERWORLD] }, level, "respawn world")
    }

    /** A nether biome in an overworld gets its own blocks */
    private fun palette(test: ChallengeTestContext) {
        val blocks = test.server.computeOnServer<Map<net.minecraft.world.level.block.Block, Int>, Exception> { s ->
            val temp = s.temp()
            val biome = s.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.SOUL_SAND_VALLEY)
            val level = temp.create("palette_test", Kind.OVERWORLD, 1L, temp.generator(Kind.OVERWORLD) { FixedBiomeSource(biome) })
            try {
                val chunk = level.getChunk(0, 0)
                val counts = HashMap<net.minecraft.world.level.block.Block, Int>()
                for (x in 0..15) for (z in 0..15) for (y in level.minY until level.maxY) counts.merge(chunk.getBlockState(BlockPos(x, y, z)).block, 1, Int::plus)
                counts
            } finally {
                temp.remove(level)
            }
        }
        val top = blocks.entries.sortedByDescending { it.value }.take(6).joinToString { "${it.key}=${it.value}" }
        check((blocks[Blocks.NETHERRACK] ?: 0) > 1000, "Soul sand valley in the overworld: no netherrack, $top")
        check((blocks[Blocks.SOUL_SAND] ?: 0) + (blocks[Blocks.SOUL_SOIL] ?: 0) > 0, "Soul sand valley in the overworld: no soul sand, $top")
        check((blocks[Blocks.STONE] ?: 0) < 100, "Soul sand valley in the overworld: still stone, $top")
    }

    private fun oneBiome(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.ONE_BIOME, "delay" to 6)
        waitInside(test)
        val first = test.player { it.level() }
        val biomeOf = { test.player { p -> p.level().getBiome(p.blockPosition()).unwrapKey().get().identifier().toString() } }
        val before = biomeOf()
        test.context.waitFor({ ClientDisplays.shown.any { it.id == "ONE_BIOME.next" } }, 40)
        test.context.takeScreenshot("one-biome")
        test.waitForCue("ONE_BIOME.next", Cue.NEWS, 200)
        val second = test.player { it.level() }
        check(first != second, "One Biome: still in the first world")
        check(test.server.computeOnServer<Boolean, Exception> { s -> first !in s.temp().all }, "One Biome: old world not removed")
        val after = biomeOf()
        check(before != after, "One Biome: same biome $before after the swap")
        test.stop()
        checkEquals(Level.OVERWORLD to arena.center, test.player { it.level().dimension() to it.blockPosition() }, "back where the player was")
        arena.heal()
    }
}
