package de.miraculixx.mchallenge.fabric.mods.misc

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.utils.AreaIcons
import de.miraculixx.mchallenge.modules.mods.misc.areaTimer.AreaTimerMode
import de.miraculixx.mcommons.serializer.miniMessage
import net.minecraft.server.level.ServerPlayer
import java.util.*

/** Every area can only be visited for some time. With global, all players share the time of an area */
class AreaTimer(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val max = ctx.int("time")
    private val global = ctx.bool("global")
    private val mode = AreaTimerMode.valueOf(ctx.enum("mode"))
    private val times = HashMap<Pair<UUID?, String>, Int>()
    private val display = ctx.display("area", "grass_block")

    init {
        display.updateEach { player ->
            val area = area(player)
            val left = times[key(player, area)] ?: max
            DisplayContent(miniMessage.deserialize(area), left / max.toFloat(), left, icon = icon(player))
        }
        ctx.task(20, 20) { tick() }
    }

    private fun tick() {
        val counted = HashSet<Pair<UUID?, String>>()
        ctx.players.forEach { player ->
            val key = key(player, area(player))
            if (!player.playing) return@forEach
            val left = times[key] ?: max
            if (left <= 0) return@forEach ctx.kill(player, "timeRunOut")
            if (counted.add(key)) times[key] = left - 1
        }
        ctx.players.forEach { display.show(it) }
    }

    private fun icon(player: ServerPlayer): String {
        val level = player.level()
        return when (mode) {
            AreaTimerMode.BIOMES -> AreaIcons.biome(level.getBiome(player.blockPosition()))
            AreaTimerMode.HEIGHT -> AreaIcons.height(level, player.blockY)
            AreaTimerMode.CHUNKS, AreaTimerMode.WORLD -> AreaIcons.world(level)
        }
    }

    private fun key(player: ServerPlayer, area: String) = (if (global) null else player.uuid) to "${player.level().dimension().identifier()} $area"

    /** Also the text of the display, as MiniMessage */
    private fun area(player: ServerPlayer): String = when (mode) {
        AreaTimerMode.BIOMES -> player.level().getBiome(player.blockPosition()).unwrapKey().map { "<lang:biome.${it.identifier().namespace}.${it.identifier().path}>" }.orElse("?")
        AreaTimerMode.CHUNKS -> "Chunk ${player.chunkPosition().x} ${player.chunkPosition().z}"
        AreaTimerMode.HEIGHT -> "Y ${player.blockY}"
        AreaTimerMode.WORLD -> player.level().dimension().identifier().path.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}
