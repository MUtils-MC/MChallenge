package de.miraculixx.mchallenge.fabric.utility

import com.mojang.serialization.Codec
import com.mojang.serialization.Decoder
import com.mojang.serialization.Dynamic
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.SharedConstants
import net.minecraft.core.GlobalPos
import net.minecraft.resources.Identifier
import net.minecraft.util.datafix.DataFixTypes
import net.minecraft.util.datafix.DataFixers
import net.minecraft.util.datafix.fixes.References
import net.minecraft.world.ItemStackWithSlot
import net.minecraft.world.SimpleContainer
import net.minecraft.world.level.saveddata.SavedData
import net.minecraft.world.level.saveddata.SavedDataType

private fun <T : SavedData> type(name: String, create: () -> T, codec: Codec<T>) =
    SavedDataType(Identifier.fromNamespaceAndPath("mchallenge", name), create, codec, DataFixTypes.SAVED_DATA_COMMAND_STORAGE)

/** Saved with the world, so items are never saved twice or lost when the game crashes */
class Backpacks : SavedData() {
    private val containers = HashMap<String, SimpleContainer>()

    operator fun get(id: String): SimpleContainer = containers.getOrPut(id) { Backpack() }

    fun clear() = containers.values.forEach { it.clearContent() }

    private inner class Backpack : SimpleContainer(SIZE) {
        override fun setChanged() {
            super.setChanged()
            setDirty()
        }
    }

    private class Saved(val version: Int, val items: Map<String, List<ItemStackWithSlot>>)
    private class Raw(val version: Int, val items: Map<String, List<Dynamic<*>>>)

    companion object {
        const val SIZE = 5 * 9
        private val version get() = SharedConstants.getCurrentVersion().dataVersion().version()

        private val ENCODER: Codec<Saved> = RecordCodecBuilder.create { i ->
            i.group(
                Codec.INT.fieldOf("version").forGetter { it.version },
                Codec.unboundedMap(Codec.STRING, ItemStackWithSlot.CODEC.listOf()).fieldOf("items").forGetter { it.items }
            ).apply(i, ::Saved)
        }

        // Items are updated one by one, so a broken one does not take the others with it
        private val DECODER: Decoder<Raw> = RecordCodecBuilder.create<Raw> { i ->
            i.group(
                Codec.INT.fieldOf("version").forGetter { it.version },
                Codec.unboundedMap(Codec.STRING, Codec.PASSTHROUGH.listOf()).fieldOf("items").forGetter { it.items }
            ).apply(i, ::Raw)
        }

        private val CODEC: Codec<Backpacks> = Codec.of(ENCODER.comap { it.encode() }, DECODER.map { decode(it) })
        val TYPE = type("backpacks", ::Backpacks, CODEC)

        private fun Backpacks.encode() = Saved(version, containers.filterValues { !it.isEmpty }.mapValues { (_, container) ->
            (0 until SIZE).filterNot { container.getItem(it).isEmpty }.map { ItemStackWithSlot(it, container.getItem(it)) }
        })

        private fun decode(raw: Raw) = Backpacks().apply {
            raw.items.forEach { (id, items) ->
                items.forEach { item ->
                    val entry = ItemStackWithSlot.CODEC.parse(update(item, raw.version)).result().orElse(null)
                    if (entry != null && entry.isValidInContainer(SIZE)) get(id).setItem(entry.slot, entry.stack)
                }
            }
            isDirty = false
        }

        private fun <T : Any> update(item: Dynamic<T>, from: Int) = DataFixers.getDataFixer().update(References.ITEM_STACK, item, from, version)
    }
}

class Positions : SavedData() {
    private val positions = LinkedHashMap<String, GlobalPos>()
    val all: Map<String, GlobalPos> get() = positions

    operator fun set(name: String, pos: GlobalPos) {
        positions[name] = pos
        setDirty()
    }

    fun remove(name: String) = positions.remove(name).also { setDirty() }

    fun clear() {
        positions.clear()
        setDirty()
    }

    companion object {
        val TYPE = type("positions", ::Positions, Codec.unboundedMap(Codec.STRING, GlobalPos.CODEC).xmap(
            { saved -> Positions().apply { positions.putAll(saved) } }, { it.all }
        ))
    }
}
