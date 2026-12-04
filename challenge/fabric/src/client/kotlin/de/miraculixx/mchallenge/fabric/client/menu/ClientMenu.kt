package de.miraculixx.mchallenge.fabric.client.menu

import de.miraculixx.mchallenge.fabric.network.ChallengeChannels
import de.miraculixx.mchallenge.fabric.network.MenuAction
import de.miraculixx.mchallenge.fabric.network.MenuActionType
import de.miraculixx.mchallenge.fabric.network.MenuState
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mutils.fabric.client.ClientNetwork
import net.minecraft.client.Minecraft

/** A menu that has to be refreshed when the server sends new values */
interface MenuView {
    fun refresh()
}

object ClientMenu {
    lateinit var state: MenuState
        private set

    internal fun register() = ClientNetwork.receive(ChallengeChannels.MENU) {
        state = it
        val mc = Minecraft.getInstance()
        val screen = mc.gui.screen()
        if (screen is MenuView) screen.refresh()
        else if (it.open) mc.gui.setScreen(ChallengeScreen())
    }

    fun get(challenge: Challenges) = state.challenges.firstOrNull { it.id == challenge.name }

    fun send(type: MenuActionType, challenge: Challenges? = null, setting: String = "", value: String = "") =
        ClientNetwork.send(ChallengeChannels.MENU_ACTION, MenuAction(type, challenge?.name ?: "", setting, value))
}
