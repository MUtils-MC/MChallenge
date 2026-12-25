package de.miraculixx.mchallenge.fabric.mods.misc

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.Urgency
import de.miraculixx.mchallenge.fabric.utils.play
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mutils.fabric.event.EntityDeathEvent
import de.miraculixx.mutils.fabric.event.PlayerQuitEvent
import de.miraculixx.mutils.fabric.world.TempWorlds
import net.kyori.adventure.text.Component
import net.minecraft.core.BlockPos
import net.minecraft.core.HolderSet
import net.minecraft.core.registries.Registries
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.Mob
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level
import net.minecraft.world.level.biome.Biomes
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.WeatheringCopper
import net.minecraft.world.level.levelgen.FlatLevelSource
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings
import net.minecraft.world.level.portal.TeleportTransition
import net.minecraft.world.phys.Vec3
import java.util.Optional
import java.util.UUID
import kotlin.random.Random

/**
 * Every few minutes all players have to do a random MLG in an empty world high above a floor. Who lands alive comes back with the inventory,
 * who would die comes back and dies there
 */
class MLG(ctx: ChallengeContext) : FabricChallenge(ctx) {
    enum class Type(val hard: Boolean, val icon: String) {
        WATER_BUCKET(false, "water_bucket"), COBWEB(false, "cobweb"), SLIME(false, "slime_block"), ENDER_PEARL(false, "ender_pearl"),
        HORSE(false, "saddle"), PIG(false, "carrot_on_a_stick"), VINE_LADDER(false, "ladder"), WIND_CHARGE(false, "wind_charge"), MACE(false, "mace"),
        BOAT(true, "oak_boat"), MINECART(true, "minecart"), TWISTING_VINES(true, "twisting_vines")
    }

    private class Jumper(val back: TeleportTransition, val inventory: List<ItemStack>, var landed: Int = 0)

    private val delays = ctx.int("delay.minDelay")..ctx.int("delay.maxDelay").coerceAtLeast(ctx.int("delay.minDelay"))
    private val heights = ctx.int("height.minHeight")..ctx.int("height.maxHeight").coerceAtLeast(ctx.int("height.minHeight"))
    private val types = Type.entries.filter { ctx.bool("hardMLGs") || !it.hard }
    private val jumpers = HashMap<UUID, Jumper>()
    private val display = ctx.display("mlg", "water_bucket")
    private var level: ServerLevel? = null
    private var next = Type.WATER_BUCKET
    private var remaining = delays.random()
    private var rounds = 0
    private var announced = false

    init {
        ctx.task(20, 20) {
            if (level != null) return@task
            remaining--
            if (remaining == ANNOUNCE) announce()
            if (remaining <= 0) begin()
        }
        ctx.task(1, 1) { land() }
        ctx.listen<EntityDeathEvent> { event ->
            val player = event.entity as? ServerPlayer ?: return@listen
            if (player.uuid !in jumpers) return@listen
            event.cancelled = true
            player.health = player.maxHealth
            back(player)
            ctx.task(1) { ctx.kill(player, "mlg") }
        }
        ctx.listen<PlayerQuitEvent>(whilePaused = true) { back(it.player) }
    }

    override fun start(): Boolean {
        idle()
        return true
    }

    override fun stop() {
        ctx.players.forEach { back(it) }
        end()
    }

    /** Between rounds, without the time, so the next MLG stays a surprise */
    private fun idle() = display.update(1f) { it.msg("event.mlg.waiting") }

    private fun announce() {
        next = types.random()
        announced = true
        ctx.playing.forEach {
            display.cue(it, Cue.NEWS, null, SoundEvents.PUFFER_FISH_BLOW_UP)
        }
        display.update(1f, icon = next.icon, tone = Urgency.CRITICAL) { name(next) }
    }

    private fun name(type: Type) = Component.text("MLG ${type.name.lowercase().split('_').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }}")

    private fun begin() {
        remaining = delays.random()
        val players = ctx.playing
        if (players.isEmpty()) return idle()
        if (!announced) next = types.random()
        announced = false
        val floor = floors(players.first().level()).random()
        val world = createWorld(floor)
        level = world
        val height = heights.random()
        players.forEachIndexed { index, player ->
            val spot = BlockPos(index * SPACING, world.minY + 2, 0)
            prepare(world, spot)
            val inventory = player.inventory
            jumpers[player.uuid] = Jumper(
                TeleportTransition(player.level(), player.position(), Vec3.ZERO, player.yRot, player.xRot, TeleportTransition.DO_NOTHING),
                (0 until inventory.containerSize).map { inventory.getItem(it).copy() }
            )
            inventory.clearContent()
            inventory.setItem(4, item())
            inventory.selectedSlot = 4
            player.removeAllEffects()
            player.fallDistance = 0.0
            player.teleport(TeleportTransition(world, Vec3(spot.x + 0.5, spot.y + height.toDouble(), spot.z + 0.5), Vec3.ZERO, 0f, 90f, TeleportTransition.DO_NOTHING))
            player.isNoGravity = true
            player.play(SoundEvents.ENDERMAN_TELEPORT)
        }
        display.update(1f, icon = next.icon, tone = Urgency.CRITICAL) { name(next) }
        ctx.task(30) { jumpers.keys.forEach { uuid -> ctx.server.playerList.getPlayer(uuid)?.isNoGravity = false } }
    }

