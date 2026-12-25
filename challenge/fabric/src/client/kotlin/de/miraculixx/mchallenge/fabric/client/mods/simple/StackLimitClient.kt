package de.miraculixx.mchallenge.fabric.client.mods.simple

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mutils.fabric.event.ClientRules
import kotlinx.serialization.builtins.serializer

/** The own inventory stacks like on the server, so no item jumps back */
class StackLimitClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    private val limit = ctx.state("limit", Int.serializer(), 64) { update() }

    override fun start() = update()
    override fun paused(paused: Boolean) = update()

    override fun stop() {
        ClientRules.stackLimit = null
    }

    private fun update() {
        ClientRules.stackLimit = limit.value.takeUnless { ctx.paused }
    }
}
