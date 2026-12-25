package de.miraculixx.mchallenge.fabric.client

import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.client.login.ClientLogin
import de.miraculixx.mchallenge.fabric.client.menu.ClientMenu
import de.miraculixx.mchallenge.fabric.client.menu.HelpScreen
import de.miraculixx.mchallenge.fabric.client.mods.force.ItemDecayClient
import de.miraculixx.mchallenge.fabric.client.mods.misc.*
import de.miraculixx.mchallenge.fabric.client.mods.multiplayer.*
import de.miraculixx.mchallenge.fabric.client.mods.randomizer.ChunkRandomizerClient
import de.miraculixx.mchallenge.fabric.client.mods.simple.*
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
        ClientChallenges.register(Challenges.CHUNK_RANDOMIZER.name, ::ChunkRandomizerClient)
        ClientChallenges.register(Challenges.GHOST.name, ::GhostClient)
        ClientChallenges.register(Challenges.GRAVITY.name, ::GravityClient)
        ClientChallenges.register(Challenges.BLOCK_ASYNC.name, ::BlockAsyncClient)
        ClientChallenges.register(Challenges.BOOST_UP.name, ::BoostUpClient)
        ClientChallenges.register(Challenges.TICK_RATE.name, ::TickRateClient)
        ClientChallenges.register(Challenges.STACK_LIMIT.name, ::StackLimitClient)
        ClientChallenges.register(Challenges.FLY.name, ::FlyClient)
        ClientChallenges.register(Challenges.ITEM_DECAY.name, ::ItemDecayClient)
        ClientChallenges.register(Challenges.IN_TIME.name, ::InTimeClient)
        ClientChallenges.register(Challenges.PARTNER_ITEMS.name, ::TargetItemClient)
        ClientChallenges.register(Challenges.RIVALS_COLLECT.name, ::RivalsClient)
        ClientChallenges.register(Challenges.NO_SAME_ITEM.name, ::NoSameItemClient)
        ClientChallenges.register(Challenges.COLLECT_BATTLE.name, ::CollectBattleClient)
        ClientChallenges.register(Challenges.MINUTE_BATTLE.name, ::MinuteBattleClient)
        ClientChallenges.register(Challenges.TRON.name, ::TrailClient)
        ClientChallenges.register(Challenges.SNAKE.name, ::TrailClient)
        ClientChallenges.register(Challenges.LIMITED_SKILLS.name, ::LimitedSkillsClient)
        ClientChallenges.register(Challenges.ROCKET.name, ::RocketClient)
        TrafficLightHud.register()
        NoSameItemClient.register()
        GhostClient.register()
        RivalsClient.register()
        MinuteBattleHud.register()
        ClientMenu.register()
        HelpScreen.register()
        ClientLogin.register()
        ClientWorldReset.register()
    }
}
