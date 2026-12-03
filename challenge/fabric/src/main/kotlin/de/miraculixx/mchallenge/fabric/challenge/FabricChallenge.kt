package de.miraculixx.mchallenge.fabric.challenge

import de.miraculixx.mutils.fabric.network.ClientSupport

/** Listeners, tasks and displays made with [ctx] are paused and removed automatically */
abstract class FabricChallenge(protected val ctx: ChallengeContext) {
    open val clientSupport = ClientSupport.NONE

    /** @return false to cancel the start */
    open fun start(): Boolean = true
    open fun stop() = Unit

    /** On start and resume */
    open fun register() = Unit

    /** On pause and stop */
    open fun unregister() = Unit
}
