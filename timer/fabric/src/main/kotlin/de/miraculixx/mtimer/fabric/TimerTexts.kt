package de.miraculixx.mtimer.fabric

import de.miraculixx.mcommons.serializer.miniMessage
import net.kyori.adventure.platform.modcommon.MinecraftAudiences
import net.kyori.adventure.text.Component
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.core.RegistryAccess
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import org.yaml.snakeyaml.Yaml
import net.minecraft.network.chat.Component as NativeComponent

/**
 * Texts of the timer from `data/language/mtimer`. Kept apart from the texts of mc-commons, because those are one global
 * table that MChallenge fills in the same game
 */
object TimerTexts {
    const val FALLBACK = "en"
    val languages = listOf("en", "de", "es", "fr")
    private val loaded = HashMap<String, Map<String, Any>>()

    fun load() = languages.forEach { language ->
        javaClass.getResourceAsStream("/language/mtimer/$language.yml")?.use { loaded[language] = Yaml().load(it) ?: emptyMap() }
    }

    private fun raw(language: String, key: String): String? {
        var route: Any? = loaded[language]
        key.split('.').forEach { route = (route as? Map<*, *>)?.get(it) ?: return null }
        return route as? String
    }

    fun string(language: String, key: String, vararg input: String): String {
        var text = raw(language, key) ?: raw(FALLBACK, key) ?: key
        input.forEachIndexed { i, value -> text = text.replace("<input-${i + 1}>", value) }
        return text
    }

    fun has(key: String) = raw(FALLBACK, key) != null
}

private val serializer = MinecraftAudiences.nonWrappingSerializer { RegistryAccess.EMPTY }

fun Component.native(): NativeComponent = serializer.serialize(this)

fun languageOf(code: String) = code.substringBefore('_').lowercase().takeIf { it in TimerTexts.languages } ?: TimerTexts.FALLBACK
val ServerPlayer.language get() = languageOf(clientInformation().language())
val CommandSourceStack.language get() = player?.language ?: TimerTexts.FALLBACK

/** MiniMessage text of [key] in [language] */
fun text(language: String, key: String, vararg input: String): Component = miniMessage.deserialize("<!i>" + TimerTexts.string(language, key, *input))

private val prefix: Component = miniMessage.deserialize("<dark_aqua><b>MTimer</b></dark_aqua> <dark_gray>≫</dark_gray> ")

fun ServerPlayer.send(message: Component) = sendSystemMessage(prefix.append(message.colorIfAbsent(net.kyori.adventure.text.format.NamedTextColor.GRAY)).native())
fun ServerPlayer.send(key: String, vararg input: String) = send(text(language, key, *input))
fun CommandSourceStack.send(key: String, vararg input: String) =
    player?.send(key, *input) ?: sendSystemMessage(prefix.append(text(language, key, *input)).native())

/** Every player gets the message in their own language */
fun MinecraftServer.broadcast(key: String, vararg input: String) {
    playerList.players.forEach { it.send(key, *input) }
    logger.info(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(text(TimerTexts.FALLBACK, key, *input)))
}

/** Operators and the host of a singleplayer world, even without cheats */
val CommandSourceStack.isAdmin get() = Commands.LEVEL_GAMEMASTERS.check(permissions()) || player?.let { server.isSingleplayerOwner(it.nameAndId()) } == true
val ServerPlayer.isAdmin get() = createCommandSourceStack().isAdmin
