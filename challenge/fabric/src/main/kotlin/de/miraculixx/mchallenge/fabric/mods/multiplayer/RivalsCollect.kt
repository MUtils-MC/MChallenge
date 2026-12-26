package de.miraculixx.mchallenge.fabric.mods.multiplayer

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.command.literal
import de.miraculixx.mchallenge.fabric.command.player
import de.miraculixx.mchallenge.fabric.command.run
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.utils.*
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mcommons.serializer.miniMessage
import de.miraculixx.mcommons.text.*
import de.miraculixx.mutils.fabric.AdminCheck
import de.miraculixx.mutils.fabric.event.*
import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.arguments.EntityArgument
import net.minecraft.commands.arguments.IntegerArgument
import net.minecraft.core.Holder
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.nbt.CompoundTag
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.biome.Biome
import java.util.*

/**
 * Every team gets its own next item, biome or mob. Who finds more wins. Jokers skip one and can not be dropped
 */
class RivalsCollect(ctx: ChallengeContext) : FabricChallenge(ctx) {
    override val deathsCount get() = false

    enum class Mode(val color: TextColor) { ITEMS(TextColor.color(0xFFFF80)), BIOMES(TextColor.color(0x80FF80)), MOBS(TextColor.color(0x80C0FF)) }
    private class Target(val mode: Mode, val key: String, val name: String, val icon: String?)

    private val modes = buildList {
        if (ctx.bool("mode.items")) add(Mode.ITEMS)
        if (ctx.bool("mode.biomes")) add(Mode.BIOMES)
        if (ctx.bool("mode.mobs")) add(Mode.MOBS)
    }
    private val jokers = ctx.int("joker")
    private val announce = ctx.bool("announce")
    private val biomes by lazy { ctx.server.registryAccess().lookupOrThrow(Registries.BIOME).listElements().toList().filter { it.key().identifier().path != "the_void" } }
    private val progress = HashMap<String, MutableList<Target>>()
    private val enrolled = HashSet<UUID>()
    private val keptJokers = HashMap<UUID, Int>()
    private val display = ctx.display("target", "chest_minecart")
    private val targetItem = ctx.playerState("target", String.serializer().nullable, null)

    init {
        ctx.request("joker", Unit.serializer()) { player, _ ->
            val slot = (0 until player.inventory.containerSize).firstOrNull { isJoker(player.inventory.getItem(it)) } ?: return@request
            if (player.playing && useJoker(player)) player.inventory.getItem(slot).shrink(1)
            display.show(player)
        }
    }

