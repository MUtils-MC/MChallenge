package de.miraculixx.mchallenge.fabric.client.mods.worldChanging

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mutils.fabric.client.render.HiddenBlocks
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import kotlin.jvm.optionals.getOrNull

/** Stays hidden while paused, the world does not come back */
class WorldDecayClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    private val hidden = ctx.state("hidden", ListSerializer(String.serializer()), emptyList()) { apply(it) }

    override fun start() = apply(hidden.value)
    override fun stop() = HiddenBlocks.remove(ctx.id)

    private fun apply(ids: List<String>) = HiddenBlocks.set(ctx.id, ids.mapNotNullTo(HashSet()) { id ->
        Identifier.tryParse(id)?.let { BuiltInRegistries.BLOCK.getOptional(it).getOrNull() }
    })
}
