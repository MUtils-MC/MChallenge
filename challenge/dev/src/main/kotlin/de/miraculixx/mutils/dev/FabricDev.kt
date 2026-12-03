package de.miraculixx.mutils.dev

import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.loader.api.FabricLoader

/** skip auth in LAN */
object FabricDev : ModInitializer {
    override fun onInitialize() {
        if (!FabricLoader.getInstance().isDevelopmentEnvironment) return
        ServerLifecycleEvents.SERVER_STARTED.register { if (!it.isDedicatedServer) it.setUsesAuthentication(false) }
    }
}
