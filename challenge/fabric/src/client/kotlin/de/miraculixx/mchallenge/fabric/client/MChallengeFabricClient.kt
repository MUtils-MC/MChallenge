package de.miraculixx.mchallenge.fabric.client

import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.client.login.ClientLogin
import de.miraculixx.mchallenge.fabric.client.menu.ClientMenu
import net.fabricmc.api.ClientModInitializer

object MChallengeFabricClient : ClientModInitializer {
    override fun onInitializeClient() {
        ClientDisplays.register()
        ClientMenu.register()
        ClientLogin.register()
    }
}
