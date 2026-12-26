package de.miraculixx.mchallenge.fabric.utils

import net.minecraft.core.BlockPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.item.BlockItem
import net.minecraft.world.level.EmptyBlockGetter
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.FallingBlock
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.flag.FeatureFlags
import net.minecraft.world.item.Item
import net.minecraft.world.item.Items
import net.minecraft.world.item.SpawnEggItem
import kotlin.random.Random

/** Things that challenges pick at random */
object ItemPools {
    private val CREATIVE = setOf(
        Items.BEDROCK, Items.BARRIER, Items.LIGHT, Items.STRUCTURE_VOID, Items.DEBUG_STICK, Items.KNOWLEDGE_BOOK, Items.SPAWNER,
        Items.TRIAL_SPAWNER, Items.VAULT, Items.BUDDING_AMETHYST, Items.REINFORCED_DEEPSLATE, Items.END_PORTAL_FRAME, Items.PETRIFIED_OAK_SLAB,
        Items.PLAYER_HEAD, Items.FARMLAND, Items.DIRT_PATH, Items.FROGSPAWN, Items.CHORUS_PLANT, Items.AIR
    )
    private val CREATIVE_NAMES = listOf("spawn_egg", "command_block", "infested_", "structure_", "jigsaw", "test_")

    /** Items players can get in survival */
    val survival: List<Item> by lazy {
        BuiltInRegistries.ITEM.filter { item ->
            val name = BuiltInRegistries.ITEM.getKey(item).path
            item !in CREATIVE && CREATIVE_NAMES.none { it in name } && item.isEnabled(FeatureFlags.DEFAULT_FLAGS)
        }
    }

    /** Solid cubes players can get, without block entities */
    val fullBlocks: List<Block> by lazy {
        survival.mapNotNull { (it as? BlockItem)?.block }.distinct().filter { block ->
            val state = block.defaultBlockState()
            !state.hasBlockEntity() && state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) &&
                state.isSolidRender && block !is FallingBlock
        }
    }

    // The game also finds boats and minecarts here
    private fun egg(type: EntityType<*>) = SpawnEggItem.byId(type).filter { it.value() is SpawnEggItem }

    /** Living mobs with a spawn egg, without the player */
    val mobs: List<EntityType<*>> by lazy {
        BuiltInRegistries.ENTITY_TYPE.filter { type -> egg(type).isPresent && type != EntityTypes.PLAYER && type.isEnabled(FeatureFlags.DEFAULT_FLAGS) }
    }

    /** [mobs] that may appear at random, without the ender dragon */
    val randomMobs: List<EntityType<*>> by lazy { mobs.filter { it != EntityTypes.ENDER_DRAGON } }

    /** Every key gets a value, the same for the same seed. Values repeat when there are more keys */
    fun <K, V> shuffled(keys: List<K>, values: List<V>, seed: Long): Map<K, V> {
        val random = Random(seed)
        val pool = ArrayList<V>()
        return keys.associateWith {
            if (pool.isEmpty()) pool.addAll(values.shuffled(random))
            pool.removeLast()
        }
    }

    fun id(item: Item) = BuiltInRegistries.ITEM.getKey(item).toString()
    fun eggOf(type: EntityType<*>): String? = egg(type).map { id(it.value()) }.orElse(null)
}
