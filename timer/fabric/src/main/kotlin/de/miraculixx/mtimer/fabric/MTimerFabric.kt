package de.miraculixx.mtimer.fabric

import net.fabricmc.api.ModInitializer
import org.slf4j.Logger
import org.slf4j.LoggerFactory

internal val logger: Logger = LoggerFactory.getLogger("MTimer")

object MTimerFabric : ModInitializer {
    override fun onInitialize() {
        TimerTexts.load()
        TimerConfig.load()
        TimerApi
        TimerSession.registerLifecycle()
        registerCommands()
        TimerNetwork.register()
    }
}
