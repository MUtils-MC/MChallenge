package de.miraculixx.mchallenge.fabric.client.mods.misc

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mutils.fabric.client.render.WorldMarks
import net.minecraft.client.Minecraft
import net.minecraft.tags.BlockTags
import net.minecraft.util.ARGB
import net.minecraft.world.entity.item.FallingBlockEntity

/** A shadow on the ground below every falling anvil */
class AnvilCrusherClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    override fun tick() {
        val player = Minecraft.getInstance().player ?: return
        val marks = player.level().getEntitiesOfClass(FallingBlockEntity::class.java, player.boundingBox.inflate(48.0)) { it.blockState.`is`(BlockTags.ANVIL) }
            .map { WorldMarks.Square(it.position(), 1f, ARGB.color(150, 0x8C1626)) }
        WorldMarks.set(ctx.id, marks)
    }

    override fun stop() = WorldMarks.remove(ctx.id)
}
