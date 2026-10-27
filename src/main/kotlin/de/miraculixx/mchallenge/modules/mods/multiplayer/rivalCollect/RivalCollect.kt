package de.miraculixx.mchallenge.modules.mods.multiplayer.rivalCollect

import de.miraculixx.challenge.api.modules.challenges.Challenge
import de.miraculixx.kpaper.event.listen
import de.miraculixx.kpaper.event.register
import de.miraculixx.kpaper.event.unregister
import de.miraculixx.kpaper.extensions.broadcast
import de.miraculixx.kpaper.extensions.bukkit.msg
import de.miraculixx.kpaper.extensions.bukkit.language
import de.miraculixx.kpaper.extensions.onlinePlayers
import de.miraculixx.kpaper.gui.items.skullTexture
import de.miraculixx.kpaper.items.*
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.modules.challenges.challenges
import de.miraculixx.mchallenge.modules.challenges.getSetting
import de.miraculixx.mchallenge.modules.challenges.interfaces.CommandChallenge
import de.miraculixx.mchallenge.modules.spectator.Spectator
import de.miraculixx.mchallenge.utils.command
import de.miraculixx.mchallenge.utils.getItems
import de.miraculixx.mcommons.extensions.enumOf
import de.miraculixx.mcommons.serializer.miniMessage
import de.miraculixx.mcommons.statics.KColors
import de.miraculixx.mcommons.text.*
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentManyPlayers
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentOnePlayer
import dev.jorel.commandapi.kotlindsl.integerArgument
import dev.jorel.commandapi.kotlindsl.literalArgument
import dev.jorel.commandapi.kotlindsl.playerExecutor
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import org.bukkit.*
import org.bukkit.block.Biome
import org.bukkit.command.CommandSender
import org.bukkit.entity.EntityType
import org.bukkit.entity.Player
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta
import java.util.*

class RivalCollect : Challenge, CommandChallenge {
    private var items: List<Material>
    private var biomes: List<Biome>
    private var mobs: List<EntityType>
    private var modes: List<RivalCollectMode>
    private val jokerAmount: Int

    private val progress: MutableMap<UUID, MutableList<CollectProgress>> = mutableMapOf()
    private val playerData: MutableMap<UUID, RivalPlayerData> = mutableMapOf()

    @Suppress("UNCHECKED_CAST")
    override val command = command("rivalscollect") {
        literalArgument("joker") {
            withPermission("mchallenge.command.rivalscollect.joker")
            integerArgument("amount", 1, 64) {
                playerExecutor { player, args ->
                    giveJokers(player, listOf(player), args[0] as Int)
                }
                entitySelectorArgumentManyPlayers("players") {
                    anyExecutor { sender, args ->
                        giveJokers(sender, args[1] as Collection<Player>, args[0] as Int)
                    }
                }
            }
        }
        literalArgument("score") {
            playerExecutor { player, _ ->
                player.sendMessage(prefix + player.msg("event.rivalCollect.score", listOf(player.name, getScore(player.uniqueId).toString())))
            }
            entitySelectorArgumentOnePlayer("player") {
                withPermission("mchallenge.command.rivalscollect.score.other")
                anyExecutor { sender, args ->
                    val target = args[0] as Player
                    sender.sendMessage(prefix + sender.msg("event.rivalCollect.score", listOf(target.name, getScore(target.uniqueId).toString())))
                }
            }
        }
        literalArgument("leaderboard") {
            withPermission("mchallenge.command.rivalscollect.leaderboard")
            anyExecutor { sender, _ ->
                getLeaderboard().forEach { sender.sendMessage(it) }
            }
        }
    }

    init {
        val settings = challenges.getSetting(Challenges.RIVALS_COLLECT).settings
        val modeSection = settings["mode"]?.toSection()?.getValue()
        modes = buildList {
            items = modeSection?.get("items")?.toBool()?.getValue()?.let {
                if (it) {
                    add(RivalCollectMode.ITEMS)
                    getItems(false, false)
                } else emptyList()
            } ?: emptyList()

            biomes = modeSection?.get("biomes")?.toBool()?.getValue()?.let {
                if (it) {
                    add(RivalCollectMode.BIOMES)
                    Registry.BIOME.toList()
                } else emptyList()
            } ?: emptyList()

            mobs = modeSection?.get("mobs")?.toBool()?.getValue()?.let {
                if (it) {
                    add(RivalCollectMode.MOBS)
                    getLivingMobs(true)
                } else emptyList()
            } ?: emptyList()
        }
        jokerAmount = settings["joker"]?.toInt()?.getValue() ?: 3
    }

