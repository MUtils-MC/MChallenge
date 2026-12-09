package de.miraculixx.mchallenge.fabric.client.mods.simple

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mutils.fabric.event.ClientRules

/** The own player also gets faster when the game speed is above normal. Players without the mod only get slower */
class TickRateClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    override fun start() {
        ClientRules.fasterTicks = true
    }

    override fun stop() {
        ClientRules.fasterTicks = false
    }
}
