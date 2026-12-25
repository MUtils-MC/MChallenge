package de.miraculixx.mchallenge.fabric.mods.randomizer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mutils.fabric.event.LootGenerateEvent
import net.minecraft.core.registries.Registries
import net.minecraft.world.item.ItemStack
import kotlin.random.Random

/** Loot of chests and other containers becomes random items */
class RandomizerChests(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val enchanting = ctx.bool("enchanting")

    init {
        ctx.listen<LootGenerateEvent> { event ->
            val enchantments = event.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().toList()
            event.items.replaceAll { old ->
                val item = ItemStack(ItemPools.survival.random())
                item.count = old.count.coerceIn(1, item.maxStackSize)
                if (enchanting && Random.nextBoolean() && enchantments.isNotEmpty()) item.enchant(enchantments.random(), Random.nextInt(1, 4))
                item
            }
        }
    }
}
