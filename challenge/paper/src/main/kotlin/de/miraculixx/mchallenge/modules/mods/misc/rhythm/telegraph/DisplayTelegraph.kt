package de.miraculixx.mchallenge.modules.mods.misc.rhythm.telegraph

import de.miraculixx.mcommons.namespace
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Transformation
import org.joml.AxisAngle4f
import org.joml.Vector3f

/**
 * A thin coloured tile laid on the floor of the marked cell. One display per actor, moved
 * rather than respawned, and dropped again when the actor has nothing to announce.
 *
 * Displays are non-persistent, but a hard server crash can still leave them behind - see
 * [sweep].
 */
class DisplayTelegraph : Telegraph {
    private var display: BlockDisplay? = null

    override fun show(block: Block, color: TelegraphColor) {
        val current = display
        if (current == null || !current.isValid || current.world != block.world) {
            current?.remove()
            display = spawn(block.location, color)
            return
        }
        current.block = color.material.createBlockData()
        current.teleport(block.location)
    }

    override fun hide() {
        display?.remove()
        display = null
    }

    private fun spawn(location: Location, color: TelegraphColor): BlockDisplay =
        location.world.spawn(location, BlockDisplay::class.java) { d ->
            d.block = color.material.createBlockData()
            d.isPersistent = false
            d.brightness = Display.Brightness(15, 15)
            d.viewRange = 2f
            d.teleportDuration = 0
            d.transformation = Transformation(
                Vector3f(0.02f, 0.005f, 0.02f),
                AxisAngle4f(),
                Vector3f(0.96f, 0.02f, 0.96f),
                AxisAngle4f()
            )
            d.persistentDataContainer.set(KEY, PersistentDataType.BYTE, 1)
        }

    companion object {
        private val KEY = NamespacedKey(namespace, "rhythm.telegraph")

        /** Drop telegraphs a previous run left behind. */
        fun sweep(world: World) {
            world.getEntitiesByClass(BlockDisplay::class.java)
                .filter { it.persistentDataContainer.has(KEY, PersistentDataType.BYTE) }
                .forEach { it.remove() }
        }
    }
}
