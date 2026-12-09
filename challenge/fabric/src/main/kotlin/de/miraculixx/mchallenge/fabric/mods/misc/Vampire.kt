package de.miraculixx.mchallenge.fabric.mods.misc

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.playing
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.DisplayContent
import de.miraculixx.mchallenge.fabric.display.Urgency
import de.miraculixx.mchallenge.fabric.utils.ItemData
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mcommons.text.*
import de.miraculixx.mutils.fabric.event.*
import net.minecraft.core.component.DataComponents
import net.minecraft.nbt.CompoundTag
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.util.Prediction
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.alchemy.PotionContents
import java.util.*

/** Light drains blood, killing mobs fills it. Health does not come back by itself. Killing while sneaking gives a blood pack that heals */
class Vampire(ctx: ChallengeContext) : FabricChallenge(ctx) {
    private val start = ctx.int("startBlood").toDouble()
    private val max = ctx.int("maxBlood").toDouble()
    private val healthToBlood = ctx.double("healthToBlood")
    private val drain = ctx.double("bloodLoose")
    private val blood = HashMap<UUID, Double>()
    private val display = ctx.display("blood", "ghast_tear")

    init {
        ctx.task(20, 20) {
            ctx.playing.forEach { player ->
                val amplifier = (light(player) / 15.0).coerceAtLeast(0.1)
                val left = (blood(player) - drain * amplifier).coerceAtLeast(0.0)
                blood[player.uuid] = left
                if (left <= 0) ctx.kill(player, "vampire")
            }
            update()
        }
        ctx.listen<EntityHealEvent> { if ((it.entity as? ServerPlayer)?.playing == true) it.cancelled = true }
        ctx.listen<EntityDiedEvent> { event ->
            val player = event.source.entity as? ServerPlayer ?: return@listen
            if (!player.playing || event.entity == player) return@listen
            val reward = (event.entity.getAttributeBaseValue(Attributes.MAX_HEALTH) * healthToBlood).toInt()
            if (reward <= 0) return@listen
            if (player.isShiftKeyDown) {
                val pack = pack(player, reward / 2)
                if (!player.inventory.add(pack)) player.drop(pack, false, Prediction.SERVER_ONLY)
                display.cue(player, Cue.GAIN, null, SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH)
            } else gain(player, reward.toDouble())
        }
        ctx.listen<PlayerConsumeEvent> { event ->
            val content = ItemData.get(event.item, KEY)?.getIntOr("health", 0) ?: return@listen
            val player = event.player
            val missing = player.maxHealth - player.health
            player.health = (player.health + content).coerceAtMost(player.maxHealth)
            player.playSound(SoundEvents.SHEEP_SHEAR, 1f, 0.8f)
            if (content > missing) gain(player, content - missing.toDouble())
        }
        ctx.listen<PlayerRespawnEvent>(whilePaused = true) { if (blood(it.player) <= 0) blood[it.player.uuid] = start }
        ctx.listen<PlayerJoinEvent>(whilePaused = true) { display.show(it.player) }
        display.updateEach { player ->
            if (!player.playing) return@updateEach null
            val amount = blood(player)
            val share = (amount / max).toFloat()
            val light = light(player)
            val sky = if (light <= 3) "☽" else if (light <= 10) "☁" else "☼"
            val tone = if (share <= 0.1f) Urgency.CRITICAL else if (share <= 0.25f) Urgency.WARN else Urgency.CALM
            val icon = if (light <= 3) "black_candle" else if (light <= 10) "candle" else "sunflower"
            DisplayContent(cmp("${amount.toInt()}", cError) + cmp("/${max.toInt()} ◆ $sky"), share, icon = icon, tone = tone)
        }
    }

    override fun start(): Boolean {
        update()
        return true
    }

    private fun update() = ctx.players.forEach { display.show(it) }
    private fun blood(player: ServerPlayer) = blood.getOrPut(player.uuid) { start }
    private fun light(player: ServerPlayer) = player.level().getMaxLocalRawBrightness(player.blockPosition())

    private fun gain(player: ServerPlayer, amount: Double) {
        blood[player.uuid] = (blood(player) + amount).coerceAtMost(max)
        display.cue(player, Cue.GAIN, "+${amount.toInt()}")
        display.show(player)
    }

    private fun pack(player: ServerPlayer, health: Int) = ItemStack(Items.POTION).apply {
        set(DataComponents.POTION_CONTENTS, PotionContents(Optional.empty(), Optional.of(0x920000), emptyList(), Optional.empty()))
        remove(DataComponents.USE_REMAINDER)
        set(DataComponents.CUSTOM_NAME, (cmp(player.locale.msgString("event.vampire.bloodPack"), cError, italic = false) + cmp(" (${health}hp)", italic = false)).native())
        ItemData.set(this, KEY, CompoundTag().apply { putInt("health", health) })
    }

    private companion object {
        const val KEY = "blood_pack"
    }
}
