package de.miraculixx.mutils.fabric.client.render

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.minecraft.client.Minecraft
import net.minecraft.core.Direction
import net.minecraft.core.SectionPos
import net.minecraft.world.level.LightLayer
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import kotlin.math.max

/**
 * Blocks that are drawn as air, with and without Sodium. Only the look changes, collisions and the server stay real.
 * Faces next to a hidden block are drawn and lit as if it was air.
 */
object HiddenBlocks {
    private val air = Blocks.AIR.defaultBlockState()
    private val directions = Direction.entries.toTypedArray()
    private val sources = HashMap<String, Set<Block>>()

    // Read by the chunk builder threads, only replaced as a whole
    @Volatile
    private var hidden: Set<Block> = emptySet()

    @JvmStatic
    fun isActive() = hidden.isNotEmpty()

    fun isHidden(block: Block) = block in hidden

    /** Several sources can hide blocks at the same time. Call on the client thread */
    fun set(source: String, blocks: Set<Block>) {
        if (sources[source] == blocks) return
        sources[source] = blocks
        update()
    }

    fun remove(source: String) {
        if (sources.remove(source) != null) update()
    }

    private fun update() {
        hidden = if (sources.isEmpty()) emptySet() else ReferenceOpenHashSet<Block>().apply { sources.values.forEach { addAll(it) } }
        redraw()
    }

    private fun redraw() {
        val mc = Minecraft.getInstance()
        val level = mc.level ?: return
        val center = SectionPos.of(mc.player?.blockPosition() ?: return)
        val radius = mc.options.effectiveRenderDistance + 1
        mc.levelExtractor.setSectionRangeDirty(center.x - radius, level.minSectionY, center.z - radius, center.x + radius, level.maxSectionY, center.z + radius)
    }

    /** What the renderer gets instead of [state] */
    @JvmStatic
    fun visible(state: BlockState): BlockState {
        val hidden = hidden
        if (hidden.isEmpty()) return state
        if (state.block in hidden) return air
        if (!state.fluidState.isEmpty && Blocks.WATER in hidden && state.hasProperty(BlockStateProperties.WATERLOGGED))
            return state.setValue(BlockStateProperties.WATERLOGGED, false)
        return state
    }

    /** Light of a hidden block is 0 inside, so its neighbors would be drawn black. This guesses the light it would have as air */
    @JvmStatic
    fun light(region: HiddenRegion, layer: LightLayer, x: Int, y: Int, z: Int): Int {
        val raw = region.`mutils$light`(layer, x, y, z)
        if (raw >= 15 || region.`mutils$state`(x, y, z).block !in hidden) return raw
        var light = raw
        for (dir in directions) {
            val nx = x + dir.stepX
            val ny = y + dir.stepY
            val nz = z + dir.stepZ
            if (!region.`mutils$inside`(nx, ny, nz)) continue
            val loss = if (layer == LightLayer.SKY && dir == Direction.UP) 0 else 1
            light = max(light, region.`mutils$light`(layer, nx, ny, nz) - loss)
        }
        return if (layer == LightLayer.SKY) max(light, skyAbove(region, x, y, z)) else light
    }

    // Sky light falls through hidden blocks until a visible one stops it
    private fun skyAbove(region: HiddenRegion, x: Int, y: Int, z: Int): Int {
        var top = y + 1
        var lastHidden = true
        while (region.`mutils$inside`(x, top, z)) {
            val state = region.`mutils$state`(x, top, z)
            if (state.block in hidden) lastHidden = true
            else {
                if (state.lightDampening >= 15) return 0
                val sky = region.`mutils$light`(LightLayer.SKY, x, top, z)
                if (sky > 0) return sky
                lastHidden = false
            }
            top++
        }
        // The renderer does not know further up. Hidden blocks probably go on to the sky, dark air is a real cave
        return if (lastHidden) 15 else 0
    }

    internal fun register() = ClientPlayConnectionEvents.DISCONNECT.register { _, client ->
        client.execute {
            sources.clear()
            hidden = emptySet()
        }
    }
}
