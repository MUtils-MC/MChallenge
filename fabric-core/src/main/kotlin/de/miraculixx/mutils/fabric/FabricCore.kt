package de.miraculixx.mutils.fabric

import de.miraculixx.mutils.fabric.event.registerFabricEvents
import de.miraculixx.mutils.fabric.network.CoreNetwork
import net.fabricmc.api.ModInitializer
import org.slf4j.Logger
import org.slf4j.LoggerFactory

internal val logger: Logger = LoggerFactory.getLogger("MUtils")

object FabricCore : ModInitializer {
    override fun onInitialize() {
        CoreNetwork.register()
        ServerScope.register()
        registerFabricEvents()
    }
}
