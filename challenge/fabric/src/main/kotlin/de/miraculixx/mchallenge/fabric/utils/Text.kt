package de.miraculixx.mchallenge.fabric.utils

import de.miraculixx.mchallenge.fabric.logger
import de.miraculixx.mcommons.text.*
import de.miraculixx.mutils.fabric.network.CoreNetwork
import net.kyori.adventure.platform.modcommon.MinecraftAudiences
import net.kyori.adventure.text.Component
import net.minecraft.commands.CommandSourceStack
import net.minecraft.core.RegistryAccess
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.util.*
import net.minecraft.network.chat.Component as NativeComponent

private val serializer = MinecraftAudiences.nonWrappingSerializer { RegistryAccess.EMPTY }

fun Component.native(): NativeComponent = serializer.serialize(this)

fun localeOf(language: String): Locale = Locale.of(language.substringBefore('_'))
val ServerPlayer.locale get() = localeOf(clientInformation().language())
val CommandSourceStack.locale get() = player?.locale ?: defaultLocale

/** Text without an own color is gray, only important parts are highlighted */
fun chat(message: Component) = prefix + message.colorIfAbsent(cBase)

private var captured: Pair<ServerPlayer, MutableList<Component>>? = null

/** Records the messages [player] gets while [action] runs. They are still sent */
fun <T> capture(player: ServerPlayer?, action: () -> T): Pair<T, List<Component>> {
    if (player == null) return action() to emptyList()
    val list = ArrayList<Component>()
    val before = captured
    captured = player to list
    try {
        return action() to list
    } finally {
        captured = before
    }
}

fun ServerPlayer.send(message: Component) {
    captured?.takeIf { it.first == this }?.second?.add(message)
    sendSystemMessage(chat(message).native())
}

/** Only for players without the mod, because the display already shows it */
fun ServerPlayer.sendVanilla(message: Component) {
    if (!CoreNetwork.hasMod(this)) send(message)
}

fun CommandSourceStack.send(message: Component) = player?.send(message) ?: sendSystemMessage(chat(message).native())
fun CommandSourceStack.send(key: String, vararg input: String) = send(locale.msg(key, input.asList()))

/** Every player gets the message in their own language */
fun MinecraftServer.broadcast(key: String, vararg input: String) {
    playerList.players.forEach { it.send(it.locale.msg(key, input.asList())) }
    logger.info(defaultLocale.msg(key, input.asList()).plainText())
}
