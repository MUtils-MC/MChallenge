package de.miraculixx.mutils.fabric.client.render

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.QuadInstance
import de.miraculixx.mutils.fabric.world.PassableBlocks
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart
import net.minecraft.client.renderer.rendertype.RenderTypes
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.client.renderer.texture.TextureAtlas
import net.minecraft.client.resources.model.geometry.BakedQuad
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.util.ARGB
import net.minecraft.util.LightCoordsUtil
import net.minecraft.util.RandomSource
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.Vec3

/**
 * Blocks drawn see-through in place of the real ones, which [HiddenBlocks] hides. Faces between two ghost blocks or against
 * a solid block are left out. Call on the client thread
 */
object GhostBlocks {
    private class Face(val pos: BlockPos, val quad: BakedQuad, val color: Int, val light: Int)

    private val sources = HashMap<String, List<Face>>()
    private var faces: List<Face> = emptyList()
    private val random = RandomSource.create()
    private val pose = PoseStack.Pose()
    private val instance = QuadInstance()
    private var camera = Vec3.ZERO

    /** @param alpha 0 to 1, the same for all blocks of this source */
    fun set(source: String, blocks: Map<BlockPos, BlockState>, alpha: Float) = set(source, blocks) { alpha }

    /** @param alpha 0 to 1 for each block */
    fun set(source: String, blocks: Map<BlockPos, BlockState>, alpha: (BlockPos) -> Float) {
        HiddenBlocks.setPositions(source, blocks.keys.mapTo(HashSet()) { it.asLong() })
        val level = Minecraft.getInstance().level
        if (blocks.isEmpty() || level == null) sources.remove(source)
        else {
            val models = Minecraft.getInstance().modelManager.blockStateModelSet
            val colors = Minecraft.getInstance().blockColors
            val result = ArrayList<Face>()
            val parts = ArrayList<BlockStateModelPart>()
            blocks.forEach { (pos, state) ->
                parts.clear()
                random.setSeed(state.getSeed(pos))
                models.get(state).collectParts(random, parts)
                val opacity = ARGB.as8BitChannel(alpha(pos))
                fun add(quad: BakedQuad, side: Direction?) {
                    val info = quad.materialInfo()
                    val tint = if (info.isTinted) colors.getTintSource(state, info.tintIndex())?.colorInWorld(state, level, pos) ?: -1 else -1
                    val lightPos = side?.let { pos.relative(it) } ?: pos.above()
                    result.add(Face(pos, quad, ARGB.color(opacity, tint), LightCoordsUtil.getLightCoords(level, lightPos)))
                }
                parts.forEach { part ->
                    part.getQuads(null).forEach { add(it, null) }
                    for (side in DIRECTIONS) {
                        val next = pos.relative(side)
                        if (next in blocks) continue
                        val neighbor = level.getBlockState(next)
                        if (neighbor.isSolidRender && !HiddenBlocks.isHidden(neighbor, next.x, next.y, next.z)) continue
                        part.getQuads(side).forEach { add(it, side) }
                    }
                }
            }
            sources[source] = result
        }
        faces = sources.values.flatten()
    }

    fun remove(source: String) = set(source, emptyMap(), 0f)

    internal fun register() {
        LevelExtractionEvents.END_EXTRACTION.register { context -> camera = context.camera().position() }
        LevelRenderEvents.COLLECT_SUBMITS.register { context -> submit(context.submitNodeCollector(), context.poseStack()) }
        ClientPlayConnectionEvents.DISCONNECT.register { _, client ->
            client.execute {
                sources.keys.toList().forEach { remove(it) }
                PassableBlocks.clearClient()
            }
        }
    }

    private fun submit(collector: SubmitNodeCollector, poseStack: PoseStack) {
        val faces = faces
        if (faces.isEmpty()) return
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS)) { base, buffer ->
            faces.forEach { face ->
                pose.set(base)
                pose.translate((face.pos.x - camera.x).toFloat(), (face.pos.y - camera.y).toFloat(), (face.pos.z - camera.z).toFloat())
                instance.setColor(face.color)
                instance.setLightCoords(face.light)
                instance.setOverlayCoords(OverlayTexture.NO_OVERLAY)
                buffer.putBakedQuad(pose, face.quad, instance)
            }
        }
    }

    private val DIRECTIONS = Direction.entries.toTypedArray()
}
