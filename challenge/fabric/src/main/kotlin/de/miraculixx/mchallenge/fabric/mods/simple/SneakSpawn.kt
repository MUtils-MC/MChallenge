package de.miraculixx.mchallenge.fabric.mods.simple

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mutils.fabric.event.PlayerSneakEvent
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.ItemStack

/** Standing up after sneaking spawns a random mob, or a random item */
class SneakSpawn(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val mobs = ctx.bool("onlyMob")

    init {
        ctx.listen<PlayerSneakEvent> { event ->
            if (event.sneaking) return@listen
            val player = event.player
            val level = player.level()
            if (mobs) ItemPools.mobs.random().spawn(level, player.blockPosition(), EntitySpawnReason.TRIGGERED)
            else level.addFreshEntity(ItemEntity(level, player.x, player.y, player.z, ItemStack(ItemPools.survival.random())).apply {
                setPickUpDelay(30)
                setGlowingTag(true)
            })
        }
    }
}
