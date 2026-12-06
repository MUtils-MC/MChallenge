package de.miraculixx.mchallenge.fabric.mods.randomizer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mutils.fabric.event.EntityExperienceEvent
import de.miraculixx.mutils.fabric.event.EntityLootEvent
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import kotlin.random.Random

/** Mobs drop the loot and experience of another mob, or random items in item mode. Equipment drops stay */
class RandomizerEntity(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val random = ctx.bool("random")
    private val itemMode = ctx.bool("itemMode")
    private val rnd = Random(ctx.server.overworld().seed)
    private val mobs = ItemPools.mobs.shuffled(rnd)
    private val loot = ItemPools.shuffled(mobs, mobs, rnd.nextLong())
    private val items: Map<EntityType<*>, List<Item>> = ItemPools.survival.shuffled(rnd).let { all ->
        val chunks = all.chunked((all.size / mobs.size).coerceAtLeast(1))
        mobs.associateWith { chunks.random(rnd) }
    }

    private val samples = HashMap<EntityType<*>, LivingEntity?>()

    init {
        ctx.listen<EntityExperienceEvent> { event ->
            val entity = event.entity
            if (entity is Player || entity.type !in loot) return@listen
            val type = if (random) mobs.random() else loot.getValue(entity.type)
            val level = entity.level() as ServerLevel
            val sample = samples.getOrPut(type) { type.create(level, EntitySpawnReason.LOAD) as? LivingEntity } ?: return@listen
            event.amount = sample.getExperienceReward(level, event.killer)
        }
        ctx.listen<EntityLootEvent> { event ->
            val entity = event.entity
            if (entity is Player || entity.type !in loot) return@listen
            if (!itemMode) {
                val type = if (random) mobs.random() else loot.getValue(entity.type)
                event.table = type.defaultLootTable.orElse(null)
                return@listen
            }
            event.table = null
            val pool = if (random) ItemPools.survival else items.getValue(entity.type)
            repeat((1..3).random()) { entity.spawnAtLocation(entity.level() as ServerLevel, ItemStack(pool.random())) }
        }
    }
}
