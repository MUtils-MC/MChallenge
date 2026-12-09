package de.miraculixx.mchallenge.fabric.client.mods.multiplayer

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.client.display.HudColors
import de.miraculixx.mchallenge.fabric.mods.multiplayer.CollectBattle
import de.miraculixx.mchallenge.fabric.utils.ItemData
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mutils.fabric.client.render.ItemMarks
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import net.minecraft.world.item.ItemStack

/** Marks items in the inventory. [mark] decides for each item */
abstract class ItemMarkClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    abstract fun mark(stack: ItemStack): ItemMarks.Mark?

    override fun start() = ItemMarks.set(ctx.id) { if (ctx.paused) null else mark(it) }
    override fun stop() = ItemMarks.remove(ctx.id)
}

/** The item to find has a green mark */
open class TargetItemClient(ctx: ClientChallengeContext) : ItemMarkClient(ctx) {
    private val target = ctx.state("target", String.serializer().nullable, null)

    override fun mark(stack: ItemStack) = if (target.value != null && ItemPools.id(stack.item) == target.value) ItemMarks.Mark(HudColors.GREEN) else null
}

/** While choosing, items of this round have a blue mark. While hunting, the item to find has a green one */
class CollectBattleClient(ctx: ClientChallengeContext) : ItemMarkClient(ctx) {
    private val phase = ctx.state("phase", CollectBattle.Phase.serializer(), CollectBattle.Phase.COOLDOWN)
    private val round = ctx.state("round", Int.serializer(), 0)
    private val target = ctx.state("target", String.serializer().nullable, null)

    override fun mark(stack: ItemStack) = when (phase.value) {
        CollectBattle.Phase.SETTING -> if (ItemData.get(stack, CollectBattle.KEY)?.getIntOr("round", -1) == round.value) ItemMarks.Mark(HudColors.BLUE) else null
        CollectBattle.Phase.HUNTING -> if (target.value != null && ItemPools.id(stack.item) == target.value) ItemMarks.Mark(HudColors.GREEN) else null
        CollectBattle.Phase.COOLDOWN -> null
    }
}
