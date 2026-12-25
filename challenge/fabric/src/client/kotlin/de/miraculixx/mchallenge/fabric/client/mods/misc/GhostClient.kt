package de.miraculixx.mchallenge.fabric.client.mods.misc

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.client.display.argb
import de.miraculixx.mchallenge.fabric.client.display.calmFlashes
import de.miraculixx.mchallenge.fabric.client.display.hudId
import de.miraculixx.mchallenge.fabric.client.display.sprite
import de.miraculixx.mchallenge.fabric.mods.misc.Ghost
import de.miraculixx.mutils.fabric.client.render.GhostBlocks
import de.miraculixx.mutils.fabric.world.PassableBlocks
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.state.BlockState
import kotlin.math.sqrt

/**
 * Ghost blocks around the own player are see-through and can be walked through, the server checks the same. They get solid towards the edge
 * of the radius, so there is no hard cut. Inside them a misty overlay covers the screen
 */
class GhostClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    private val radius = ctx.state("radius", Int.serializer(), 12)
    private val block = ctx.state("block", String.serializer().nullable, null) { refresh(true) }
    private var type: Block? = null
    private var center: BlockPos? = null
    private var age = 0
    private var mist = 0

    override fun start() {
        active = this
    }

    override fun tick() {
        refresh(false)
        val player = Minecraft.getInstance().player ?: return
        val inside = type != null && BlockPos.betweenClosedStream(player.boundingBox.deflate(0.01))
            .anyMatch { PassableBlocks.passable(player, it, player.level().getBlockState(it)) }
        mist = (mist + if (inside) 1 else -1).coerceIn(0, STEPS)
    }

    override fun stop() {
        if (active == this) active = null
        GhostBlocks.remove(ctx.id)
        PassableBlocks.setClient(ctx.id, rule = null)
    }

    private fun render(graphics: GuiGraphicsExtractor) {
        if (mist == 0) return
        val strength = mist / STEPS.toFloat() * if (calmFlashes) 0.5f else 1f
        graphics.sprite("overlay/ghost", 0, 0, graphics.guiWidth(), graphics.guiHeight(), argb(0xFFFFFF, strength))
    }

    private fun refresh(changed: Boolean) {
        val player = Minecraft.getInstance().player ?: return
        val level = player.level()
        val now = block.value?.let { BuiltInRegistries.BLOCK.getValue(Identifier.parse(it)) }
        if (changed || now != type) {
            type = now
            center = null
            PassableBlocks.setClient(ctx.id, rule = now?.let { selected -> PassableBlocks.Rule { _, pos, state -> state.`is`(selected) && Ghost.isNear(player, pos, radius.value) } })
        }
        val selected = type ?: return GhostBlocks.remove(ctx.id)
        // On every step, and now and then for changes of the world
        val pos = player.blockPosition()
        if (pos == center && ++age < UPDATE) return
        center = pos
        age = 0
        val r = radius.value
        val blocks = HashMap<BlockPos, BlockState>()
        BlockPos.betweenClosed(pos.offset(-r - 1, -r - 1, -r - 1), pos.offset(r + 1, r + 1, r + 1)).forEach {
            val state = level.getBlockState(it)
            if (state.`is`(selected) && Ghost.isNear(player, it, r)) blocks[it.immutable()] = state
        }
        val eyes = player.position()
        GhostBlocks.set(ctx.id, blocks) { alpha(sqrt(it.distToCenterSqr(eyes)) / r) }
    }

    /** Clear in the inner half, then solid towards the edge */
    private fun alpha(distance: Double): Float {
        val edge = ((distance - FADE_START) / (1 - FADE_START)).coerceIn(0.0, 1.0)
        return (ALPHA + (1 - ALPHA) * edge * edge).toFloat()
    }

    companion object {
        private const val UPDATE = 20
        private const val ALPHA = 0.45f
        private const val FADE_START = 0.45
        private const val STEPS = 5
        private var active: GhostClient? = null

        fun register() = HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, hudId("ghost_mist")) { graphics, _ ->
            active?.render(graphics)
        }
    }
}
