package de.miraculixx.mchallenge.fabric.client.mods.misc

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.mods.misc.Gravity
import de.miraculixx.mutils.fabric.world.EntityGravity
import kotlinx.serialization.builtins.serializer

/** Items, projectiles, the own vehicle and swimming move with the same gravity as on the server */
class GravityClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    private val state = ctx.state("state", String.serializer(), Gravity.State.NORMAL.name) { apply() }

    override fun start() = apply()
    override fun paused(paused: Boolean) = apply()
    override fun stop() = EntityGravity.setClient(null)

    private fun apply() {
        val current = Gravity.State.entries.firstOrNull { it.name == state.value } ?: Gravity.State.NORMAL
        EntityGravity.setClient(if (ctx.paused) null else current.values)
    }
}
