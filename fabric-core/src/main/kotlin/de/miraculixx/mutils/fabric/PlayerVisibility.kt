package de.miraculixx.mutils.fabric

import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket
import net.minecraft.server.level.ServerPlayer
import java.util.*

/** Hides players from all others, in the world and in the tab list */
class PlayerVisibility internal constructor(private val scope: ServerScope) {
    private val hidden = HashSet<UUID>()

    init {
        // The join packets would bring hidden players back into the tab list
        scope.events.listen<PlayerJoinEvent> { event ->
            if (hidden.isEmpty()) return@listen
            scope.tasks.run {
                hidden.filter { it != event.player.uuid }.let { if (it.isNotEmpty()) event.player.connection.send(ClientboundPlayerInfoRemovePacket(it)) }
                if (isHidden(event.player)) removeFromTab(event.player)
            }
        }
    }

    fun isHidden(player: ServerPlayer) = player.uuid in hidden

    fun setHidden(player: ServerPlayer, hide: Boolean) {
        if (!(if (hide) hidden.add(player.uuid) else hidden.remove(player.uuid))) return
        // The client needs the tab entry before the player appears and until it is gone
        if (!hide) others(player).forEach { it.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(listOf(player))) }
        player.level().chunkSource.move(player)
        if (hide) removeFromTab(player)
    }

    private fun others(player: ServerPlayer) = scope.server.playerList.players.filter { it !== player }
    private fun removeFromTab(player: ServerPlayer) = others(player).forEach { it.connection.send(ClientboundPlayerInfoRemovePacket(listOf(player.uuid))) }
}
