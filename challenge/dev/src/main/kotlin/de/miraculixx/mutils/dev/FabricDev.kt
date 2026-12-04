package de.miraculixx.mutils.dev

import de.miraculixx.mchallenge.fabric.login.ServerLogin
import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.loader.api.FabricLoader

/** Skips auth in LAN and gives premium without an account */
object FabricDev : ModInitializer {
    override fun onInitialize() {
        val loader = FabricLoader.getInstance()
        if (!loader.isDevelopmentEnvironment) return
        // The vanilla client runs without our mod
        if (loader.isModLoaded("mchallenge")) ServerLogin.devPremium = true
        ServerLifecycleEvents.SERVER_STARTED.register { if (!it.isDedicatedServer) it.setUsesAuthentication(false) }
    }
}
