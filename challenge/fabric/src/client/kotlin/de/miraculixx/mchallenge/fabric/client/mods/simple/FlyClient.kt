package de.miraculixx.mchallenge.fabric.client.mods.simple

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mutils.fabric.event.ClientRules

/** The own player can glide without an elytra, also with the jump key like with one */
class FlyClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    override fun start() = paused(ctx.paused)

    override fun paused(paused: Boolean) {
        ClientRules.glide = !paused
    }

    override fun stop() {
        ClientRules.glide = false
    }
}
