package de.miraculixx.mchallenge.fabric.client.mods.randomizer

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.mods.randomizer.ChunkRandomizer
import de.miraculixx.mchallenge.modules.mods.randomizer.chunkEnter.ChunkEnterMode
import de.miraculixx.mutils.fabric.client.render.WorldMarks
import kotlinx.serialization.builtins.nullable
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import net.minecraft.util.ARGB
import net.minecraft.world.phys.AABB

/**
 * A lattice in the color of the effect around an effect chunk, as high as the world border, so it is not mistaken for one.
 * A locked chunk shows its real world border, block chunks show nothing
 */
class ChunkRandomizerClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    private val visual = ctx.state("visual", ChunkRandomizer.Visual.serializer().nullable, null)

    override fun tick() {
        val player = Minecraft.getInstance().player ?: return
        val shown = visual.value?.takeIf { it.mode == ChunkEnterMode.EFFECT && it.dimension == player.level().dimension().identifier().toString() }
            ?: return WorldMarks.remove(ctx.id)
        val area = AABB(shown.x * 16.0, Double.NEGATIVE_INFINITY, shown.z * 16.0, shown.x * 16.0 + 16, Double.POSITIVE_INFINITY, shown.z * 16.0 + 16)
            .deflate(0.001) // chunk edge z-fighting
        WorldMarks.set(ctx.id, listOf(WorldMarks.Wall(area, ARGB.color(ALPHA, shown.color), LATTICE, SCROLL)))
    }

    override fun stop() = WorldMarks.remove(ctx.id)

    private companion object {
        const val ALPHA = 100
        const val SCROLL = 0
        val LATTICE: Identifier = Identifier.fromNamespaceAndPath("mchallenge", "textures/gui/sprites/world/chunk_wall.png")
    }
}
