package de.miraculixx.mchallenge.modules.mods.multiplayer.partnerItems

import de.miraculixx.challenge.api.modules.challenges.Challenge
import de.miraculixx.kpaper.event.listen
import de.miraculixx.kpaper.event.register
import de.miraculixx.kpaper.event.unregister
import de.miraculixx.kpaper.extensions.broadcast
import de.miraculixx.kpaper.extensions.bukkit.msg
import de.miraculixx.kpaper.extensions.onlinePlayers
import de.miraculixx.kpaper.runnables.task
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.modules.challenges.challenges
import de.miraculixx.mchallenge.modules.challenges.getSetting
import de.miraculixx.mchallenge.modules.spectator.Spectator
import de.miraculixx.mchallenge.utils.getDominantLocale
import de.miraculixx.mcommons.namespace
import de.miraculixx.mcommons.text.*
import net.kyori.adventure.bossbar.BossBar
import org.bukkit.*
import org.bukkit.entity.Player
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.persistence.PersistentDataType
import java.util.*

class PartnerItems : Challenge {
    private val dominantLocale = getDominantLocale()
    private val msgTimeLeft = dominantLocale.msgString("event.partnerItems.timeLeft")
    private val deathKey = NamespacedKey(namespace, "death.custom")

    private val maxTime: Int
    private val preventWrong: Boolean

    private val bars: MutableMap<UUID, BossBar> = mutableMapOf()
    private val collected: MutableMap<UUID, Int> = mutableMapOf()
    private var target: Material? = null
    private var targetAmount = 0
    private var timeLeft = 0

    private var running = false
    private var stopped = false

    init {
        val settings = challenges.getSetting(Challenges.PARTNER_ITEMS).settings
        maxTime = settings["time"]?.toInt()?.getValue() ?: 300
        preventWrong = settings["prevent"]?.toBool()?.getValue() ?: true
    }

    override fun start(): Boolean {
        if (getParticipants().size < 2) {
            broadcast(prefix + cmp("Partner Items - At least 2 players are required!", cError))
            return false
        }
        scheduler()
        return true
    }

    override fun stop() {
        stopped = true
        hideBars()
        collected.clear()
        target = null
    }

    override fun register() {
        onPickup.register()
        onJoin.register()
        onQuit.register()
        onDeath.register()
        running = true
    }

    override fun unregister() {
        onPickup.unregister()
        onJoin.unregister()
        onQuit.unregister()
        onDeath.unregister()
        running = false
    }

    private val onPickup = listen<EntityPickupItemEvent>(register = false) {
        val player = it.entity as? Player ?: return@listen
        if (!player.isPlaying()) return@listen
        val stack = it.item.itemStack
        val goal = target

        if (goal == null) {
            startRound(player, stack.type, stack.amount)
            return@listen
        }

        if (stack.type != goal) {
            if (!collected.containsKey(player.uniqueId)) return@listen
            if (preventWrong) it.isCancelled = true
            else fail(player, "wrongItem")
            return@listen
        }

        val uuid = player.uniqueId
        val current = collected[uuid] ?: return@listen
        if (current >= targetAmount) return@listen
        val new = current + stack.amount
        collected[uuid] = new
        if (new >= targetAmount) {
            player.playSound(player, Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.5f)
            player.sendMessage(prefix + dominantLocale.msg("event.partnerItems.finished"))
        }
        updateBars()
        checkComplete()
    }

    private val onJoin = listen<PlayerJoinEvent>(register = false) {
        val player = it.player
        if (target == null || !collected.containsKey(player.uniqueId)) return@listen
        player.showBossBar(getBar(player.uniqueId))
        updateBars()
    }

    private val onQuit = listen<PlayerQuitEvent>(register = false) { dropPlayer(it.player) }

    private val onDeath = listen<PlayerDeathEvent>(register = false) { dropPlayer(it.player) }

    private fun startRound(leader: Player, material: Material, amount: Int) {
        val participants = getParticipants()
        if (participants.size < 2) return

        target = material
        targetAmount = amount
        timeLeft = maxTime
        collected.clear()
        participants.forEach { collected[it.uniqueId] = if (it.uniqueId == leader.uniqueId) amount else 0 }

        participants.forEach { player ->
            player.showBossBar(getBar(player.uniqueId))
            player.playSound(player, Sound.ENTITY_PUFFER_FISH_BLOW_OUT, 1f, 1.5f)
            player.sendMessage(
                prefix + player.msg(
                    "event.partnerItems.newTask",
                    listOf(leader.name, "$amount", "<lang:${material.translationKey()}>", "$maxTime")
                )
            )
        }
        updateBars()
    }

    private fun checkComplete() {
        if (target == null) return
        if (collected.isEmpty()) {
            resetRound()
            return
        }
        if (collected.values.any { it < targetAmount }) return
        collected.keys.mapNotNull { Bukkit.getPlayer(it) }.forEach { player ->
            player.playSound(player, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.2f)
            player.sendMessage(prefix + player.msg("event.partnerItems.success"))
        }
        resetRound()
    }

    private fun resetRound() {
        target = null
        targetAmount = 0
        timeLeft = 0
        collected.clear()
        hideBars()
    }

    private fun dropPlayer(player: Player) {
        val uuid = player.uniqueId
        bars.remove(uuid)?.let { player.hideBossBar(it) }
        if (collected.remove(uuid) == null) return
        if (collected.size < 2) resetRound()
        else checkComplete()
    }

    private fun fail(player: Player, reason: String) {
        player.persistentDataContainer.set(deathKey, PersistentDataType.STRING, "partnerItems.$reason")
        player.playSound(player, Sound.BLOCK_BEACON_DEACTIVATE, 1f, 1f)
        player.kill()
    }

    private fun scheduler() {
        task(true, 0, 20) {
            if (stopped) it.cancel()
            if (!running || target == null) return@task

            if (timeLeft <= 0) {
                collected.filter { entry -> entry.value < targetAmount }.keys
                    .mapNotNull { uuid -> Bukkit.getPlayer(uuid) }
                    .forEach { player -> fail(player, "timeout") }
                resetRound()
                return@task
            }
            timeLeft--
            updateBars()
        }
    }

    private fun hideBars() {
        bars.forEach { (uuid, bar) -> Bukkit.getPlayer(uuid)?.hideBossBar(bar) }
        bars.clear()
    }

    private fun updateBars() {
        val goal = target ?: return
        bars.forEach { (uuid, bar) ->
            val amount = collected[uuid]
            val done = amount != null && amount >= targetAmount
            bar.name(
                cmpTranslatableVanilla(goal.translationKey(), if (done) "<green>" else cHighlight, true) +
                        cmp(" ${amount ?: 0}/$targetAmount ") + cmp("($msgTimeLeft ") + cmp("${timeLeft}s", cMark) + cmp(")")
            )
            bar.progress((timeLeft.toFloat() / maxTime).coerceIn(0f, 1f))
            bar.color(
                when {
                    done -> BossBar.Color.GREEN
                    bar.progress() <= 0.15f -> BossBar.Color.RED
                    bar.progress() <= 0.5f -> BossBar.Color.YELLOW
                    else -> BossBar.Color.BLUE
                }
            )
        }
    }

    private fun getBar(uuid: UUID) = bars.getOrPut(uuid) {
        BossBar.bossBar(cmp(""), 1f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS)
    }

    private fun getParticipants() = onlinePlayers.filter { it.isPlaying() }

    private fun Player.isPlaying() = gameMode == GameMode.SURVIVAL && !Spectator.isSpectator(uniqueId)
}
