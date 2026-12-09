package de.miraculixx.mchallenge.fabric.mods.worldChanging

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.world.item.Item
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import kotlin.jvm.optionals.getOrNull

/** Every player picks a few blocks once. All other blocks are invisible for them */
class LowVision(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val amount = ctx.int("amount").coerceAtMost(BlockChoices.all.size)
    private val chosen = ctx.playerState("chosen", ListSerializer(String.serializer()).nullable, null)

    init {
        ctx.globalState("amount", Int.serializer(), amount)
        ctx.request("choose", ListSerializer(String.serializer())) { player, items ->
            val valid = items.distinct().filter { BlockChoices.find(it) != null }
            if (chosen[player] == null && valid.size == amount) chosen[player] = valid
        }
    }
}

/** What a player can pick in Low Vision: an item and the blocks it stands for. Blocks without an item can not be picked */
object BlockChoices {
    private val blocks by lazy { BuiltInRegistries.BLOCK.filter { !it.defaultBlockState().isAir && it != Blocks.LAVA } }

    val all: Map<Item, List<Block>> by lazy {
        blocks.groupBy { itemOf(it) }.filterKeys { it != Items.AIR }.entries
            .sortedBy { BuiltInRegistries.ITEM.getId(it.key) }.associate { it.key to it.value }
    }

    fun id(item: Item) = BuiltInRegistries.ITEM.getKey(item).toString()
    fun find(id: String) = Identifier.tryParse(id)?.let { BuiltInRegistries.ITEM.getOptional(it).getOrNull() }?.takeIf { it in all }

    /** Lava always stays visible, it would be unfair to walk into it */
    fun hiddenFor(items: List<String>): Set<Block> {
        val visible = items.mapNotNull { find(it) }.flatMap { all.getValue(it) }.toSet()
        return blocks.filterTo(HashSet()) { it !in visible }
    }

    private fun itemOf(block: Block): Item = when (block) {
        Blocks.WATER, Blocks.BUBBLE_COLUMN -> Items.WATER_BUCKET
        Blocks.FIRE -> Items.FLINT_AND_STEEL
        Blocks.SOUL_FIRE -> Items.FIRE_CHARGE
        else -> block.asItem()
    }
}
