package de.miraculixx.mchallenge.fabric.utility

import de.miraculixx.mchallenge.fabric.command.*
import de.miraculixx.mchallenge.fabric.logger
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mchallenge.utils.config.ConfigManager
import de.miraculixx.mcommons.text.msg
import net.fabricmc.api.EnvType
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.levelgen.WorldOptions
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.*
import kotlin.io.path.*

/** `/reset [seed|recreate]`: a new world with the same challenge settings, the old one is deleted */
object WorldReset {
    const val RECREATE = "recreate"

    /** Files of a world that are no progress and stay */
    val KEEP = setOf("datapacks", "resources.zip")

    /** Set by the client. Leaves the singleplayer world, deletes it and creates it again with the seed (null is random) */
    var singleplayer: ((MinecraftServer, Long?) -> Unit)? = null

    internal fun command() = literal("reset", true) {
        run { reset(null) }
        then(text("seed", true) { listOf(RECREATE) }.run { reset(arg("seed")) })
    }

    private fun Ctx.reset(input: String?) {
        val server = source.server
        val seed = when (input?.trim()?.lowercase()) {
            null, "" -> null
            RECREATE -> server.overworld().seed
            else -> WorldOptions.parseSeed(input).asLong
        }
        val host = singleplayer.takeIf { !server.isDedicatedServer }
        server.playerList.players.toList().filter { host == null || !server.isSingleplayerOwner(it.nameAndId()) }.forEach {
            it.connection.disconnect(it.locale.msg("command.reset", listOf(source.textName)).native())
        }
        if (host != null) return host(server, seed)

        ConfigManager.settings.reset = true
        ConfigManager.settings.resetSeed = seed?.toString()
        ConfigManager.save()
        logger.info("World reset by ${source.textName}, it happens on the next start")
        server.halt(false)
    }

    /** Dedicated servers delete the world on the next start, before server.properties and the world are read */
    internal fun onStart() {
        val settings = ConfigManager.settings
        if (FabricLoader.getInstance().environmentType != EnvType.SERVER || !settings.reset) return
        val properties = Path("server.properties")
        val args = FabricLoader.getInstance().getLaunchArguments(true)
        fun option(name: String) = args.indexOf("--$name").takeIf { it in 0 until args.lastIndex }?.let { args[it + 1] }
        val levelName = option("world") ?: Properties().apply { if (properties.exists()) properties.reader().use { load(it) } }.getProperty("level-name", "world")
        val level = Path(option("universe") ?: ".").resolve(levelName)

        logger.info("Resetting world ${level.toAbsolutePath()}")
        runCatching { deleteLevel(level) }.onFailure { logger.error("Could not delete the world", it) }
        runCatching { if (properties.exists()) setSeed(properties, settings.resetSeed ?: "") }.onFailure { logger.error("Could not set the new seed", it) }
        settings.reset = false
        settings.resetSeed = null
        ConfigManager.save()
    }

    @OptIn(ExperimentalPathApi::class)
    fun deleteLevel(level: Path) {
        if (!level.isDirectory()) return
        level.listDirectoryEntries().filter { it.name !in KEEP }.forEach { it.deleteRecursively() }
    }

    private fun setSeed(properties: Path, seed: String) {
        val entry = "level-seed=" + seed.replace("\\", "\\\\")
        val lines = Files.readAllLines(properties, StandardCharsets.ISO_8859_1)
        val index = lines.indexOfFirst { it.startsWith("level-seed=") }
        if (index >= 0) lines[index] = entry else lines += entry
        Files.write(properties, lines, StandardCharsets.ISO_8859_1)
    }
}
