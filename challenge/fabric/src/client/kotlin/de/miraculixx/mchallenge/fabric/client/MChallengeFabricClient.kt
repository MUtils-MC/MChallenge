package de.miraculixx.mchallenge.fabric.client

import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.client.login.ClientLogin
import de.miraculixx.mchallenge.fabric.client.menu.ClientMenu
import de.miraculixx.mchallenge.fabric.client.menu.MenuThemes
import de.miraculixx.mchallenge.fabric.client.mods.misc.AnvilCrusherClient
import de.miraculixx.mchallenge.fabric.client.mods.misc.BlockWallClient
import de.miraculixx.mchallenge.fabric.client.mods.misc.TrafficLightHud
import de.miraculixx.mchallenge.fabric.client.mods.simple.BoostUpClient
import de.miraculixx.mchallenge.fabric.client.mods.simple.RightToolClient
import de.miraculixx.mchallenge.fabric.client.mods.simple.StayAwayClient
import de.miraculixx.mchallenge.fabric.client.mods.simple.TickRateClient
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
        ClientChallenges.register(Challenges.STAY_AWAY.name, ::StayAwayClient)
        ClientChallenges.register(Challenges.RIGHT_TOOL.name, ::RightToolClient)
        ClientChallenges.register(Challenges.ANVIL_CRUSHER.name, ::AnvilCrusherClient)
        ClientChallenges.register(Challenges.BLOCK_WALL.name, ::BlockWallClient)
        ClientChallenges.register(Challenges.BOOST_UP.name, ::BoostUpClient)
        ClientChallenges.register(Challenges.TICK_RATE.name, ::TickRateClient)
        TrafficLightHud.register()
        MenuThemes.load()
        ClientMenu.register()
        ClientLogin.register()
    }
}
