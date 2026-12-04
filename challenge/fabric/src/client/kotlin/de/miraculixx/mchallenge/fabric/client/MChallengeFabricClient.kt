package de.miraculixx.mchallenge.fabric.client

import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.client.login.ClientLogin
import de.miraculixx.mchallenge.fabric.client.menu.ClientMenu
import de.miraculixx.mchallenge.fabric.client.mods.worldChanging.LowVisionClient
import de.miraculixx.mchallenge.fabric.client.mods.worldChanging.WorldDecayClient
import de.miraculixx.mchallenge.modules.challenges.Challenges
import net.fabricmc.api.ClientModInitializer

object MChallengeFabricClient : ClientModInitializer {
    override fun onInitializeClient() {
        ClientDisplays.register()
        ClientChallenges.register()
        ClientChallenges.register(Challenges.WORLD_DECAY.name, ::WorldDecayClient)
        ClientChallenges.register(Challenges.LOW_VISION.name, ::LowVisionClient)
        ClientMenu.register()
        ClientLogin.register()
    }
}
