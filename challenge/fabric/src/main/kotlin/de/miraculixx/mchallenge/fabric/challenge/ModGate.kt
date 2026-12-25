package de.miraculixx.mchallenge.fabric.challenge

import de.miraculixx.challenge.api.modules.challenges.ChallengeStatus
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mchallenge.fabric.utils.send
import de.miraculixx.mchallenge.utils.config.ConfigManager
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import de.miraculixx.mutils.fabric.network.ClientSupport
import de.miraculixx.mutils.fabric.network.CoreNetwork
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.GameType

/** Keeps players without the mod out of challenges that need it */
internal class ModGate(private val session: ChallengeSession) {
    private val closed get() = session.status != ChallengeStatus.STOPPED && session.running.any { it.needsMod }

    fun missing(challenges: List<Challenges>): List<ServerPlayer> =
        if (challenges.any { it.needsMod }) session.server.playerList.players.filterNot { CoreNetwork.hasMod(it) } else emptyList()

    fun setup() {
        // Kicking is not possible before the join is finished
        session.scope.events.listen<PlayerJoinEvent> { event -> session.scope.tasks.run { check(event.player) } }
    }

    fun release() = session.server.playerList.players.forEach { restore(it) }

    private fun check(player: ServerPlayer) {
        if (player.hasDisconnected()) return
        if (!closed || CoreNetwork.hasMod(player)) return restore(player)
        if (!ConfigManager.settings.vanillaSpectators) return player.connection.disconnect(player.locale.msg("fabric.mod.required", listOf(LINK)).native())
        if (player.addTag(TAG)) player.setGameMode(GameType.SPECTATOR)
        player.send(player.locale.msg("fabric.mod.spectator", listOf(LINK)))
    }

    // Tag and previous game mode are saved with the player, so this also works after a restart
    private fun restore(player: ServerPlayer) {
        if (!player.removeTag(TAG) || !player.isSpectator) return
        player.setGameMode(player.gameMode.previousGameModeForPlayer ?: session.server.defaultGameType)
    }

    private val Challenges.needsMod get() = FabricChallenges.clientSupport(this) == ClientSupport.REQUIRED

    companion object {
        const val TAG = "mchallenge_no_mod"
        private const val LINK = "https://modrinth.com/project/challenge"
    }
}
