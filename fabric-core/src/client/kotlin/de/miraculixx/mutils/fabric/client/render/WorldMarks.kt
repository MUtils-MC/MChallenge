package de.miraculixx.mutils.fabric.client.render

import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.renderer.rendertype.RenderTypes
import net.minecraft.client.renderer.texture.ExternalTextureProvider
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.client.renderer.texture.TextureResources
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.resources.Identifier
import net.minecraft.util.ARGB
import net.minecraft.util.Util
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.Shapes
import org.slf4j.LoggerFactory
import kotlin.math.*

/**
 * Shapes in the world that only the own player sees. Rings and squares lie on the ground like vanilla shadows and follow the terrain.
 * Rings are pixel art at 16 pixels per block, aligned to the pixels of blocks. Call everything on the client thread!
 */
object WorldMarks {
    sealed interface Mark

    /**
     * @param brush texture, its columns go from the outer edge inwards and its rows repeat along the ring. Resource packs can replace it
     * @param alpha 0 to 1
     */
    data class Ring(val center: Vec3, val radius: Float, val brush: Identifier, val alpha: Float = 1f) : Mark

    /** Lies on the first ground below the center. [texture] spans the whole square and is tinted by [color], flat color without */
    data class Square(val center: Vec3, val size: Float, val color: Int, val texture: Identifier? = null) : Mark

    data class Box(val box: AABB, val color: Int) : Mark

    /**
     * A [color]ed, border like wall that [scroll]s up in the pixel grid
     */
    data class Wall(val area: AABB, val color: Int, val texture: Identifier = FORCEFIELD, val scroll: Int = 0) : Mark

    private class Piece(val texture: Identifier, val x0: Float, val x1: Float, val y: Float, val z0: Float, val z1: Float,
                        val u0: Float, val u1: Float, val v0: Float, val v1: Float, val color: Int)

    private class Face(val x0: Float, val z0: Float, val x1: Float, val z1: Float, val y0: Float, val y1: Float, val v0: Float, val v1: Float, val color: Int)

    val FORCEFIELD: Identifier = Identifier.withDefaultNamespace("textures/misc/forcefield.png")
    private const val PIXELS = 16
    private const val VIEW = 128.0
    private val logger = LoggerFactory.getLogger("MUtils")
    private val white = Identifier.fromNamespaceAndPath("mutils", "dynamic/white")
    private val sources = LinkedHashMap<String, List<Mark>>()
    private val textures = HashMap<Pair<Identifier, Int>, Identifier?>()
    private val uploaded = ArrayList<TextureResources>()
    private var pieces: Map<Identifier, List<Piece>> = emptyMap()
    private var boxes: List<Box> = emptyList()
    private var faces: Map<Identifier, List<Face>> = emptyMap()
    private var camera = Vec3.ZERO

    fun set(source: String, marks: List<Mark>) {
        if (marks.isEmpty()) sources.remove(source) else sources[source] = marks
    }

    fun remove(source: String) {
        sources.remove(source)
    }

    fun marks(): List<Mark> = sources.values.flatten()

    internal fun register() {
        LevelExtractionEvents.END_EXTRACTION.register { context -> extract(context.level(), context.camera().position()) }
        LevelRenderEvents.COLLECT_SUBMITS.register { context -> submit(context.submitNodeCollector(), context.poseStack()) }
        ClientPlayConnectionEvents.DISCONNECT.register { _, client -> client.execute { clear() } }
    }

    private fun clear() {
        sources.clear()
        pieces = emptyMap()
        boxes = emptyList()
        faces = emptyMap()
        val manager = Minecraft.getInstance().textureManager
        textures.values.filterNotNull().forEach { manager.release(it) }
        textures.clear()
        // The manager never closes external textures
        uploaded.forEach { it.close() }
        uploaded.clear()
    }

    private fun extract(level: ClientLevel, camera: Vec3) {
        this.camera = camera
        if (sources.isEmpty()) {
            pieces = emptyMap()
            boxes = emptyList()
            faces = emptyMap()
            return
        }
        val result = ArrayList<Piece>()
        val newBoxes = ArrayList<Box>()
        val newFaces = HashMap<Identifier, MutableList<Face>>()
        marks().forEach { mark ->
            when (mark) {
                is Ring -> ring(level, mark, result)
                is Square -> square(level, mark, result)
                is Box -> newBoxes.add(mark)
                is Wall -> wall(mark, newFaces.getOrPut(mark.texture) { ArrayList() })
            }
        }
        pieces = result.groupBy { it.texture }
        boxes = newBoxes
        faces = newFaces
    }

