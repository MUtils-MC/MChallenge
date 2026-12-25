@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.core

import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext
import net.fabricmc.fabric.impl.client.gametest.context.TestServerContextImpl
import net.minecraft.client.server.IntegratedServer
import net.minecraft.core.BlockPos
import net.minecraft.server.MinecraftServer
import net.minecraft.server.MinecraftServer.MultiplayerScope
import net.minecraft.util.HttpUtil
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.gamerules.GameRules
import net.minecraft.world.level.storage.LevelResource
import kotlin.io.path.exists
import kotlin.io.path.writeText

/** /reset in singleplayer: same folder, settings, game rules, data packs and LAN, new blocks and seed */
class WorldResetTests {
    private val marker = BlockPos(0, 250, 0)
    private val challenge = Challenges.HP_DRAIN

    fun run(context: ClientGameTestContext) = context.worldBuilder().create().use { world ->
        val folder = world.server.computeOnServer<_, Exception> { it.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize() }
        val seed = world.server.computeOnServer<_, Exception> { it.overworld().seed }
        val port = HttpUtil.getAvailablePort()
        val wasActive = world.server.computeOnServer<_, Exception> { ChallengeSession.of(it)!!.data(challenge).active }
        world.server.runOnServer<Exception> {
            it.overworld().setBlockAndUpdate(marker, Blocks.DIAMOND_BLOCK.defaultBlockState())
            it.gameRules.set(GameRules.KEEP_INVENTORY, true, it)
            ChallengeSession.of(it)!!.data(challenge).active = !wasActive
        }
        folder.resolve("datapacks").toFile().mkdirs()
        folder.resolve("datapacks/marker.txt").writeText("kept")
        context.runOnClient<Exception> { check(it.singleplayerServer!!.publishServer(MultiplayerScope.LAN, false, port), "LAN not opened") }

        var server = reset(context, world.server, "recreate")
        checkEquals(folder, server.computeOnServer<_, Exception> { it.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize() }, "world folder")
        checkEquals(seed, server.computeOnServer<_, Exception> { it.overworld().seed }, "seed with recreate")
        check(server.computeOnServer<_, Exception> { !it.overworld().getBlockState(marker).`is`(Blocks.DIAMOND_BLOCK) }, "old blocks still there")
        check(server.computeOnServer<_, Exception> { it.gameRules.get(GameRules.KEEP_INVENTORY) }, "game rule lost")
        checkEquals(!wasActive, server.computeOnServer<_, Exception> { ChallengeSession.of(it)!!.data(challenge).active }, "challenge setting")
        check(folder.resolve("datapacks/marker.txt").exists(), "data packs deleted")
        context.waitFor({ (it.singleplayerServer as IntegratedServer?)?.isPublished == true }, 100)
        checkEquals(port, context.computeOnClient<_, Exception> { it.singleplayerServer!!.port }, "LAN port")

        server = reset(context, server, "12345")
        checkEquals(12345L, server.computeOnServer<_, Exception> { it.overworld().seed }, "given seed")
        server = reset(context, server, null)
        check(server.computeOnServer<_, Exception> { it.overworld().seed } != 12345L, "random seed")
        server.runOnServer<Exception> { ChallengeSession.of(it)!!.data(challenge).active = wasActive }
    }

    private fun reset(context: ClientGameTestContext, server: TestServerContext, seed: String?): TestServerContext {
        val old = server.computeOnServer<MinecraftServer, Exception> { it }
        context.runOnClient<Exception> { it.player!!.connection.sendCommand(listOfNotNull("reset", seed).joinToString(" ")) }
        context.waitFor({ it.singleplayerServer.let { s -> s != null && s !== old } && it.player != null && it.gui.screen() == null }, 1200)
        val new = TestServerContextImpl(context.computeOnClient<MinecraftServer, Exception> { it.singleplayerServer!! })
        new.waitFor { ChallengeSession.of(it) != null }
        return new
    }
}
