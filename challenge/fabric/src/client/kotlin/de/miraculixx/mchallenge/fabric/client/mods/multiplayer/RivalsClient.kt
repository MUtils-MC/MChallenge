package de.miraculixx.mchallenge.fabric.client.mods.multiplayer

import com.mojang.blaze3d.platform.InputConstants
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.client.display.hudId
import de.miraculixx.mchallenge.fabric.mods.multiplayer.RivalsCollect
import kotlinx.serialization.builtins.serializer
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.minecraft.client.AttackIndicatorStatus
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.resources.Identifier
import net.minecraft.world.entity.HumanoidArm
import net.minecraft.world.level.GameType

/** The item to find has a green mark. The joker slot of the inventory is shown next to the hotbar like the offhand, an own key uses a joker */
class RivalsClient(ctx: ClientChallengeContext) : TargetItemClient(ctx) {
    private val useJoker = ctx.request("joker", Unit.serializer())

    override fun start() {
        super.start()
        active = this
        while (key.consumeClick()) Unit
    }

    override fun stop() {
        super.stop()
        if (active === this) active = null
    }

    override fun tick() {
        while (key.consumeClick()) if (joker() != null) useJoker(Unit)
    }

    private fun joker() = Minecraft.getInstance().player?.inventory?.getItem(RivalsCollect.JOKER_SLOT)?.takeIf { RivalsCollect.isJoker(it) }

    // On the other side than the offhand, further out when the attack indicator of the hotbar is there
    private fun render(graphics: GuiGraphicsExtractor) {
        val mc = Minecraft.getInstance()
        val player = mc.player ?: return
        if (mc.gameMode?.playerMode == GameType.SPECTATOR) return
        val stack = joker() ?: return
        val shift = if (mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR) 24 else 0
        val center = graphics.guiWidth() / 2
        val right = player.mainArm == HumanoidArm.RIGHT
        val x = if (right) center + 91 + shift else center - 91 - 29 - shift
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, if (right) SLOT_RIGHT else SLOT_LEFT, x, graphics.guiHeight() - 23, 29, 24)
        val itemX = if (right) x + 10 else x + 3
        graphics.item(stack, itemX, graphics.guiHeight() - 19)
        graphics.itemDecorations(mc.font, stack, itemX, graphics.guiHeight() - 19)
    }

    companion object {
        private val SLOT_LEFT = Identifier.withDefaultNamespace("hud/hotbar_offhand_left")
        private val SLOT_RIGHT = Identifier.withDefaultNamespace("hud/hotbar_offhand_right")
        private var active: RivalsClient? = null
        lateinit var key: KeyMapping
            private set

        fun register() {
            val category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("mchallenge", "main"))
            key = KeyMappingHelper.registerKeyMapping(KeyMapping("key.mchallenge.joker", InputConstants.KEY_J, category))
            HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, hudId("rivals_joker")) { graphics, _ -> active?.render(graphics) }
        }
    }
}
