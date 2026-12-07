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
import de.miraculixx.mchallenge.utils.config.ConfigManager
import de.miraculixx.mchallenge.utils.config.configFolder
import de.miraculixx.mcommons.text.*
import net.fabricmc.api.ModInitializer
import net.fabricmc.loader.api.FabricLoader
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import org.slf4j.Logger
import org.slf4j.LoggerFactory

internal val logger: Logger = LoggerFactory.getLogger("MChallenge")

object MChallengeFabric : ModInitializer {
    override fun onInitialize() {
        configFolder = FabricLoader.getInstance().configDir.resolve("MUtils/Challenges").toFile()
        consoleAudience = object : Audience {
            override fun sendMessage(message: Component) = logger.info(message.plainText())
        }
        prefix = cmp("MChallenge", cHighlight) + _prefixSeparator
        ConfigManager.settings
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
    }
}