    private fun submit(collector: net.minecraft.client.renderer.SubmitNodeCollector, poseStack: PoseStack) {
        pieces.forEach { (texture, list) ->
            collector.submitCustomGeometry(poseStack, RenderTypes.entityShadow(texture)) { pose, buffer -> list.forEach { quad(pose, buffer, it) } }
        }
        faces.forEach { (texture, list) ->
            collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(texture)) { pose, buffer -> list.forEach { face(pose, buffer, it) } }
        }
        boxes.forEach { mark ->
            val box = mark.box.move(-camera.x, -camera.y, -camera.z)
            collector.submitShapeOutline(poseStack, Shapes.create(box), RenderTypes.linesTranslucent(), mark.color, 2f, true)
        }
    }

    // One face per block, lined up with the blocks of the world, so the texture repeats and stands still when the camera moves
    private fun wall(wall: Wall, out: MutableList<Face>) {
        val a = wall.area
        val minY = max(a.minY, floor(camera.y) - VIEW)
        val maxY = min(a.maxY, floor(camera.y) + VIEW)
        val shift = if (wall.scroll == 0) 0.0 else (Util.getMillis() * wall.scroll / 1000 % PIXELS) / PIXELS.toDouble()
        val corners = listOf(a.minX to a.minZ, a.maxX to a.minZ, a.maxX to a.maxZ, a.minX to a.maxZ)
        for (side in 0..3) {
            val (x0, z0) = corners[side]
            val (x1, z1) = corners[(side + 1) % 4]
            val length = hypot(x1 - x0, z1 - z0)
            val steps = max(1, ceil(length).toInt())
            var block = floor(minY - shift) + shift
            while (block < maxY) {
                val bottom = max(block, minY)
                val top = min(block + 1, maxY)
                for (i in 0 until steps) {
                    val f0 = i / steps.toDouble()
                    val f1 = (i + 1) / steps.toDouble()
                    out.add(Face(
                        (x0 + (x1 - x0) * f0 - camera.x).toFloat(), (z0 + (z1 - z0) * f0 - camera.z).toFloat(),
                        (x0 + (x1 - x0) * f1 - camera.x).toFloat(), (z0 + (z1 - z0) * f1 - camera.z).toFloat(),
                        (bottom - camera.y).toFloat(), (top - camera.y).toFloat(), (block + 1 - top).toFloat(), (block + 1 - bottom).toFloat(), wall.color
                    ))
                }
                block += 1
            }
        }
    }

    // One winding only, the render type draws both sides. Two windings on the same spot flicker
    private fun face(pose: PoseStack.Pose, buffer: VertexConsumer, f: Face) {
        fun put(x: Float, y: Float, z: Float, u: Float, v: Float) {
            val pos = pose.pose().transformPosition(x, y, z, org.joml.Vector3f())
            buffer.addVertex(pos.x(), pos.y(), pos.z(), f.color, u, v, OverlayTexture.NO_OVERLAY, 15728880, 0f, 1f, 0f)
        }
        put(f.x0, f.y0, f.z0, 0f, f.v1); put(f.x1, f.y0, f.z1, 1f, f.v1); put(f.x1, f.y1, f.z1, 1f, f.v0); put(f.x0, f.y1, f.z0, 0f, f.v0)
    }

    private fun quad(pose: PoseStack.Pose, buffer: VertexConsumer, p: Piece) {
        vertex(pose, buffer, p, p.x0, p.z0, p.u0, p.v0)
        vertex(pose, buffer, p, p.x0, p.z1, p.u0, p.v1)
        vertex(pose, buffer, p, p.x1, p.z1, p.u1, p.v1)
        vertex(pose, buffer, p, p.x1, p.z0, p.u1, p.v0)
    }

    private fun vertex(pose: PoseStack.Pose, buffer: VertexConsumer, p: Piece, x: Float, z: Float, u: Float, v: Float) {
        val pos = pose.pose().transformPosition(x, p.y, z, org.joml.Vector3f())
        buffer.addVertex(pos.x(), pos.y(), pos.z(), p.color, u, v, OverlayTexture.NO_OVERLAY, 15728880, 0f, 1f, 0f)
    }

    private fun ring(level: ClientLevel, ring: Ring, out: MutableList<Piece>) {
        val radius = (ring.radius * PIXELS).roundToInt().coerceIn(2, 32 * PIXELS)
        val texture = ringTexture(ring.brush, radius) ?: return
        val width = brushWidth[ring.brush] ?: return
        val half = radius + 1
        val cx = floor(ring.center.x * PIXELS) / PIXELS
        val cz = floor(ring.center.z * PIXELS) / PIXELS
        val inner = (radius - width) / PIXELS.toDouble()
        val outer = radius / PIXELS.toDouble()
        decal(level, ring.center.y, 4, cx, cz, half / PIXELS.toDouble(), texture, ARGB.white(ring.alpha), out) { x0, z0, x1, z1 ->
            val near = hypot(max(0.0, max(x0 - cx, cx - x1)), max(0.0, max(z0 - cz, cz - z1)))
            val far = hypot(max(abs(x0 - cx), abs(x1 - cx)), max(abs(z0 - cz), abs(z1 - cz)))
            near <= outer && far >= inner
        }
    }

    private fun square(level: ClientLevel, square: Square, out: MutableList<Piece>) {
        if (square.texture == null) whiteTexture()
        val texture = square.texture ?: white
        decal(level, square.center.y, 32, square.center.x, square.center.z, square.size / 2.0, texture, square.color, out) { _, _, _, _ -> true }
    }

    /** Covers the area of [half] around the center with ground pieces, the texture spans the whole area */
    private inline fun decal(level: ClientLevel, y: Double, depth: Int, cx: Double, cz: Double, half: Double, texture: Identifier, color: Int,
                             out: MutableList<Piece>, keep: (Double, Double, Double, Double) -> Boolean) {
        val minX = cx - half
        val minZ = cz - half
        val size = half * 2
        val pos = BlockPos.MutableBlockPos()
        for (bx in floor(minX).toInt()..floor(cx + half - 1e-6).toInt()) for (bz in floor(minZ).toInt()..floor(cz + half - 1e-6).toInt()) {
            val x0 = max(bx.toDouble(), minX)
            val x1 = min(bx + 1.0, cx + half)
            val z0 = max(bz.toDouble(), minZ)
            val z1 = min(bz + 1.0, cz + half)
            if (!keep(x0, z0, x1, z1)) continue
            val ground = ground(level, pos, bx, floor(y).toInt(), bz, depth) ?: continue
            out += Piece(
                texture, (x0 - camera.x).toFloat(), (x1 - camera.x).toFloat(), (ground + 0.005 - camera.y).toFloat(),
                (z0 - camera.z).toFloat(), (z1 - camera.z).toFloat(),
                ((x0 - minX) / size).toFloat(), ((x1 - minX) / size).toFloat(), ((z0 - minZ) / size).toFloat(), ((z1 - minZ) / size).toFloat(), color
            )
        }
    }

    /** Height of the highest surface near [y] that something can stand on */
    private fun ground(level: ClientLevel, pos: BlockPos.MutableBlockPos, x: Int, y: Int, z: Int, depth: Int): Double? {
        for (by in y + 1 downTo y - depth) {
            pos.set(x, by, z)
            val state = level.getBlockState(pos)
            if (HiddenBlocks.isHidden(state.block)) continue
            val shape = state.getCollisionShape(level, pos)
            if (shape.isEmpty) continue
            pos.setY(by + 1)
            val above = level.getBlockState(pos)
            if (!HiddenBlocks.isHidden(above.block) && !above.getCollisionShape(level, pos).isEmpty) continue
            return by + shape.max(Direction.Axis.Y)
        }
        return null
    }

    private val brushWidth = HashMap<Identifier, Int>()

    private fun ringTexture(brush: Identifier, radius: Int): Identifier? = textures.getOrPut(brush to radius) {
        try {
            val image = Minecraft.getInstance().resourceManager.getResource(brush).orElseThrow().open().use { NativeImage.read(it) }
            brushWidth[brush] = image.width
            val id = Identifier.fromNamespaceAndPath("mutils", "dynamic/ring/${brush.namespace}/${brush.path.substringAfterLast('/').substringBefore('.')}_$radius")
            upload(id, rasterize(image, radius))
            image.close()
            id
        } catch (e: Exception) {
            logger.warn("Could not load the ring brush $brush", e)
            null
        }
    }

    // The center lies on a pixel corner, so every position of the ring uses the same texture
    private fun rasterize(brush: NativeImage, radius: Int): NativeImage {
        val half = radius + 1
        val size = half * 2
        val image = NativeImage(size, size, true)
        val rows = brush.height
        val repeats = max(1, (2 * PI * radius / rows).roundToInt())
        for (x in 0 until size) for (y in 0 until size) {
            val dx = x + 0.5 - half
            val dy = y + 0.5 - half
            val column = floor(radius - hypot(dx, dy)).toInt()
            if (column !in 0 until brush.width) continue
            val angle = (atan2(dy, dx) / (2 * PI) + 1) % 1
            val row = (angle * repeats * rows).toInt() % rows
            image.setPixel(x, y, brush.getPixel(column, row))
        }
        return image
    }

    private fun upload(id: Identifier, image: NativeImage) {
        val texture = image.use { TextureResources.from2dImage({ id.toString() }, it) }
        uploaded += texture
        Minecraft.getInstance().textureManager.registerProvider(id, ExternalTextureProvider(texture))
    }

    private fun whiteTexture() {
        if (textures.containsKey(white to 0)) return
        val image = NativeImage(1, 1, true).apply { setPixel(0, 0, -1) }
        upload(white, image)
        textures[white to 0] = white
    }
}