    override fun start(): Boolean {
        onlinePlayers.forEach { player ->
            if (!player.isParticipant()) return@forEach
            player.announceNext(null)
            player.inventory.addItem(createJoker(jokerAmount))
        }
        registerCommand()
        return true
    }

    override fun stop() {
        unregisterCommand()
        progress.clear()
        playerData.forEach { (p, b) ->
            val player = Bukkit.getPlayer(p) ?: return@forEach
            player.hideBossBar(b.bossBar)
            player.inventory.forEach { item ->
                if (item.isJoker()) player.inventory.removeItem(item)
            }
        }
        playerData.clear()
    }

    override fun register() {
        onJokerClick.register()
        onJoin.register()
        onDeath.register()

        if (modes.contains(RivalCollectMode.ITEMS)) {
            onCollect.register()
            onInvClick.register()
        }
        if (modes.contains(RivalCollectMode.BIOMES)) onMoveInBiome.register()
        if (modes.contains(RivalCollectMode.MOBS)) onKill.register()
    }

    override fun unregister() {
        onJokerClick.unregister()
        onJoin.unregister()
        onDeath.unregister()

        if (modes.contains(RivalCollectMode.ITEMS)) {
            onCollect.unregister()
            onInvClick.unregister()
        }
        if (modes.contains(RivalCollectMode.BIOMES)) onMoveInBiome.unregister()
        if (modes.contains(RivalCollectMode.MOBS)) onKill.unregister()

        //Announce Stats
        onlinePlayers.forEach { it.playSound(it, Sound.BLOCK_BEACON_POWER_SELECT, 1f, 1f) }
        getLeaderboard().forEach { broadcast(it) }
    }

    private val onCollect = listen<EntityPickupItemEvent>(register = false) {
        if (it.entity !is Player) return@listen
        checkItem(it.entity as Player, it.item.itemStack.type)
    }
    private val onInvClick = listen<InventoryClickEvent>(register = false) {
        if (it.whoClicked !is Player) return@listen
        checkItem(it.whoClicked as Player, it.currentItem?.type ?: return@listen)
    }

    private val onMoveInBiome = listen<PlayerMoveEvent>(register = false) {
        val to = it.to
        val from = it.from
        val biome = to.block.biome
        if (biome == from.block.biome) return@listen
        checkBiome(it.player, biome)
    }

    private val onKill = listen<EntityDeathEvent>(register = false) {
        val killer = it.entity.killer ?: return@listen
        checkMob(killer, it.entityType)
    }

    private val onJoin = listen<PlayerJoinEvent>(register = false) {
        val player = it.player
        val data = playerData[player.uniqueId]
        if (data != null) player.showBossBar(data.bossBar)
        else if (player.isParticipant()) {
            player.announceNext(null)
            player.inventory.addItem(createJoker(jokerAmount))
        }
    }

    private val onDeath = listen<PlayerDeathEvent>(register = false) {
        val jokers = it.drops.filter { item -> item.isJoker() }
        it.drops.removeAll(jokers)
        it.itemsToKeep.addAll(jokers)
    }

    private val onJokerClick = listen<PlayerInteractEvent>(register = false) {
        val player = it.player
        val item = player.inventory.itemInMainHand
        if (item.isJoker()) {
            //A Joker has been activated
            val uuid = player.uniqueId
            val key = progress[uuid]?.lastOrNull()?.key ?: return@listen
            when (playerData[uuid]?.currentType) {
                RivalCollectMode.ITEMS -> {
                    val newItem = enumOf<Material>(key) ?: Material.STONE
                    player.inventory.addItem(ItemStack(newItem))
                    checkItem(player, newItem)
                }

                RivalCollectMode.BIOMES -> {
                    val biome = Registry.BIOME.get(NamespacedKey("minecraft", key)) ?: Biome.PLAINS
                    checkBiome(player, biome)
                }

                RivalCollectMode.MOBS -> {
                    val newMob = enumOf<EntityType>(key) ?: EntityType.ZOMBIE
                    checkMob(player, newMob)
                }

                else -> Unit
            }

            if (item.amount > 1) item.amount -= 1
            else item.type = Material.AIR
            player.inventory.setItemInMainHand(item)
            it.isCancelled = true
        }
    }

    private fun getScore(uuid: UUID) = progress[uuid]?.size?.minus(1)?.coerceAtLeast(0) ?: 0

    private fun getLeaderboard(): List<Component> = buildList {
        add(miniMessage.deserialize("<blue><st>          </st>[ Leaderboard ]<st>          "))
        progress.keys.sortedByDescending { getScore(it) }.forEachIndexed { index, uuid ->
            val rank = when (index) {
                0 -> cmp("①", cError, bold = true)
                1 -> cmp("②", NamedTextColor.GOLD, bold = true)
                2 -> cmp("③", NamedTextColor.YELLOW, bold = true)
                else -> cmp("${index + 1}", NamedTextColor.GRAY)
            }
            add(rank + cmp(" - ") + cmp("${Bukkit.getOfflinePlayer(uuid).name} (${getScore(uuid)})", NamedTextColor.WHITE))
        }
    }

