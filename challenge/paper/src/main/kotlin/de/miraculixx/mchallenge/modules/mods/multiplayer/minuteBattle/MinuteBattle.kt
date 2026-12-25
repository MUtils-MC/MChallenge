package de.miraculixx.mchallenge.modules.mods.multiplayer.minuteBattle

import de.miraculixx.challenge.api.modules.challenges.Challenge

/** Fabric exclusive */
class MinuteBattle : Challenge {
    override fun start() = false
    override fun register() = Unit
    override fun unregister() = Unit
}
