package de.miraculixx.mchallenge.fabric.client.mods.multiplayer

import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.client.display.*
import de.miraculixx.mchallenge.fabric.client.itemOf
import de.miraculixx.mchallenge.fabric.client.tr
import de.miraculixx.mchallenge.fabric.mods.multiplayer.NoSameItem
import de.miraculixx.mchallenge.fabric.utils.ItemPools
import de.miraculixx.mutils.fabric.client.render.ItemMarks
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.item.ItemStackRenderState
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.objects.AtlasSprite
import net.minecraft.resources.Identifier
import net.minecraft.util.Mth
import net.minecraft.util.RandomSource
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.item.ItemStack
import kotlin.math.max
import kotlin.math.min

/**
 * Items that another player collected first have a red mark. The lives are a row of hearts above the health and armor of the game,
 * hearts that change blink. Chat lines show the sprite of the item
 */
class NoSameItemClient(ctx: ClientChallengeContext) : ItemMarkClient(ctx) {
    private val taken = ctx.state("taken", ListSerializer(String.serializer()), emptyList())
    private val max = ctx.state("max", Int.serializer(), 0)
    private val lives = ctx.state("lives", Int.serializer(), 0) { changed(it) }
    private var cache = emptyList<String>() to emptySet<String>()
    private var shown = lives.value
    private var changedFrom = shown
    private var changedAt = 0L

    init {
        ctx.event("collected", NoSameItem.Collected.serializer()) { chat(it) }
    }

    override fun mark(stack: ItemStack): ItemMarks.Mark? {
        if (cache.first !== taken.value) cache = taken.value to taken.value.toSet()
        return if (ItemPools.id(stack.item) in cache.second) ItemMarks.Mark(HudColors.RED) else null
    }

    override fun start() {
        super.start()
        active = this
    }

    override fun stop() {
        super.stop()
        if (active === this) active = null
    }

    private fun changed(value: Int) {
        changedFrom = shown
        changedAt = now()
        shown = value
    }

    private fun render(graphics: GuiGraphicsExtractor) {
        val mc = Minecraft.getInstance()
        val player = mc.player ?: return
        if (max.value <= 0 || mc.gameMode?.canHurtPlayer() != true) return
        // Same rows as the hearts of the game, so this row is right above them and the armor
        val maxHealth = max(player.getAttributeValue(Attributes.MAX_HEALTH).toFloat(), player.health)
        val rows = Mth.ceil((maxHealth + Mth.ceil(player.absorptionAmount)) / 2f / 10f)
        val rowHeight = max(10 - (rows - 2), 3)
        val y = graphics.guiHeight() - 39 - (rows - 1) * rowHeight - 10 - if (player.armorValue > 0) 10 else 0
        val x = graphics.guiWidth() / 2 - 91
        val since = now() - changedAt
        val blinking = since < BLINK
        val on = since / (FRAME * 3) % 2 == 0L
        val color = if (ctx.paused) argb(HudColors.TEXT_PAUSED) else -1
        for (i in 0 until max.value) {
            val changing = blinking && i in min(changedFrom, shown) until max(changedFrom, shown)
            val full = if (changing) on else i < shown
            graphics.sprite(if (full) "hud/life_full" else "hud/life_empty", x + i * 8, y, 9, 9, color)
        }
    }

    private fun chat(data: NoSameItem.Collected) {
        val item = itemOf(data.item)
        val by = data.by
        val line = Component.literal("+ ").withStyle(if (by == null) ChatFormatting.GREEN else ChatFormatting.RED)
        sprite(item)?.let { line.append(Component.`object`(it).withStyle(ChatFormatting.WHITE)).append(" ") }
        line.append(Component.translatable(item.item.descriptionId).withStyle(if (by == null) ChatFormatting.GRAY else ChatFormatting.RED))
        if (by != null) line.append(" ").append(tr("event.noSameItem.collectedBy", by))
        Minecraft.getInstance().gui.chatListener().handleSystemMessage(line, false)
    }

    companion object {
        private const val BLINK = 1000L
        private var active: NoSameItemClient? = null

        fun register() = HudElementRegistry.attachElementAfter(VanillaHudElements.ARMOR_BAR, hudId("no_same_item_lives")) { graphics, _ ->
            active?.render(graphics)
        }

        /** The texture the game uses for particles of the item, it shows the item well in one sprite */
        private fun sprite(item: ItemStack): AtlasSprite? {
            val state = ItemStackRenderState()
            val mc = Minecraft.getInstance()
            mc.itemModelResolver.updateForTopItem(state, item, ItemDisplayContext.GUI, mc.level, null, 0)
            val sprite = state.pickParticleMaterial(RandomSource.create())?.sprite() ?: return null
            val atlas = sprite.atlasLocation()
            val atlasId = Identifier.fromNamespaceAndPath(atlas.namespace, atlas.path.removePrefix("textures/atlas/").removeSuffix(".png"))
            return AtlasSprite(atlasId, sprite.contents().name())
        }
    }
}