    init {
        if (Mode.ITEMS in modes) ctx.listen<InventoryChangeEvent> { if (!it.item.isEmpty) check(it.player, Mode.ITEMS, ItemPools.id(it.item.item)) }
        if (Mode.BIOMES in modes) ctx.listen<PlayerMoveEvent> { event ->
            if (blockOf(event.from) == blockOf(event.to)) return@listen
            val biome = event.player.level().getBiome(event.player.blockPosition())
            check(event.player, Mode.BIOMES, biome.unwrapKey().get().identifier().toString())
        }
        if (Mode.MOBS in modes) ctx.listen<EntityDiedEvent> { event ->
            val killer = event.source.entity as? ServerPlayer ?: return@listen
            check(killer, Mode.MOBS, BuiltInRegistries.ENTITY_TYPE.getKey(event.entity.type).toString())
        }
        ctx.listen<PlayerUseItemEvent> { event ->
            val stack = event.player.getItemInHand(event.hand)
            if (!isJoker(stack)) return@listen
            event.cancelled = true
            if (useJoker(event.player)) stack.shrink(1)
            display.show(event.player)
        }
        ctx.listen<PlayerUseBlockEvent> { event ->
            val stack = event.player.getItemInHand(event.hand)
            if (!isJoker(stack)) return@listen
            event.cancelled = true
            if (useJoker(event.player)) stack.shrink(1)
            display.show(event.player)
        }
        // Dead players drop them as usual, they come back with the respawn
        ctx.listen<PlayerDropItemEvent>(whilePaused = true) { if (isJoker(it.item) && it.player.isAlive) it.cancelled = true }
        // The joker of players with the mod stays in its slot
        ctx.listen<InventoryClickEvent>(whilePaused = true) { event ->
            if (!CoreNetwork.hasMod(event.player)) return@listen
            val menu = event.player.containerMenu
            if (isJoker(menu.carried) || menu.slots.getOrNull(event.slot)?.item?.let { isJoker(it) } == true) event.cancelled = true
        }
        ctx.task(1, 1) { ctx.players.filter { CoreNetwork.hasMod(it) }.forEach { keepInSlot(it) } }
        ctx.listen<EntityDiedEvent>(whilePaused = true) { event ->
            val player = event.entity as? ServerPlayer ?: return@listen
            val dropped = player.level().getEntitiesOfClass(ItemEntity::class.java, player.boundingBox.inflate(4.0)) { isJoker(it.item) }
            if (dropped.isEmpty()) return@listen
            keptJokers.merge(player.uuid, dropped.sumOf { it.item.count }, Int::plus)
            dropped.forEach { it.discard() }
        }
        ctx.listen<PlayerRespawnEvent>(whilePaused = true) { event -> keptJokers.remove(event.player.uuid)?.let { give(event.player, it) } }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) {
            if (it.player.playing) enroll(it.player)
            display.show(it.player)
        }
        display.updateEach { player ->
            val target = progress[group(player.uuid)]?.lastOrNull() ?: return@updateEach null
            val left = if (jokers > 0) (jokersOf(player) / jokers.toFloat()).coerceAtMost(1f) else 1f
            DisplayContent(miniMessage.deserialize("<lang:${target.name}>").color(target.mode.color) + cmp(" (${score(group(player.uuid))})", NamedTextColor.GRAY), left, icon = target.icon)
        }
    }

    override fun start(): Boolean {
        if (modes.isEmpty()) {
            ctx.server.broadcast("event.rivalCollect.noMode")
            return false
        }
        ctx.playing.forEach { enroll(it) }
        update()
        return true
    }

    override fun unregister() {
        ctx.players.forEach { player ->
            player.play(SoundEvents.BEACON_POWER_SELECT)
            leaderboard().forEach { player.sendSystemMessage(it.native()) }
        }
    }

    override fun stop() = ctx.players.forEach { player ->
        val inventory = player.inventory
        for (i in 0 until inventory.containerSize) if (isJoker(inventory.getItem(i))) inventory.setItem(i, ItemStack.EMPTY)
    }

    private fun jokersOf(player: ServerPlayer): Int {
        val inventory = player.inventory
        return (0 until inventory.containerSize).sumOf { inventory.getItem(it).takeIf(::isJoker)?.count ?: 0 } +
            (player.containerMenu.carried.takeIf(::isJoker)?.count ?: 0) + (keptJokers[player.uuid] ?: 0)
    }

    /** Collects all jokers in [JOKER_SLOT], what was there takes the place of a joker */
    private fun keepInSlot(player: ServerPlayer) {
        val inventory = player.inventory
        var slot = inventory.getItem(JOKER_SLOT)
        for (i in (0 until Inventory.INVENTORY_SIZE) + Inventory.SLOT_OFFHAND) {
            val stack = inventory.getItem(i)
            if (i == JOKER_SLOT || !isJoker(stack)) continue
            if (isJoker(slot)) {
                slot.grow(stack.count)
                inventory.setItem(i, ItemStack.EMPTY)
            } else {
                inventory.setItem(i, slot)
                inventory.setItem(JOKER_SLOT, stack)
                slot = stack
            }
        }
    }

    private fun group(uuid: UUID) = ctx.session.teams.groupOf(uuid)
    private fun score(group: String) = (progress[group]?.size ?: 1) - 1
    private fun update() = ctx.players.forEach { display.show(it) }

    private fun enroll(player: ServerPlayer) {
        if (enrolled.add(player.uuid) && jokers > 0) give(player, jokers)
        val group = group(player.uuid)
        if (progress[group] == null) next(group, null, null)
        else targetItem[player] = progress[group]?.lastOrNull()?.takeIf { it.mode == Mode.ITEMS }?.key
    }

    private fun check(player: ServerPlayer, mode: Mode, key: String) {
        if (!player.playing) return
        val group = group(player.uuid)
        val current = progress[group]?.lastOrNull() ?: return
        if (current.mode == mode && current.key == key) next(group, player, current)
    }

    private fun useJoker(player: ServerPlayer): Boolean {
        val group = group(player.uuid)
        val current = progress[group]?.lastOrNull() ?: return false
        if (current.mode == Mode.ITEMS) BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.Identifier.parse(current.key)).ifPresent {
            val stack = ItemStack(it)
            if (!player.inventory.add(stack)) player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY)
        }
        next(group, player, current)
        return true
    }

    private fun next(group: String, finder: ServerPlayer?, found: Target?) {
        val list = progress.getOrPut(group) { ArrayList() }
        val done = list.map { it.key }.toSet()
        val target = modes.shuffled().firstNotNullOfOrNull { mode -> pick(mode, done) }
        if (target != null) list.add(target)
        if (announce && finder != null && found != null) ctx.players.filter { it != finder }.forEach {
            it.send(it.locale.msg("event.rivalCollect.itemFound", listOf(finder.plainTextName, "<lang:${found.name}>")))
        }
        ctx.players.filter { group(it.uuid) == group }.forEach { member ->
            member.play(SoundEvents.NOTE_BLOCK_PLING.value(), pitch = 1.5f)
            if (found != null) display.cue(member, Cue.GAIN, "+1")
            targetItem[member] = target?.takeIf { it.mode == Mode.ITEMS }?.key
            if (target != null) member.send(member.locale.msg("event.rivalCollect.newItem", listOf("<lang:${target.name}>")))
            display.show(member)
        }
    }

    private fun pick(mode: Mode, done: Set<String>): Target? = when (mode) {
        Mode.ITEMS -> ItemPools.survival.filter { ItemPools.id(it) !in done }.randomOrNull()?.let { Target(mode, ItemPools.id(it), it.descriptionId, ItemPools.id(it)) }
        Mode.BIOMES -> biomes.filter { it.key().identifier().toString() !in done }.randomOrNull()?.let { biome(it) }
        Mode.MOBS -> ItemPools.mobs.filter { BuiltInRegistries.ENTITY_TYPE.getKey(it).toString() !in done }.randomOrNull()
            ?.let { Target(mode, BuiltInRegistries.ENTITY_TYPE.getKey(it).toString(), it.descriptionId, ItemPools.eggOf(it)) }
    }

    private fun biome(holder: Holder.Reference<Biome>): Target {
        val id = holder.key().identifier()
        return Target(Mode.BIOMES, id.toString(), "biome.${id.namespace}.${id.path}", AreaIcons.biome(holder))
    }

    private fun leaderboard(): List<Component> = buildList {
        add(miniMessage.deserialize("<blue><st>          </st>[ Leaderboard ]<st>          "))
        progress.keys.sortedByDescending { score(it) }.forEachIndexed { index, group ->
            val rank = when (index) {
                0 -> cmp("①", cError, bold = true)
                1 -> cmp("②", NamedTextColor.GOLD, bold = true)
                2 -> cmp("③", NamedTextColor.YELLOW, bold = true)
                else -> cmp("${index + 1}", NamedTextColor.GRAY)
            }
            add(rank + cmp(" - ") + miniMessage.deserialize(ctx.session.teams.tagOf(group)) + cmp(" (${score(group)})", NamedTextColor.WHITE))
        }
    }

    private fun give(player: ServerPlayer, amount: Int) {
        val stack = joker(amount)
        if (!player.inventory.add(stack)) player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY)
        display.show(player)
    }

    private fun sendScore(source: CommandSourceStack, target: UUID) {
        val group = group(target)
        source.send(source.locale.msg("event.rivalCollect.score", listOf(ctx.session.teams.tagOf(group), score(group).toString())))
    }

    companion object {
        private const val KEY = "joker"
        /** First slot of the top row of the inventory */
        const val JOKER_SLOT = 9

        fun isJoker(stack: ItemStack) = !stack.isEmpty && ItemData.get(stack, KEY) != null

        fun joker(amount: Int) = ItemStack(Items.NETHER_STAR, amount).apply {
            set(DataComponents.CUSTOM_NAME, cmp("Joker", cError, bold = true, italic = false).native())
            ItemData.set(this, KEY, CompoundTag())
        }

        private fun blockOf(vec: net.minecraft.world.phys.Vec3) = net.minecraft.core.BlockPos.containing(vec)

        internal fun registerCommands() = CommandRegistrationCallback.EVENT.register { dispatcher, _, _ ->
            fun instance(session: de.miraculixx.mchallenge.fabric.challenge.ChallengeSession) = session.instance(Challenges.RIVALS_COLLECT) as? RivalsCollect
            dispatcher.register(literal("rivalscollect") {
                then(literal("joker", true) {
                    then(Commands.argument("amount", IntegerArgument.integer(1, 64)).run { session ->
                        instance(session)?.give(player(), IntegerArgument.getInteger(this, "amount")) ?: notRunning()
                    }.then(Commands.argument("players", EntityArgument.players()).run { session ->
                        val amount = IntegerArgument.getInteger(this, "amount")
                        val targets = EntityArgument.getPlayers(this, "players")
                        val challenge = instance(session) ?: return@run notRunning()
                        targets.forEach { challenge.give(it, amount) }
                        source.send("event.rivalCollect.jokerGiven", "$amount", "${targets.size}")
                    }))
                })
                then(literal("score") {
                    run { session -> instance(session)?.sendScore(source, player().uuid) ?: notRunning() }
                    then(Commands.argument("player", EntityArgument.player()).requires(Commands.hasPermission(AdminCheck)).run { session ->
                        instance(session)?.sendScore(source, EntityArgument.getPlayer(this, "player").uuid) ?: notRunning()
                    })
                })
                then(literal("leaderboard", true) {
                    run { session -> instance(session)?.leaderboard()?.forEach { source.sendSystemMessage(it.native()) } ?: notRunning() }
                })
            })
        }

        private fun de.miraculixx.mchallenge.fabric.command.Ctx.notRunning() = source.send("event.rivalCollect.notRunning")
    }
}
