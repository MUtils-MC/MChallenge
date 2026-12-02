package de.miraculixx.mchallenge.fabric.client

// TODO PLAN.md section 4
abstract class ClientChallenge(val id: String) {
    open fun start() = Unit
    open fun stop() = Unit
}
