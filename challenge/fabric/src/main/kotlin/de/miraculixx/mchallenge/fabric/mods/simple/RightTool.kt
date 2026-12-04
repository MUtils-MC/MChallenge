package de.miraculixx.mchallenge.fabric.mods.simple

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mutils.fabric.event.BlockMiningEvent
import de.miraculixx.mutils.fabric.event.EntityDamageEvent
import de.miraculixx.mutils.fabric.event.PlayerAttackBlockEvent
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.tags.BlockTags
import net.minecraft.tags.ItemTags
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.Vec3

/** Blocks only break with the right tool and if they drop something, mobs only take damage from swords */
class RightTool(ctx: ChallengeContext) : FabricChallenge(ctx) {
    init {
        ctx.listen<BlockMiningEvent> { event ->
            if (!allowed(event.player, event.pos, event.state)) event.progress = 0f
        }
        ctx.listen<PlayerAttackBlockEvent> { event ->
            val state = event.player.level().getBlockState(event.pos)
            if (!allowed(event.player, event.pos, state)) smoke(event.player.level(), Vec3.atCenterOf(event.pos).add(0.0, 0.5, 0.0))
        }
        ctx.listen<EntityDamageEvent> { event ->
            val player = event.source.directEntity as? ServerPlayer ?: return@listen
            if (player.mainHandItem.`is`(ItemTags.SWORDS)) return@listen
            event.cancelled = true
            smoke(player.level(), event.entity.position().add(0.0, 1.0, 0.0))
        }
    }

    override fun start(): Boolean {
        if (ctx.bool("starter")) ctx.players.filter { it.playing }.forEach { player ->
            val axe = ItemStack(Items.WOODEN_AXE).apply { damageValue = maxDamage / 2 }
            if (!player.inventory.add(axe)) player.drop(axe, false, net.minecraft.util.Prediction.SERVER_ONLY)
        }
        return true
    }

    private fun allowed(player: ServerPlayer, pos: BlockPos, state: BlockState): Boolean {
        val tool = player.mainHandItem
        val level = player.level()
        return isRightTool(tool, state) && Block.getDrops(state, level, pos, level.getBlockEntity(pos), player, tool).isNotEmpty()
    }

    private fun smoke(level: ServerLevel, at: Vec3) = level.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, 10, 0.1, 0.1, 0.1, 0.01)

    companion object {
        fun isRightTool(tool: ItemStack, state: BlockState): Boolean = when {
            (state.`is`(BlockTags.MINEABLE_WITH_AXE) || state.`is`(BlockTags.BEDS)) && tool.`is`(ItemTags.AXES) -> true
            state.`is`(BlockTags.MINEABLE_WITH_PICKAXE) && tool.`is`(ItemTags.PICKAXES) -> true
            state.`is`(BlockTags.MINEABLE_WITH_SHOVEL) && tool.`is`(ItemTags.SHOVELS) -> true
            state.`is`(BlockTags.MINEABLE_WITH_HOE) && tool.`is`(ItemTags.HOES) -> true
            tool.`is`(Items.SHEARS) -> state.`is`(BlockTags.WOOL) || state.`is`(BlockTags.REPLACEABLE) || state.`is`(BlockTags.FLOWERS) || state.`is`(BlockTags.LEAVES)
            else -> state.block.builtInRegistryHolder().key().identifier().path.endsWith("torch") || state.`is`(Blocks.SEA_PICKLE)
        }

        /** The client can not know the drops, so it only checks the tool */
        fun allowedOnClient(player: Player, state: BlockState): Boolean {
            val tool = player.mainHandItem
            return isRightTool(tool, state) && (!state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state))
        }
    }
}
