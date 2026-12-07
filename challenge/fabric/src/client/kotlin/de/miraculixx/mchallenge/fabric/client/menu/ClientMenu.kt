package de.miraculixx.mchallenge.fabric.client.menu

import de.miraculixx.mutils.fabric.client.ui.*
import de.miraculixx.challenge.api.modules.challenges.ChallengeTags
import de.miraculixx.mchallenge.fabric.network.ChallengeChannels
import de.miraculixx.mchallenge.fabric.network.MenuAction
import de.miraculixx.mchallenge.fabric.network.MenuActionType
import de.miraculixx.mchallenge.fabric.network.MenuState
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mutils.fabric.client.ClientNetwork
import net.minecraft.client.Minecraft
import net.minecraft.world.level.storage.LevelResource

/** A menu that has to be refreshed when the server sends new values */
interface MenuView {
    fun refresh()
}

/** What the menu shows when it opens again. Only kept in memory, one per world or server */
class MenuMemory {
    var search = ""
    var favorites = false
    var history = false
    var tag: ChallengeTags? = null
    val collapsed = mutableSetOf<String>()
    var scroll = 0.0
    var settings: Challenges? = null
    var settingsScroll = 0.0
    val settingsCollapsed = mutableSetOf<String>()
}

object ClientMenu {
    lateinit var state: MenuState
        private set
    private val memories = HashMap<String, MenuMemory>()

    val memory: MenuMemory
        get() {
            val mc = Minecraft.getInstance()
            val place = mc.singleplayerServer?.let { "world:" + it.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize() }
                ?: mc.currentServer?.let { "server:" + it.ip } ?: "unknown"
            return memories.getOrPut(place) { MenuMemory() }
        }

    internal fun register() = ClientNetwork.receive(ChallengeChannels.MENU) {
        state = it
        val mc = Minecraft.getInstance()
        val screen = mc.gui.screen()
        if (screen is MenuView) screen.refresh()
        else if (it.open) {
            val menu = ChallengeScreen()
            mc.gui.setScreen(memory.settings?.let { challenge -> SettingsScreen(menu, challenge) } ?: menu)
        }
    }

    fun get(challenge: Challenges) = state.challenges.firstOrNull { it.id == challenge.name }

    fun send(type: MenuActionType, challenge: Challenges? = null, setting: String = "", value: String = "") =
        ClientNetwork.send(ChallengeChannels.MENU_ACTION, MenuAction(type, challenge?.name ?: "", setting, value))
}
