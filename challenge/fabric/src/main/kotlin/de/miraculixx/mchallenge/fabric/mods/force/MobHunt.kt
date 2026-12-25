package de.miraculixx.mchallenge.fabric.mods.force

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mutils.fabric.event.EntityDiedEvent
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntityType

class MobHunt(ctx: ChallengeContext) : Hunt<EntityType<*>>(ctx, "mob_hunt", "phantom_spawn_egg") {
    override val all get() = ItemPools.mobs

    init {
        ctx.listen<EntityDiedEvent> { event ->
            val killer = event.source.entity as? ServerPlayer ?: return@listen
            if (event.entity.type == target) found(killer.plainTextName)
        }
    }

    override fun id(entry: EntityType<*>) = BuiltInRegistries.ENTITY_TYPE.getKey(entry).toString()
    override fun name(entry: EntityType<*>) = "<lang:${entry.descriptionId}>"
    override fun icon(entry: EntityType<*>) = ItemPools.eggOf(entry)
}
