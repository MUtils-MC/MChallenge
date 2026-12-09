package de.miraculixx.mchallenge.fabric

import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.command.registerCommands
import de.miraculixx.mchallenge.fabric.network.ChallengeNetwork
import de.miraculixx.mchallenge.fabric.network.registerMenu
import de.miraculixx.mchallenge.fabric.login.ServerLogin
import de.miraculixx.mchallenge.fabric.mods.force.Hunt
import de.miraculixx.mchallenge.fabric.mods.multiplayer.BlockAsync
import de.miraculixx.mchallenge.fabric.mods.multiplayer.RivalsCollect
import de.miraculixx.mchallenge.fabric.utility.WorldReset
import de.miraculixx.mchallenge.fabric.utility.registerUtilityCommands
import de.miraculixx.mchallenge.modules.ChallengeMetrics
import de.miraculixx.mchallenge.utils.config.ConfigManager
import de.miraculixx.mchallenge.utils.config.configFolder
import de.miraculixx.mcommons.text.*
import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.loader.api.FabricLoader
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.minecraft.server.MinecraftServer
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

internal val logger: Logger = LoggerFactory.getLogger("MChallenge")

object MChallengeFabric : ModInitializer {
    override fun onInitialize() {
        configFolder = FabricLoader.getInstance().configDir.resolve("MUtils/Challenges").toFile()
        consoleAudience = object : Audience {
            override fun sendMessage(message: Component) = logger.info(message.plainText())
        }
        prefix = cmp("MChallenge", cHighlight) + _prefixSeparator
        ConfigManager.settings
        ConfigManager.addConfigurable(ChallengeMetrics)
        WorldReset.onStart()

        ChallengeSession.registerLifecycle()
        registerCommands()
        registerUtilityCommands()
        Hunt.registerCommands()
        RivalsCollect.registerCommands()
        BlockAsync.registerCommands()
        registerMenu()
        ChallengeNetwork.register()
        ServerLogin.registerNetwork()
        ServerLifecycleEvents.SERVER_STARTED.register(::startMetrics)
    }

    /** Only once a world or server runs, clients that never host report nothing. Dev runs and game tests never report */
    private fun startMetrics(server: MinecraftServer) {
        if (FabricLoader.getInstance().isDevelopmentEnvironment) return
        val version = FabricLoader.getInstance().getModContainer("mchallenge").get().metadata.version.friendlyString
        ChallengeMetrics.start(ChallengeMetrics.Source(
            "Fabric", server.serverVersion, version, logger,
            { onServer { it.login.account != null } ?: false }, { 0 },
            { onServer { session -> session.enabled.mapTo(HashSet()) { it.name } } ?: emptySet() },
        ))
    }

    /** The session lives on the server thread, the report runs on its own */
    private fun <T> onServer(read: (ChallengeSession) -> T): T? {
        val session = ChallengeSession.current ?: return null
        return CompletableFuture.supplyAsync({ read(session) }, session.server).get(5, TimeUnit.SECONDS)
    }
}
