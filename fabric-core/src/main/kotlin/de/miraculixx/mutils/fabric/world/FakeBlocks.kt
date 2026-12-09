package de.miraculixx.mutils.fabric.world

import net.minecraft.core.BlockPos
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.state.BlockState
import java.util.UUID

/**
 * Blocks one player touches as another state than the real one: collisions and aiming, while the server keeps the real block.
 * The server and the client of that player need the same rules. HiddenBlocks.setReplaced on the client for the look
 */
object FakeBlocks {
    fun interface Rule {
        /** The state this player gets instead of the real one, null keeps the real one */
        fun state(level: Level, pos: BlockPos): BlockState?
    }

    private val server = HashMap<UUID, HashMap<String, Rule>>()
    private val client = HashMap<String, Rule>()

    /** Server side, call on the server thread. Null removes the rule */
    fun set(player: UUID, source: String, rule: Rule?) {
        if (rule != null) server.getOrPut(player) { HashMap() }[source] = rule
        else server[player]?.let { if (it.remove(source) != null && it.isEmpty()) server.remove(player) }
    }

    fun removeAll(source: String) = server.keys.toList().forEach { set(it, source, null) }

    /** Client side, for the own player. Call on the client thread */
    fun setClient(source: String, rule: Rule?) {
        if (rule != null) client[source] = rule else client.remove(source)
    }

    fun clearClient() = client.clear()

    /** What [entity] touches at [pos] instead of [state] */
    @JvmStatic
    fun view(entity: Entity?, pos: BlockPos, state: BlockState): BlockState {
        if (entity !is Player) return state
        val rules = if (entity.level().isClientSide) client.takeIf { it.isNotEmpty() && entity.isLocalPlayer } else server[entity.uuid]
        if (rules == null) return state
        val level = entity.level()
        for (rule in rules.values) rule.state(level, pos)?.let { return it }
        return state
    }
}