    private fun item(): ItemStack = when (next) {
        Type.WATER_BUCKET -> ItemStack(Items.WATER_BUCKET)
        Type.COBWEB -> ItemStack(Items.COBWEB, 2)
        Type.SLIME -> ItemStack(Items.SLIME_BLOCK)
        Type.ENDER_PEARL -> ItemStack(Items.ENDER_PEARL)
        Type.HORSE, Type.PIG -> ItemStack.EMPTY
        Type.VINE_LADDER -> ItemStack(if (Random.nextBoolean()) Items.VINE else Items.LADDER)
        Type.WIND_CHARGE -> ItemStack(Items.WIND_CHARGE)
        Type.MACE -> ItemStack(Items.MACE)
        Type.BOAT -> ItemStack(Items.OAK_BOAT)
        Type.MINECART -> ItemStack(Items.MINECART)
        Type.TWISTING_VINES -> ItemStack(Items.TWISTING_VINES, 2)
    }

    /** What waits on the floor below the player */
    private fun prepare(world: ServerLevel, spot: BlockPos) {
        when (next) {
            Type.HORSE -> spawn(world, EntityTypes.HORSE, spot)
            Type.PIG -> spawn(world, EntityTypes.PIG, spot)?.setItemSlot(EquipmentSlot.SADDLE, ItemStack(Items.SADDLE))
            Type.MACE -> spawn(world, listOf<EntityType<out Mob>>(EntityTypes.PIG, EntityTypes.SILVERFISH, EntityTypes.IRON_GOLEM, EntityTypes.CHICKEN, EntityTypes.FROG).random(), spot)
            Type.MINECART -> world.setBlock(spot, Blocks.RAIL.defaultBlockState(), Block.UPDATE_ALL)
            Type.VINE_LADDER -> {
                world.setBlock(spot.south(), Blocks.GOLD_BLOCK.defaultBlockState(), Block.UPDATE_ALL)
                world.setBlock(spot.south().above(), Blocks.GOLD_BLOCK.defaultBlockState(), Block.UPDATE_ALL)
            }
            else -> Unit
        }
    }

    private fun spawn(world: ServerLevel, type: EntityType<out Mob>, spot: BlockPos): Mob? = type.spawn(world, spot, EntitySpawnReason.COMMAND)?.apply {
        isNoAi = true
        setGlowingTag(true)
    }

    // Standing on the floor for half a second counts, also in a boat, on a horse or in water
    private fun land() {
        val world = level ?: return
        jumpers.keys.toList().forEach { uuid ->
            val player = ctx.server.playerList.getPlayer(uuid) ?: return@forEach
            val jumper = jumpers[uuid] ?: return@forEach
            if (player.level() != world || player.y > world.minY + 5) return@forEach
            jumper.landed++
            if (jumper.landed == 5) player.play(SoundEvents.NOTE_BLOCK_COW_BELL, pitch = 1.3f)
            if (jumper.landed >= 10) {
                display.cue(player, Cue.GAIN)
                back(player)
            }
        }
        if (jumpers.isEmpty()) end()
    }

    private fun back(player: ServerPlayer) {
        val jumper = jumpers.remove(player.uuid) ?: return
        player.isNoGravity = false
        player.stopRiding()
        player.fallDistance = 0.0
        val inventory = player.inventory
        inventory.clearContent()
        jumper.inventory.forEachIndexed { slot, item -> inventory.setItem(slot, item) }
        val back = jumper.back.takeIf { ctx.server.getLevel(it.newLevel().dimension()) != null }
            ?: TeleportTransition(ctx.server.overworld(), Vec3.atBottomCenterOf(ctx.server.overworld().respawnData.pos()), Vec3.ZERO, 0f, 0f, TeleportTransition.DO_NOTHING)
        player.teleport(back)
    }

    private fun end() {
        val world = level ?: return
        level = null
        idle()
        ctx.session.scope.worlds.remove(world)
    }

    private fun createWorld(floor: Block): ServerLevel {
        val access = ctx.server.registryAccess()
        val biome = access.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.THE_VOID)
        val settings = FlatLevelGeneratorSettings(Optional.of(HolderSet.empty()), biome, emptyList())
            .withBiomeAndLayers(listOf(FlatLayerInfo(1, Blocks.BEDROCK), FlatLayerInfo(1, floor)), Optional.of(HolderSet.empty()), biome)
        return ctx.session.scope.worlds.create("mlg_${++rounds}", TempWorlds.Kind.OVERWORLD, Random.nextLong(), FlatLevelSource(settings))
    }

    private fun floors(level: Level) = when {
        TempWorlds.isNether(level as ServerLevel) -> NETHER
        TempWorlds.isEnd(level) -> END
        else -> OVERWORLD
    }

    private companion object {
        const val ANNOUNCE = 3
        const val SPACING = 32
        val OVERWORLD = listOf(
            Blocks.CUT_COPPER.weathering().pick(WeatheringCopper.WeatherState.OXIDIZED), Blocks.EMERALD_BLOCK, Blocks.MYCELIUM, Blocks.PODZOL, Blocks.CHISELED_STONE_BRICKS, Blocks.BRICKS,
            Blocks.HONEYCOMB_BLOCK, Blocks.SMOOTH_STONE, Blocks.DARK_PRISMARINE, Blocks.REINFORCED_DEEPSLATE
        )
        val NETHER = listOf(Blocks.POLISHED_BLACKSTONE, Blocks.CRIMSON_NYLIUM, Blocks.BASALT, Blocks.SHROOMLIGHT, Blocks.WARPED_NYLIUM, Blocks.NETHER_BRICKS)
        val END = listOf(Blocks.END_STONE_BRICKS, Blocks.PURPUR_BLOCK, Blocks.OBSIDIAN)
    }
}
