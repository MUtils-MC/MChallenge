package de.miraculixx.mtimer.fabric.client

import net.fabricmc.api.ClientModInitializer

object MTimerFabricClient : ClientModInitializer {
    override fun onInitializeClient() {
        TimerHud.register()
        TimerMenu.register()
        TimerResults.register()
    }
}
