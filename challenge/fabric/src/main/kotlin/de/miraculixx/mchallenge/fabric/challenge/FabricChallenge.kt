package de.miraculixx.mchallenge.fabric.challenge

import de.miraculixx.mutils.fabric.network.ClientSupport

abstract class FabricChallenge(protected val ctx: ChallengeContext) {
    open val clientSupport = ClientSupport.NONE

    open fun start(): Boolean = true
    open fun stop() = Unit
    abstract fun register()
    abstract fun unregister()
}
