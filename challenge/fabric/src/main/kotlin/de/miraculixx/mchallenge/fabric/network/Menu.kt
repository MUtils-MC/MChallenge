package de.miraculixx.mchallenge.fabric.network

import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenges
import de.miraculixx.mchallenge.fabric.command.*
import de.miraculixx.mchallenge.fabric.login.ServerLogin
import de.miraculixx.mchallenge.fabric.utils.isAdmin
import de.miraculixx.mchallenge.modules.challenges.asText
import de.miraculixx.mchallenge.modules.challenges.flatten
import de.miraculixx.mchallenge.modules.challenges.setText
import de.miraculixx.mchallenge.utils.UniversalChallenge
import de.miraculixx.mutils.fabric.network.CoreNetwork
import net.minecraft.server.level.ServerPlayer

fun menuState(session: ChallengeSession, open: Boolean) = MenuState(
    open, session.status, session.login.premium,
    FabricChallenges.available.map { ch ->
        val data = session.data(ch)
        ChallengeState(ch.name, data.active, UniversalChallenge(ch) in session.favorites, data.settings.flatten().mapValues { it.value.asText() })
    },
    session.history.mapNotNull { it.internal?.name },
    ServerLogin.devPremium,
    session.startErrors
)

fun openMenu(session: ChallengeSession, player: ServerPlayer) = CoreNetwork.send(player, ChallengeChannels.MENU, menuState(session, true))

fun sendMenuUpdate(session: ChallengeSession) {
    val receivers = session.server.playerList.players.filter { CoreNetwork.hasMod(it) && it.isAdmin }
    if (receivers.isEmpty()) return
    val state = menuState(session, false)
    receivers.forEach { CoreNetwork.send(it, ChallengeChannels.MENU, state) }
}

internal fun registerMenu() = CoreNetwork.receive(ChallengeChannels.MENU_ACTION) { player, action ->
    val session = ChallengeSession.of(player.level().server) ?: return@receive
    if (!player.isAdmin) return@receive
    val source = player.createCommandSourceStack()
    when (action.type) {
        MenuActionType.START -> return@receive startChallenges(source, session)
        MenuActionType.STOP -> return@receive stopChallenges(source, session)
        MenuActionType.PAUSE -> return@receive pauseChallenges(source, session)
        MenuActionType.RESUME -> return@receive resumeChallenges(source, session)
        else -> Unit
    }

    val challenge = FabricChallenges.find(action.challenge) ?: return@receive
    val data = session.data(challenge)
    when (action.type) {
        MenuActionType.TOGGLE -> data.active = !data.active
        MenuActionType.FAVORITE -> UniversalChallenge(challenge).let { if (!session.favorites.remove(it)) session.favorites.add(it) }
        MenuActionType.SET -> data.settings.flatten()[action.setting]?.setText(action.value)
        MenuActionType.RESET -> session.reset(challenge)
    }
    sendMenuUpdate(session)
}
