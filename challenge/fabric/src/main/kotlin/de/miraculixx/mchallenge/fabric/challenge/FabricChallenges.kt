package de.miraculixx.mchallenge.fabric.challenge

import de.miraculixx.mchallenge.fabric.mods.simple.HPDrain
import de.miraculixx.mchallenge.modules.challenges.Challenges

/** Only challenges listed here exist on Fabric */
object FabricChallenges {
    private val factories = mapOf<Challenges, (ChallengeContext) -> FabricChallenge>(
        Challenges.HP_DRAIN to ::HPDrain
    )

    val available = Challenges.entries.filter { it in factories }

    fun find(name: String) = available.firstOrNull { it.name.equals(name, true) }
    fun create(ctx: ChallengeContext) = factories.getValue(ctx.challenge)(ctx)
}
