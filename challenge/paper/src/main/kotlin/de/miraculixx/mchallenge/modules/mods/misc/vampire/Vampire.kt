package de.miraculixx.mchallenge.modules.mods.misc.vampire

import de.miraculixx.challenge.api.modules.challenges.Challenge
import de.miraculixx.kpaper.event.listen
import de.miraculixx.kpaper.event.register
import de.miraculixx.kpaper.event.unregister
import de.miraculixx.kpaper.extensions.onlinePlayers
import de.miraculixx.mchallenge.modules.spectator.Spectator
import org.bukkit.event.EventPriority
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.util.*

class Vampire : Challenge {
    private val dataMap: MutableMap<UUID, VampireData> = mutableMapOf()

    override fun register() {
        onJoin.register()
        onQuit.register()
        dataMap.forEach { (_, data) -> data.running = true }
    }

    override fun unregister() {
        onJoin.unregister()
        onQuit.unregister()
        dataMap.forEach { (_, data) -> data.running = false }
    }

    override fun start(): Boolean {
        onlinePlayers.forEach { player ->
            if (Spectator.isSpectator(player.uniqueId)) return@forEach
            dataMap[player.uniqueId] = VampireData(player.uniqueId)
        }
        return true
    }

    override fun stop() {
        dataMap.forEach { (_, data) -> data.stop() }
        dataMap.clear()
    }

    private val onJoin = listen<PlayerJoinEvent>(priority = EventPriority.HIGHEST, register = false) {
        val player = it.player
        //if (Spectator.isSpectator(player.uniqueId)) return@listen
        val data = dataMap.getOrPut(player.uniqueId) { VampireData(player.uniqueId) }
        data.running = true
        data.showBar(player)
    }

    private val onQuit = listen<PlayerQuitEvent>(register = false) {
        dataMap[it.player.uniqueId]?.running = false
    }
}