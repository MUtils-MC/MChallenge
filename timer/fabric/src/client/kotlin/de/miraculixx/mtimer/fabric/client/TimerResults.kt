package de.miraculixx.mtimer.fabric.client

import de.miraculixx.mtimer.fabric.TimerChannels
import de.miraculixx.mtimer.fabric.TimerResult
import de.miraculixx.mutils.fabric.client.ClientNetwork
import de.miraculixx.mutils.fabric.client.ui.uiId
import de.miraculixx.mutils.fabric.client.ui.uiSprite
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.GuiPipeline
import net.minecraft.client.gui.components.PlayerFaceExtractor
import net.minecraft.client.resources.DefaultPlayerSkin
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.core.Holder
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.data.AtlasIds
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.contents.objects.AtlasSprite
import net.minecraft.resources.Identifier
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.util.Util
import net.minecraft.world.entity.player.PlayerSkin
import net.minecraft.world.item.ItemStack
import java.util.*
import kotlin.math.max

/**
 * The end of the global timer for players with the mod: a card above the crosshair and a chat message with sprites.
 * The card waits until no screen is open, so the player who died sees it after the death screen
 */
object TimerResults {
    var result: TimerResult? = null
        private set
    /** When the card appeared, 0 while it waits for the screen to close */
    var shownAt = 0L
        private set

    val showing get() = result != null && shownAt != 0L

