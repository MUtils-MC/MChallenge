package de.miraculixx.mchallenge.fabric.challenge

/** Listeners, tasks and displays made with [ctx] are paused and removed automatically */
abstract class FabricChallenge(protected val ctx: ChallengeContext) {
    /** False for battles where players respawn and play on, then a death does not end the run of MTimer */
    open val deathsCount get() = true

    /** @return false to cancel the start */
    open fun start(): Boolean = true
    open fun stop() = Unit

    /** On start and resume */
    open fun register() = Unit

    /** On pause and stop */
    open fun unregister() = Unit
}
