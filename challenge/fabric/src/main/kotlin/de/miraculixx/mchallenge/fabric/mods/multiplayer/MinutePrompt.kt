package de.miraculixx.mchallenge.fabric.mods.multiplayer

import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mcommons.text.msg
import net.kyori.adventure.text.Component
import net.minecraft.core.Registry
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.stats.StatType
import net.minecraft.stats.Stats
import net.minecraft.tags.BlockTags
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.item.Item
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks
import java.util.*

/**
 * One task of [MinuteBattle].
 * @param target translation key of the mob, block or item in the text
 * @param kinds only the number of different things counts, not the amount
 * @param scale of the statistic, like 100 for blocks from cm
 * @param measure current amounts by thing
 */
class MinutePrompt(
    val key: String, val icon: String, val source: Source, private val target: String? = null, private val kinds: Boolean = false,
    private val scale: Int = 1, val measure: (ServerPlayer) -> Map<String, Int> = { emptyMap() }
) {
    /** Finely measured things like distance and damage go up all the time */
    val constant get() = scale > 1

    /** [STATS] count from the start of the prompt, [INVENTORY] is what the player has at the end, [FOOD] is counted by events */
    enum class Source { STATS, INVENTORY, FOOD }

    fun text(locale: Locale): Component = locale.msg("event.minuteBattle.prompt.$key", listOfNotNull(target?.let { "<lang:$it>" }))

    /** @param tallies of all members of a team, things that several of them have are one kind */
    fun score(tallies: Collection<Map<String, Int>>): Int =
        if (kinds) tallies.flatMap { tally -> tally.filterValues { it > 0 }.keys }.toSet().size else tallies.sumOf { it.values.sum() } / scale

    companion object {
        private val mobs = listOf(
            EntityTypes.ZOMBIE, EntityTypes.SKELETON, EntityTypes.CREEPER, EntityTypes.SPIDER, EntityTypes.COW, EntityTypes.PIG, EntityTypes.SHEEP, EntityTypes.CHICKEN
        )
        private val ores = listOf(
            Blocks.COAL_ORE to Blocks.DEEPSLATE_COAL_ORE, Blocks.IRON_ORE to Blocks.DEEPSLATE_IRON_ORE, Blocks.COPPER_ORE to Blocks.DEEPSLATE_COPPER_ORE,
            Blocks.GOLD_ORE to Blocks.DEEPSLATE_GOLD_ORE, Blocks.REDSTONE_ORE to Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.LAPIS_ORE to Blocks.DEEPSLATE_LAPIS_ORE,
            Blocks.DIAMOND_ORE to Blocks.DEEPSLATE_DIAMOND_ORE
        )
        private val items = listOf(
            Items.TNT, Items.DIAMOND, Items.SAND, Items.COBBLESTONE, Items.COAL, Items.IRON_INGOT, Items.GOLD_INGOT, Items.BONE, Items.STRING, Items.GUNPOWDER,
            Items.BREAD, Items.LEATHER, Items.FEATHER, Items.EGG, Items.APPLE, Items.ARROW, Items.GLASS, Items.LADDER, Items.PAPER, Items.BOOK, Items.TORCH
        )

        private val pool: List<() -> MinutePrompt> = listOf(
            { stats("MOBS", Items.IRON_SWORD, Stats.ENTITY_KILLED, ItemPools.mobs) },
            { mob(mobs.random()) },
            { stats("MOB_KINDS", Items.DIAMOND_SWORD, Stats.ENTITY_KILLED, ItemPools.mobs, kinds = true) },
            { stats("ORES", Items.IRON_PICKAXE, Stats.BLOCK_MINED, BuiltInRegistries.BLOCK.filter { it.defaultBlockState().`is`(BlockTags.ORES) }) },
            { ores.random().let { (ore, deep) -> stats("ORE", ore.asItem(), Stats.BLOCK_MINED, listOf(ore, deep), ore.descriptionId) } },
            { stats("BLOCKS", Items.STONE, Stats.BLOCK_MINED, BuiltInRegistries.BLOCK) },
            { stats("BLOCK_KINDS", Items.GRASS_BLOCK, Stats.BLOCK_MINED, BuiltInRegistries.BLOCK, kinds = true) },
            { item(items.random()) },
            { MinutePrompt("ITEM_KINDS", ItemPools.id(Items.CHEST), Source.INVENTORY, kinds = true) { held(it) } },
            { MinutePrompt("FOOD", ItemPools.id(Items.COOKED_BEEF), Source.FOOD) },
            { MinutePrompt("FOOD_KINDS", ItemPools.id(Items.GOLDEN_CARROT), Source.FOOD, kinds = true) },
            { stats("CRAFT_KINDS", Items.CRAFTING_TABLE, Stats.ITEM_CRAFTED, BuiltInRegistries.ITEM, kinds = true) },
            { custom("DISTANCE", Items.LEATHER_BOOTS, 100, Stats.WALK_ONE_CM, Stats.SPRINT_ONE_CM, Stats.CROUCH_ONE_CM, Stats.SWIM_ONE_CM) },
            { custom("JUMPS", Items.RABBIT_FOOT, 1, Stats.JUMP) },
            { custom("DAMAGE", Items.ARROW, 10, Stats.DAMAGE_DEALT) },
            { custom("BREED", Items.WHEAT, 1, Stats.ANIMALS_BRED) },
            { custom("FISH", Items.COD, 1, Stats.FISH_CAUGHT) }
        )

        /** Never two of the same sort, so [amount] is limited by the size of the pool */
        fun pick(amount: Int): List<MinutePrompt> = pool.shuffled().take(amount).map { it() }

        fun mob(type: EntityType<*>) = MinutePrompt("MOB", ItemPools.eggOf(type) ?: ItemPools.id(Items.IRON_SWORD), Source.STATS, type.descriptionId) {
            read(it, Stats.ENTITY_KILLED, listOf(type))
        }

        fun item(item: Item) = MinutePrompt("ITEM", ItemPools.id(item), Source.INVENTORY, item.descriptionId) { player ->
            held(player).filterKeys { it == ItemPools.id(item) }
        }

        private fun <T : Any> stats(key: String, icon: Item, type: StatType<T>, things: Iterable<T>, target: String? = null, kinds: Boolean = false) =
            MinutePrompt(key, ItemPools.id(icon), Source.STATS, target, kinds) { read(it, type, things) }

        private fun custom(key: String, icon: Item, scale: Int, vararg stats: Identifier) =
            MinutePrompt(key, ItemPools.id(icon), Source.STATS, scale = scale) { read(it, Stats.CUSTOM, stats.asList()) }

        private fun <T : Any> read(player: ServerPlayer, type: StatType<T>, things: Iterable<T>): Map<String, Int> {
            val registry: Registry<T> = type.registry
            return buildMap {
                things.forEach { thing -> player.stats.getValue(type, thing).takeIf { it > 0 }?.let { put(registry.getKey(thing).toString(), it) } }
            }
        }

        private fun held(player: ServerPlayer): Map<String, Int> {
            val inventory = player.inventory
            return ((0 until inventory.containerSize).map { inventory.getItem(it) } + player.containerMenu.carried).filterNot { it.isEmpty }
                .groupingBy { ItemPools.id(it.item) }.fold(0) { sum, stack -> sum + stack.count }
        }
    }
}
