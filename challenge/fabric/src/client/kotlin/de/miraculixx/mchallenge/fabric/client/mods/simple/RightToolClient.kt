package de.miraculixx.mchallenge.fabric.client.mods.simple

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.mods.simple.RightTool
import de.miraculixx.mutils.fabric.event.ClientRules

/** A wrong tool does not even start to crack the block */
class RightToolClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    override fun start() {
        ClientRules.mining = { player, state -> ctx.paused || RightTool.allowedOnClient(player, state) }
    }

    override fun stop() {
        ClientRules.mining = null
    }
}
