package de.miraculixx.mchallenge.fabric.mods.simple

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import net.kyori.adventure.text.Component
import de.miraculixx.mutils.fabric.event.EntityDamageEvent
import net.minecraft.server.level.ServerPlayer

/** Before armor, so armor only counts once. Players with the mod see the multiplier top left */
class DamageMultiplier(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val multiplier = ctx.double("multiplier")

    init {
        val text = "x" + if (multiplier % 1.0 == 0.0) multiplier.toInt() else multiplier
        ctx.badge("multiplier", "iron_sword").updateEach { DisplayContent(Component.text(text), 0f) }
        ctx.listen<EntityDamageEvent> { if (it.entity is ServerPlayer) it.amount *= multiplier.toFloat() }
    }
}
