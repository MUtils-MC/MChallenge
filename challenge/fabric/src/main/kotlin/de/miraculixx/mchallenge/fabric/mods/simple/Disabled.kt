package de.miraculixx.mchallenge.fabric.mods.simple

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mutils.fabric.event.*
import net.kyori.adventure.text.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.npc.villager.AbstractVillager
import net.minecraft.world.level.block.Blocks
import java.util.*

/** Chosen actions are blocked and can hurt. Crafting tables and traders do not even open. Players with the mod see the blocked actions top left */
class Disabled(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val damage = ctx.int("damage").toFloat()
    private val badge = ctx.badge("disabled", "barrier")
    private val lastCue = HashMap<UUID, Int>()
    private var ticks = 0

    init {
        val icons = ArrayList<String>()
        fun rule(key: String, icon: String, register: () -> Unit) {
            if (!ctx.bool(key)) return
            icons.add(icon)
            register()
        }
        rule("block.break", "iron_pickaxe") { ctx.listen<BlockBreakEvent> { it.block(it.player, "break") } }
        rule("block.place", "gravel") { ctx.listen<BlockPlaceEvent> { it.block(it.player, "place") } }
        rule("interact.craft", "crafting_table") {
            ctx.listen<PlayerUseBlockEvent> { if (it.player.level().getBlockState(it.hit.blockPos).`is`(Blocks.CRAFTING_TABLE)) it.block(it.player, "craft") }
        }
        rule("interact.trade", "emerald") { ctx.listen<PlayerUseEntityEvent> { if (it.entity is AbstractVillager) it.block(it.player, "trade") } }
        rule("misc.xp", "experience_bottle") { ctx.listen<PlayerPickupExperienceEvent> { it.block(it.player, "xp") } }
        rule("misc.items", "hopper") { ctx.listen<PlayerPickupItemEvent> { it.block(it.player, "item") } }
        if (icons.isNotEmpty()) badge.updateEach { DisplayContent(Component.empty(), 0f, icons = icons, crossed = true) }
        ctx.task(1, 1) { ticks++ }
    }

    private fun CancellableEvent.block(player: ServerPlayer, action: String) {
        cancelled = true
        if (damage <= 0) return
        ctx.hurt(player, damage, "disable.$action")
        // Picking up is tried every tick
        if (ticks - (lastCue[player.uuid] ?: Int.MIN_VALUE / 2) < 10) return
        lastCue[player.uuid] = ticks
        badge.cue(player, Cue.HURT, "-%.1f".format(Locale.ROOT, damage / 2))
    }
}
