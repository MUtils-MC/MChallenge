package de.miraculixx.mchallenge.fabric.mods.simple

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mutils.fabric.event.StackLimitEvent
import kotlinx.serialization.builtins.serializer

/** Slots of the own inventory hold only a few items. Items keep their real stack size, so trading and chests work as normal */
class StackLimit(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val limit = ctx.int("limit")

    init {
        ctx.globalState("limit", Int.serializer(), limit)
        ctx.listen<StackLimitEvent> { it.limit = limit }
    }
}