    private fun giveJokers(sender: CommandSender, targets: Collection<Player>, amount: Int) {
        targets.forEach { it.inventory.addItem(createJoker(amount)) }
        sender.sendMessage(prefix + sender.msg("event.rivalCollect.jokerGiven", listOf(amount.toString(), targets.size.toString())))
    }

    private fun createJoker(amount: Int) = itemStack(Material.PLAYER_HEAD) {
        meta<SkullMeta> {
            name = cmp("Joker", cError, bold = true)
            customModel = 501
            skullTexture(
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNTJkZDExZGEwNDI1MmY3NmI2OTM0YmMyNjYxMmY1NGYyNjRmMzBlZWQ3NGRmODk5NDEyMDllMTkxYmViYzBhMiJ9fX0="
            )
        }
        this.amount = amount
    }

    private fun ItemStack?.isJoker() = this?.type == Material.PLAYER_HEAD && itemMeta?.customModel == 501

    private fun Player.isParticipant() = !Spectator.isSpectator(uniqueId) && gameMode != GameMode.SPECTATOR

    private fun checkItem(player: Player, material: Material) {
        val uuid = player.uniqueId
        val list = progress[uuid] ?: return
        val current = list.last()
        if (current.key == material.name) {
            player.announceNext(material.translationKey())
        }
    }

    private fun checkBiome(player: Player, biome: Biome) {
        val uuid = player.uniqueId
        val list = progress[uuid] ?: return
        val current = list.last()
        if (current.key == biome.key.key) {
            player.announceNext(biome.translationKey())
        }
    }

    private fun checkMob(player: Player, mob: EntityType) {
        val uuid = player.uniqueId
        val list = progress[uuid] ?: return
        val current = list.last()
        if (current.key == mob.name) {
            player.announceNext(mob.translationKey())
        }
    }

    private fun Player.announceNext(oldKey: String?) {
        // Calculate Next Task
        val newMode = modes.random()
        val progress = this@RivalCollect.progress.getOrPut(uniqueId) { mutableListOf() }
        val data = when (newMode) {
            RivalCollectMode.ITEMS -> {
                val copy = items.toMutableList()
                copy.removeAll(progress.filter { it.type == RivalCollectMode.ITEMS }.map { enumOf<Material>(it.key) }.toSet())
                val newEntry = copy.random()
                RivalObject(newEntry.translationKey(), KColors.LIGHTYELLOW, newEntry.name)
            }

            RivalCollectMode.BIOMES -> {
                val copy = biomes.toMutableList()
                copy.removeAll(progress.filter { it.type == RivalCollectMode.BIOMES }.mapNotNull { Registry.BIOME.get(NamespacedKey("minecraft", it.key)) }.toSet())
                val newEntry = copy.random()
                RivalObject(newEntry.translationKey(), KColors.LIGHTGREEN, newEntry.key.key)
            }

            RivalCollectMode.MOBS -> {
                val copy = mobs.toMutableList()
                copy.removeAll(progress.filter { it.type == RivalCollectMode.MOBS }.map { enumOf<EntityType>(it.key) }.toSet())
                val newEntry = copy.random()
                RivalObject(newEntry.translationKey(), KColors.LIGHTBLUE, newEntry.name)
            }
        }
        progress.add(CollectProgress(data.enumKey, newMode))

        val locale = language()
        playSound(this, Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.5f)
        if (oldKey != null) {
            onlinePlayers.forEach {
                if (it != player) it.sendMessage(prefix + locale.msg("event.rivalCollect.itemFound", listOf(name, "<lang:$oldKey>")))
            }
        }
        sendMessage(prefix + locale.msg("event.rivalCollect.newItem", listOf("<lang:${data.translationKey}>")))

        // Apply new data
        val playerData = playerData.getOrPut(uniqueId) { RivalPlayerData(BossBar.bossBar(cmp("Loading...", cError), 1f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS), newMode) }
        playerData.currentType = newMode
        playerData.bossBar.name(cmpTranslatableVanilla(data.translationKey, data.color, true))
        player?.showBossBar(playerData.bossBar)
    }

    private data class CollectProgress(
        val key: String,
        val type: RivalCollectMode
    )

    private data class RivalPlayerData(
        var bossBar: BossBar,
        var currentType: RivalCollectMode
    )

    private data class RivalObject(
        val translationKey: String,
        val color: TextColor,
        val enumKey: String
    )
}