package de.miraculixx.mchallenge.fabric.mods.multiplayer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.display.Urgency
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mchallenge.modules.mods.multiplayer.noSameItems.NoSameItemEnum
import de.miraculixx.mcommons.text.*
import de.miraculixx.mutils.fabric.event.*
import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.item.Item
import java.util.*

/**
 * Collecting an item that another player collected first costs a life. Dying gives back the lives others lost to your items
 */
class NoSameItem(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val modifierId = Identifier.fromNamespaceAndPath("mchallenge", "no_same_item")
    private val info = NoSameItemEnum.valueOf(ctx.enum("info"))
    private val max = ctx.int("lives")
    private val sync = ctx.bool("sync")
    private val collections = HashMap<UUID, MutableSet<Item>>()
    private val order = HashMap<Item, MutableList<UUID>>()
    private val lives = HashMap<UUID, Int>()
    private val taken = ctx.playerState("taken", ListSerializer(String.serializer()), emptyList())
    private val livesState = ctx.playerState("lives", Int.serializer(), max)
    private val collected = ctx.event("collected", Collected.serializer())
    private val display = ctx.display("lives", "wither_rose")

    /** @param by who had the item first, null for a new item */
    @Serializable
    data class Collected(val item: String, val by: String? = null)

    init {
        ctx.listen<InventoryChangeEvent> { if (it.player.playing && !it.item.isEmpty) collect(it.player, it.item.item) }
        ctx.listen<EntityDiedEvent> { (it.entity as? ServerPlayer)?.let { player -> died(player) } }
        // 0 hides the hearts, like the display
        ctx.globalState("max", Int.serializer(), if (info == NoSameItemEnum.NOTHING) 0 else max)
        ctx.listen<PlayerRespawnEvent>(whilePaused = true) {
            if (lives(it.player) <= 0) setLives(it.player.uuid, max)
            apply(it.player)
        }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) {
            apply(it.player)
            updateTaken(it.player)
            display.show(it.player)
        }
        // Players with the mod see their lives as hearts instead
        if (info != NoSameItemEnum.NOTHING) display.updateEach { player ->
            if (!player.playing || CoreNetwork.hasMod(player)) return@updateEach null
            val left = lives(player).coerceAtLeast(0)
            val text = cmp("❤".repeat(left), NamedTextColor.DARK_RED) + cmp("❤".repeat((max - left).coerceAtLeast(0)), NamedTextColor.DARK_GRAY)
            DisplayContent(text, left / max.toFloat(), tone = if (left <= 1) Urgency.CRITICAL else Urgency.CALM)
        }
    }

    override fun start(): Boolean {
        ctx.players.forEach { apply(it) }
        update()
        return true
    }

    override fun stop() = ctx.players.forEach { it.getAttribute(Attributes.MAX_HEALTH)?.removeModifier(modifierId) }

    private fun lives(player: ServerPlayer) = lives.getOrPut(player.uuid) { max }

    private fun setLives(uuid: UUID, value: Int) {
        lives[uuid] = value
        ctx.server.playerList.getPlayer(uuid)?.let { livesState[it] = value }
    }
    private fun update() = ctx.players.forEach { display.show(it) }

    // Lives = HP: the health is as high as the lives
    private fun apply(player: ServerPlayer) {
        if (!sync) return
        val attribute = player.getAttribute(Attributes.MAX_HEALTH) ?: return
        attribute.removeModifier(modifierId)
        val hearts = lives(player).coerceAtLeast(1) * 2.0
        attribute.addTransientModifier(AttributeModifier(modifierId, hearts - attribute.value, AttributeModifier.Operation.ADD_VALUE))
        if (player.health > player.maxHealth) player.health = player.maxHealth
    }

    private fun collect(player: ServerPlayer, item: Item) {
        if (!collections.getOrPut(player.uuid) { HashSet() }.add(item)) return
        val first = order.getOrPut(item) { ArrayList() }
        val before = first.firstOrNull()
        first.add(player.uuid)
        if (before == null) {
            if (info == NoSameItemEnum.EVERYTHING) chat(player, item, null)
            ctx.players.forEach { updateTaken(it) }
            return
        }
        chat(player, item, ctx.session.teams.playerName(before) ?: "?")
        setLives(player.uuid, lives(player) - 1)
        updateTaken(player)
        if (lives(player) <= 0) return ctx.kill(player, "noSameItem")
        apply(player)
        display.cue(player, Cue.HURT, "-1")
        ctx.hurt(player, 0.01f, force = true)
        display.show(player)
    }

    // The first collector of an item gives one life back to the next one
    private fun died(player: ServerPlayer) {
        val items = collections.remove(player.uuid) ?: return
        items.forEach { item ->
            val list = order[item] ?: return@forEach
            if (list.firstOrNull() == player.uuid) list.getOrNull(1)?.let { next ->
                setLives(next, (lives[next] ?: max) + 1)
                ctx.server.playerList.getPlayer(next)?.let {
                    apply(it)
                    display.cue(it, Cue.GAIN, "+1")
                }
            }
            list.remove(player.uuid)
        }
        ctx.players.forEach { updateTaken(it) }
        update()
    }

    // Without the prefix. Players with the mod build the line themselves, with the sprite of the item
    private fun chat(player: ServerPlayer, item: Item, by: String?) {
        if (CoreNetwork.hasMod(player)) return collected.send(player, Collected(ItemPools.id(item), by))
        val line = if (by == null) cmp("+ ", cSuccess) + Component.translatable(item.descriptionId, cBase)
        else cmp("+ ", cError) + Component.translatable(item.descriptionId, cError) + cmp(" ") + player.locale.msg("event.noSameItem.collectedBy", listOf(by))
        player.sendSystemMessage(line.native())
    }

    private fun updateTaken(player: ServerPlayer) {
        val own = collections[player.uuid].orEmpty()
        taken[player] = order.filter { (item, list) -> list.isNotEmpty() && item !in own }.keys.map { ItemPools.id(it) }.sorted()
    }
}
