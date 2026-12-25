package de.miraculixx.mutils.fabric.client.render

import de.miraculixx.mutils.fabric.world.FakeBlocks
import it.unimi.dsi.fastutil.longs.Long2ObjectMap
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import it.unimi.dsi.fastutil.longs.LongOpenHashSet
import it.unimi.dsi.fastutil.longs.LongSet
import it.unimi.dsi.fastutil.longs.LongSets
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.SectionPos
import net.minecraft.world.level.LightLayer
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import kotlin.math.max

/**
 * Blocks that are drawn as air or as another state, with and without Sodium. Only the look changes, collisions and the server stay real
 * (FakeBlocks for collisions). Faces next to a hidden block are drawn and lit as if it was air. Block entities of hidden or replaced
 * blocks are not drawn, the renderer only asks for them when the state it gets has one.
 */
object HiddenBlocks {
    private val air = Blocks.AIR.defaultBlockState()
    private val directions = Direction.entries.toTypedArray()
    private val sources = HashMap<String, Set<Block>>()
    private val positionSources = HashMap<String, LongSet>()
    private val replacedSources = HashMap<String, Map<Long, BlockState>>()

    // Read by the chunk builder threads, only replaced as a whole
    @Volatile
    private var hidden: Set<Block> = emptySet()

    @Volatile
    private var positions: LongSet = LongSets.EMPTY_SET

    @Volatile
    private var replaced: Long2ObjectMap<BlockState> = Long2ObjectMaps.emptyMap()

    @JvmStatic
    fun isActive() = hidden.isNotEmpty() || positions.isNotEmpty() || replaced.isNotEmpty()

    fun isHidden(block: Block) = block in hidden

    fun isHidden(state: BlockState, x: Int, y: Int, z: Int) = state.block in hidden || (positions.isNotEmpty() && BlockPos.asLong(x, y, z) in positions)

    /** Single blocks, as [BlockPos.asLong]. Call on the client thread */
    fun setPositions(source: String, blocks: Set<Long>) {
        val old = positionSources[source] ?: LongSets.EMPTY_SET
        if (old == blocks) return
        if (blocks.isEmpty()) positionSources.remove(source) else positionSources[source] = LongOpenHashSet(blocks)
        positions = if (positionSources.isEmpty()) LongSets.EMPTY_SET else LongOpenHashSet().apply { positionSources.values.forEach { addAll(it) } }
        val changed = HashSet<Long>()
        old.forEach { if (it !in blocks) changed.add(it) }
        blocks.forEach { if (it !in old) changed.add(it) }
        redraw(changed)
    }

    fun removePositions(source: String) = setPositions(source, emptySet())

    /** Single blocks drawn as another state, keys as [BlockPos.asLong]. Call on the client thread */
    fun setReplaced(source: String, blocks: Map<Long, BlockState>) {
        val old = replacedSources[source] ?: emptyMap()
        if (old == blocks) return
        if (blocks.isEmpty()) replacedSources.remove(source) else replacedSources[source] = HashMap(blocks)
        replaced = if (replacedSources.isEmpty()) Long2ObjectMaps.emptyMap() else Long2ObjectOpenHashMap<BlockState>().apply { replacedSources.values.forEach { putAll(it) } }
        redraw(old.keys.filter { blocks[it] != old[it] } + blocks.keys.filter { it !in old })
    }

    fun removeReplaced(source: String) = setReplaced(source, emptyMap())

    private fun redraw(blocks: Collection<Long>) {
        val extractor = Minecraft.getInstance().levelExtractor
        blocks.mapTo(HashSet()) { SectionPos.blockToSection(it) }.forEach { extractor.setSectionDirtyWithNeighbors(SectionPos.x(it), SectionPos.y(it), SectionPos.z(it)) }
    }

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
    fun visible(state: BlockState, x: Int, y: Int, z: Int): BlockState {
        val replaced = replaced
        if (replaced.isNotEmpty()) replaced.get(BlockPos.asLong(x, y, z))?.let { return it }
        val positions = positions
        if (positions.isNotEmpty() && !state.isAir && BlockPos.asLong(x, y, z) in positions) return air
        return visible(state)
    }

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
        if (raw >= 15 || !isHidden(region.`mutils$state`(x, y, z), x, y, z)) return raw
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
            if (isHidden(state, x, top, z)) lastHidden = true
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
            positionSources.clear()
            replacedSources.clear()
            hidden = emptySet()
            positions = LongSets.EMPTY_SET
            replaced = Long2ObjectMaps.emptyMap()
            FakeBlocks.clearClient()
        }
    }
}
