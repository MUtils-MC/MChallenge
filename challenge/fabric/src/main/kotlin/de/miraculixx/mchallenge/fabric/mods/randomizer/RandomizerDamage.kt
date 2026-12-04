package de.miraculixx.mchallenge.fabric.mods.randomizer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mutils.fabric.event.EntityDamageEvent
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.LivingEntity
import kotlin.random.Random

/** Damage by mobs to players is random, or the same random value for each kind of mob in this world */
class RandomizerDamage(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val random = ctx.bool("random")
    private val fixed = Random(ctx.server.overworld().seed).let { rnd -> ItemPools.mobs.associateWith { rnd.nextInt(1, 20) } }

    init {
        ctx.listen<EntityDamageEvent> { event ->
            if (event.entity !is ServerPlayer) return@listen
            val attacker = event.source.entity as? LivingEntity ?: return@listen
            event.amount = (if (random) Random.nextInt(1, 20) else fixed[attacker.type] ?: 2).toFloat()
        }
    }
}