    fun register() {
        ClientNetwork.receive(TimerChannels.RESULT) { receive(it) }
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ -> result = null }
        ClientTickEvents.END_CLIENT_TICK.register { tick(it) }
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, uiId("mtimer_result")) { graphics -> render(graphics) }
    }

    private fun receive(new: TimerResult) {
        result = new
        shownAt = 0L
        Minecraft.getInstance().gui.chatListener().handleSystemMessage(chat(new), false)
    }

    private fun tick(mc: Minecraft) {
        val result = result ?: return
        if (shownAt == 0L) {
            if (mc.gui.screen() != null || mc.player?.isDeadOrDying != false) return
            shownAt = Util.getMillis()
            if (result.success) play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 0.7f)
            else {
                play(Holder.direct(SoundEvents.BEACON_DEACTIVATE), 0.8f, 1f)
                play(SoundEvents.NOTE_BLOCK_BASS, 0.5f, 0.8f)
            }
        } else if (Util.getMillis() - shownAt > SHOW) this.result = null
    }

    private fun play(sound: Holder<SoundEvent>, pitch: Float, volume: Float) =
        Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(sound, pitch, volume))

    private fun chat(result: TimerResult): Component {
        val message = Component.empty().append(divider())
        val title = Component.literal(" ").append(trPlain(if (result.success) "event.endSuccess" else "event.gameOver"))
            .withStyle(if (result.success) ChatFormatting.GREEN else ChatFormatting.RED)
        message.append("\n").append(sprite(if (result.success) "trophy" else "skull")).append(title)
            .append(Component.literal(" ≫ ").withStyle(ChatFormatting.DARK_GRAY)).append(Component.literal(result.subject).withStyle(ChatFormatting.WHITE))
        result.death?.let { death ->
            val back = Component.literal(trPlain("event.backPrompt")).withColor(LINK).withStyle {
                it.withClickEvent(ClickEvent.RunCommand(death.command.removePrefix("/"))).withHoverEvent(HoverEvent.ShowText(Component.literal(death.command)))
            }
            message.append(line("pin", label("event.location"), "${death.x} ${death.y} ${death.z}")
                .withStyle { it.withHoverEvent(HoverEvent.ShowText(Component.literal("${trPlain("event.world")}: ${death.world}"))) })
                .append(Component.literal("  ")).append(sprite("back")).append(" ").append(back)
        }
        result.seed?.let { seed ->
            message.append(line("seed", "Seed", seed).withStyle {
                it.withClickEvent(ClickEvent.CopyToClipboard(seed)).withHoverEvent(HoverEvent.ShowText(tr("event.clickToCopy", seed)))
            })
        }
        message.append(line("clock", label("event.playtime"), result.time))
        return message.append("\n").append(divider())
    }

    private fun line(icon: String, label: String, value: String): MutableComponent = Component.literal("\n ").append(sprite(icon))
        .append(Component.literal(" $label: ").withColor(LABEL and 0xFFFFFF)).append(Component.literal(value).withColor(TEXT and 0xFFFFFF))

    /** Labels like `Play Time: ` without the colon, the card and the chat add their own */
    private fun label(key: String) = trPlain(key).trim().removeSuffix(":")

    /** Sprites in chat are always 8x8, the game draws them like a letter. [fallback] is for the log and the narrator */
    private fun sprite(name: String, fallback: String = ""): MutableComponent = Component.`object`(AtlasSprite(AtlasIds.GUI, id(name)), Component.literal(fallback))
        .withStyle { it.withColor(ChatFormatting.WHITE).withoutShadow() }

    private fun divider(): MutableComponent =
        Component.empty().append(sprite("cap", "=")).apply { repeat(DIVIDER) { append(sprite("divider", "-")) } }.append(sprite("cap", "="))

    private fun render(graphics: GuiGraphicsExtractor) {
        val result = result?.takeIf { shownAt != 0L } ?: return
        val mc = Minecraft.getInstance()
        val font = mc.font
        val age = Util.getMillis() - shownAt
        val calmMotion = mc.options.screenEffectScale().get() == 0.0
        val calmFlashes = mc.options.hideLightningFlash().get()

        val title = trPlain(if (result.success) "event.endSuccess" else "event.gameOver")
        val lines = buildList {
            result.death?.let { add(Triple("pin", label("event.location"), "${it.x} ${it.y} ${it.z}")) }
            result.seed?.let { add(Triple("seed", "Seed", it)) }
            add(Triple("clock", label("event.playtime"), result.time))
        }
        val content = max(SOCKET + 5 + max(font.width(title), font.width(result.subject)), lines.maxOf { 11 + font.width(it.second) + 10 + font.width(it.third) })
        val width = max(MIN_WIDTH, content + 2 * PAD) / 2 * 2
        val height = PAD + SOCKET + 2 + 8 + 1 + lines.size * LINE + PAD - 1
        val frame = (age / FRAME).toInt()
        val leave = ((age - (SHOW - LEAVE.size * FRAME)) / FRAME).toInt()
        val offset = when {
            calmMotion -> 0
            leave >= 0 -> -LEAVE[leave.coerceAtMost(LEAVE.size - 1)]
            else -> POP.getOrElse(frame) { 0 }
        }
        val x = graphics.guiWidth() / 2 - width / 2
        val y = max(4, graphics.guiHeight() / 2 - 20 - height) + offset

        graphics.uiSprite(if (result.success) "plate/success" else "plate/critical", x, y, width, height)
        graphics.uiSprite("plate/socket", x + PAD, y + PAD, SOCKET, SOCKET)
        icon(graphics, result, x + PAD + 2, y + PAD + 2)
        val textX = x + PAD + SOCKET + 5
        graphics.text(font, Component.literal(title), textX, y + PAD + 1, if (result.success) SUCCESS else DANGER, true)
        graphics.text(font, Component.literal(result.subject), textX, y + PAD + 11, TEXT, true)

        val dividerY = y + PAD + SOCKET + 2
        val tiles = (width - 2 * PAD) / 8
        val dividerX = x + (width - tiles * 8) / 2
        repeat(tiles) { graphics.blitSprite(GuiPipeline.TEXTURED, id(if (it == 0 || it == tiles - 1) "cap" else "divider"), dividerX + it * 8, dividerY, 8, 8) }

        lines.forEachIndexed { i, (icon, label, value) ->
            val lineY = dividerY + 9 + i * LINE
            graphics.blitSprite(GuiPipeline.TEXTURED, id(icon), x + PAD, lineY, 8, 8)
            graphics.text(font, Component.literal(label), x + PAD + 11, lineY, LABEL, true)
            graphics.text(font, Component.literal(value), x + width - PAD - font.width(value), lineY, TEXT, true)
        }

        // White first, then the color of the result, then gone
        if (age < FLASH) {
            val strength = (1 - age / FLASH.toFloat()) * if (calmFlashes) 0.25f else 0.7f
            val color = if (age < FRAME * 2) 0xFFFFFF else if (result.success) SUCCESS and 0xFFFFFF else DANGER and 0xFFFFFF
            graphics.uiSprite("plate/flash", x, y, width, height, ((strength * 255).toInt() shl 24) or color)
        }
    }

    private fun icon(graphics: GuiGraphicsExtractor, result: TimerResult, x: Int, y: Int) {
        val face = result.face?.let { runCatching { UUID.fromString(it) }.getOrNull() }
        if (face != null) return PlayerFaceExtractor.extractRenderState(graphics, skin(face), x, y, 16)
        val item = result.item?.let { Identifier.tryParse(it) }?.let { BuiltInRegistries.ITEM.getValue(it) } ?: return
        graphics.item(ItemStack(item), x, y)
    }

    private fun skin(uuid: UUID): PlayerSkin = Minecraft.getInstance().connection?.getPlayerInfo(uuid)?.skin ?: DefaultPlayerSkin.get(uuid)

    private fun id(name: String) = Identifier.fromNamespaceAndPath("mtimer", "result/$name")

    private const val SHOW = 8000L
    private const val FRAME = 50L
    private const val FLASH = 300L
    private const val PAD = 6
    private const val SOCKET = 20
    private const val LINE = 10
    private const val MIN_WIDTH = 140
    private const val DIVIDER = 18
    private val POP = intArrayOf(-12, -6, 1, 3, 2, 1)
    private val LEAVE = intArrayOf(1, 3, 6, 10, 15)
    private const val TEXT = 0xFFF4EFFA.toInt()
    private const val LABEL = 0xFFA79BBF.toInt()
    private const val LINK = 0x9AD8FF
    private const val SUCCESS = 0xFF9AF0B8.toInt()
    private const val DANGER = 0xFFFF8A8F.toInt()
}
