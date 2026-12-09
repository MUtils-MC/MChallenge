package de.miraculixx.mutils.fabric.world

import net.minecraft.core.BlockPos
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.state.BlockState
import java.util.UUID

/**
 * Blocks that one player walks through and cannot aim at, while they stay real for everyone else.
 * The server and the client of that player need the same rules, or the server pulls the player back.
 * With `replaceable` the player can also place a block into them, which replaces the real block.
 * HiddenBlocks or GhostBlocks on the client for visuals
 */
object PassableBlocks {
    fun interface Rule {
        fun passable(level: Level, pos: BlockPos, state: BlockState): Boolean
    }

    private class Entry(val rule: Rule, val replaceable: Boolean)

    private val server = HashMap<UUID, HashMap<String, Entry>>()
    private val client = HashMap<String, Entry>()

    /** Server side, call on the server thread. Null removes the rule */
    fun set(player: UUID, source: String, replaceable: Boolean = false, rule: Rule?) {
        if (rule != null) server.getOrPut(player) { HashMap() }[source] = Entry(rule, replaceable)
        else server[player]?.let { if (it.remove(source) != null && it.isEmpty()) server.remove(player) }
    }

    fun removeAll(source: String) = server.keys.toList().forEach { set(it, source, rule = null) }

    /** Client side, for the own player. Call on the client thread */
    fun setClient(source: String, replaceable: Boolean = false, rule: Rule?) {
        if (rule != null) client[source] = Entry(rule, replaceable) else client.remove(source)
    }

    fun clearClient() = client.clear()

    @JvmStatic
    fun hasRules(entity: Entity?) = rules(entity) != null

    @JvmStatic
    fun passable(entity: Entity?, pos: BlockPos, state: BlockState) = matches(entity, pos, state, false)

    /** Placing a block here replaces the real one */
    @JvmStatic
    fun replaceable(entity: Entity?, pos: BlockPos, state: BlockState) = matches(entity, pos, state, true)

    private fun matches(entity: Entity?, pos: BlockPos, state: BlockState, replace: Boolean): Boolean {
        if (state.isAir) return false
        val rules = rules(entity) ?: return false
        val level = entity!!.level()
        return rules.values.any { (!replace || it.replaceable) && it.rule.passable(level, pos, state) }
    }

    private fun rules(entity: Entity?): Map<String, Entry>? {
        if (entity !is Player) return null
        return if (entity.level().isClientSide) client.takeIf { it.isNotEmpty() && entity.isLocalPlayer }
        else server[entity.uuid]
    }
}
