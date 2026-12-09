package de.miraculixx.mutils.fabric.client.render

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.minecraft.client.renderer.entity.state.EntityRenderState
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityAttachment

/** Entities that are not drawn and text above entities, only for the own player. Hits still work. Call everything on the client thread! */
object EntityMarks {
    private val hidden = LinkedHashMap<String, (Entity) -> Boolean>()
    private val labels = LinkedHashMap<String, Map<Int, Component>>()

    fun hide(source: String, predicate: (Entity) -> Boolean) {
        hidden[source] = predicate
    }

    /** @param labels by entity id, shown next to the name of the entity */
    fun label(source: String, labels: Map<Int, Component>) {
        if (labels.isEmpty()) this.labels.remove(source) else this.labels[source] = labels
    }

    fun remove(source: String) {
        hidden.remove(source)
        labels.remove(source)
    }

    internal fun register() = ClientPlayConnectionEvents.DISCONNECT.register { _, client ->
        client.execute {
            hidden.clear()
            labels.clear()
        }
    }

    @JvmStatic
    fun isHidden(entity: Entity) = hidden.isNotEmpty() && hidden.values.any { it(entity) }

    @JvmStatic
    fun extract(entity: Entity, state: EntityRenderState, partialTicks: Float) {
        if (labels.isEmpty()) return
        val label = labels.values.mapNotNull { it[entity.id] }.takeIf { it.isNotEmpty() } ?: return
        val text = Component.empty()
        state.nameTag?.let { text.append(it).append(" ") }
        label.forEachIndexed { i, part -> text.append(if (i == 0) part else Component.literal(" ").append(part)) }
        state.nameTag = text
        if (state.nameTagAttachment == null) state.nameTagAttachment = entity.attachments.getNullable(EntityAttachment.NAME_TAG, 0, entity.getYRot(partialTicks))
    }
}
