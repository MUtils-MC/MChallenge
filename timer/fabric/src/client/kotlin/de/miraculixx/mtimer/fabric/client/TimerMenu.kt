package de.miraculixx.mtimer.fabric.client

import com.mojang.blaze3d.platform.InputConstants
import de.miraculixx.mcommons.serializer.miniMessage
import de.miraculixx.mtimer.fabric.*
import de.miraculixx.mutils.fabric.client.ClientNetwork
import de.miraculixx.mutils.fabric.client.ui.MenuTexts
import de.miraculixx.mutils.fabric.root
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.util.Util
import net.minecraft.world.level.storage.LevelResource
import java.util.*

private val language get() = languageOf(Minecraft.getInstance().languageManager.selected)

fun tr(key: String, vararg input: String): Component = text(language, key, *input).native()

/** Plain text without tags, for descriptions in small text */
fun trPlain(key: String, vararg input: String): String = PlainTextComponentSerializer.plainText().serialize(miniMessage.deserialize(TimerTexts.string(language, key, *input)))

/** A menu that has to be refreshed when the server sends new values */
interface TimerView {
    fun refresh()
}

/** What the menu shows when it opens again. Only kept in memory, one per world or server */
class TimerMemory {
    var personal = false
    var scroll = 0.0
    val collapsed = mutableSetOf<String>()
    /** Groups shown before, a new group starts collapsed unless it is the first */
    val known = mutableSetOf<String>()
}

object TimerMenu {
    lateinit var state: TimerMenuState
        private set
    private var receivedAt = 0L
    private val memories = HashMap<String, TimerMemory>()

    val memory: TimerMemory
        get() {
            val mc = Minecraft.getInstance()
            val place = mc.singleplayerServer?.let { "world:" + it.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize() }
                ?: mc.currentServer?.let { "server:" + it.ip } ?: "unknown"
            return memories.getOrPut(place) { TimerMemory() }
        }

    val texts
        get() = MenuTexts(tr("fabric.menu.settings"), tr("fabric.menu.theme"), trPlain("fabric.menu.themeInfo"), tr("fabric.menu.compact"),
            trPlain("fabric.menu.compactInfo")) { tr("fabric.menu.themes.${it.id}") }

    fun register() {
        ClientNetwork.receive(TimerChannels.MENU) {
            state = it
            receivedAt = Util.getMillis()
            val mc = Minecraft.getInstance()
            val screen = mc.gui.screen()
            if (screen is TimerView) screen.refresh()
            else if (it.open) {
                memory.personal = it.personalTab
                mc.gui.setScreen(TimerScreen())
            }
        }
        val category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("mtimer", "main"))
        val key = KeyMappingHelper.registerKeyMapping(KeyMapping("key.mtimer.menu", InputConstants.KEY_I, category))
        ClientTickEvents.END_CLIENT_TICK.register { mc -> while (key.consumeClick()) openMenu(mc) }
    }

    /** Runs the command, so the server checks permissions and servers with the plugin open their menu too. The global timer is only sent to admins */
    private fun openMenu(mc: Minecraft) {
        val player = mc.player ?: return
        val command = listOf("timer", "ptimer").firstOrNull { player.connection.commandSuggestions().root.getChild(it) != null }
        if (command != null) player.connection.sendCommand(command)
        else player.sendOverlayMessage(Component.translatable("mtimer.menu.missing"))
    }

    fun info(personal: Boolean) = if (personal) state.personal else state.global

    /** Time of a timer now, counted on since the last state of the server */
    fun time(info: TimerInfo): Long {
        if (!info.running) return info.time
        val passed = Util.getMillis() - receivedAt
        return (info.time + if (info.countUp) passed else -passed).coerceAtLeast(0)
    }

    fun design(id: String) = state.designs.firstOrNull { it.id == id }

    fun send(action: TimerAction, personal: Boolean, key: String = "", value: String = "") =
        ClientNetwork.send(TimerChannels.MENU_ACTION, TimerMenuAction(action, personal, key, value))
}
