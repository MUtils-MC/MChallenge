package de.miraculixx.mchallenge.fabric.client.mods.worldChanging

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.mods.worldChanging.BlockChoices
import de.miraculixx.mutils.fabric.client.render.HiddenBlocks
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.core.Holder
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.item.Item

/** Everything is hidden until the player has chosen. The choice screen comes back until then */
class LowVisionClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    val amount = ctx.state("amount", Int.serializer(), 1)
    private val chosen = ctx.state("chosen", ListSerializer(String.serializer()).nullable, null) { changed(it) }
    private val choose = ctx.request("choose", ListSerializer(String.serializer()))
    private var opened = false

    /** Kept when the screen closes before confirming */
    val selected = LinkedHashSet<Item>()
    val paused get() = ctx.paused
    val done get() = chosen.value != null

    override fun start() = HiddenBlocks.set(ctx.id, BlockChoices.hiddenFor(chosen.value.orEmpty()))

    override fun stop() {
        HiddenBlocks.remove(ctx.id)
        closeScreen()
    }

    override fun tick() {
        val mc = Minecraft.getInstance()
        if (done || mc.gui.screen() != null || mc.player == null) return
        if (!opened) mc.soundManager.play(SimpleSoundInstance.forUI(Holder.direct(SoundEvents.ENDER_CHEST_OPEN), 1f, 0.6f))
        opened = true
        mc.gui.setScreen(LowVisionScreen(this))
    }

    fun confirm() = choose(selected.map { BlockChoices.id(it) })

    private fun changed(items: List<String>?) {
        HiddenBlocks.set(ctx.id, BlockChoices.hiddenFor(items.orEmpty()))
        if (items == null) return
        closeScreen()
        Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(Holder.direct(SoundEvents.PLAYER_LEVELUP), 1f, 0.6f))
    }

    private fun closeScreen() {
        val mc = Minecraft.getInstance()
        if (mc.gui.screen() is LowVisionScreen) mc.gui.setScreen(null)
    }
}
