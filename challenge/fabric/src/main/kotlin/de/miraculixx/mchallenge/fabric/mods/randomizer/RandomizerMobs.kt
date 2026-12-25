package de.miraculixx.mchallenge.fabric.mods.randomizer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mutils.fabric.event.EntitySpawnEvent
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.Mob
import kotlin.random.Random

/** Every mob is replaced by another one before it spawns, the same for the same mob */
class RandomizerMobs(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val random = ctx.bool("random")
    private val map = Random(ctx.server.overworld().seed).let { ItemPools.shuffled(ItemPools.randomMobs, ItemPools.randomMobs, it.nextLong()) }
    private var spawning = false

    init {
        ctx.listen<EntitySpawnEvent> { event ->
            val old = event.entity as? Mob ?: return@listen
            if (spawning || old.type !in map) return@listen
            event.cancelled = true
            // Told as spawned, otherwise beehives keep trying to release their bee
            event.replaced = true
            // Mobs that split or call others must not fill the world
            if (event.level.getEntitiesOfClass(Mob::class.java, old.boundingBox.inflate(10.0, 20.0, 10.0)).size > MAX_NEARBY) return@listen
            val type = if (random) ItemPools.randomMobs.random() else map.getValue(old.type)
            val mob = type.create(event.level, EntitySpawnReason.EVENT) ?: return@listen
            mob.snapTo(old.x, old.y, old.z, old.yRot, old.xRot)
            (mob as? Mob)?.finalizeSpawn(event.level, event.level.getCurrentDifficultyAt(old.blockPosition()), EntitySpawnReason.NATURAL, null)
            spawning = true
            try {
                event.level.addFreshEntityWithPassengers(mob)
            } finally {
                spawning = false
            }
        }
    }

    private companion object {
        const val MAX_NEARBY = 6
    }
}
