package de.miraculixx.mchallenge.fabric.challenge

import de.miraculixx.mchallenge.fabric.mods.simple.HPDrain
import de.miraculixx.mchallenge.fabric.mods.worldChanging.LowVision
import de.miraculixx.mchallenge.fabric.mods.worldChanging.WorldDecay
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mutils.fabric.network.ClientSupport

/** Only challenges listed here exist on Fabric */
object FabricChallenges {
    private class Entry(val clientSupport: ClientSupport, val factory: (ChallengeContext) -> FabricChallenge)

    private val entries = HashMap<Challenges, Entry>()

    init {
        register(Challenges.HP_DRAIN, ClientSupport.OPTIONAL, ::HPDrain)
        register(Challenges.WORLD_DECAY, ClientSupport.REQUIRED, ::WorldDecay)
        register(Challenges.LOW_VISION, ClientSupport.REQUIRED, ::LowVision)
    }

    val available get() = Challenges.entries.filter { it in entries }

    fun register(challenge: Challenges, clientSupport: ClientSupport, factory: (ChallengeContext) -> FabricChallenge) {
        entries[challenge] = Entry(clientSupport, factory)
    }

    fun unregister(challenge: Challenges) = entries.remove(challenge) != null

    fun find(name: String) = available.firstOrNull { it.name.equals(name, true) }
    fun clientSupport(challenge: Challenges) = entries[challenge]?.clientSupport ?: ClientSupport.NONE
    fun create(ctx: ChallengeContext) = entries.getValue(ctx.challenge).factory(ctx)
}
