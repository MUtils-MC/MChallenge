package de.miraculixx.mutils.fabric.client.ui

import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.serialization.Serializable
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Style
import net.minecraft.resources.Identifier
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Sprites shared by all MUtils mods, packed by fabric-core from `data/assets/sprites` */
fun uiId(path: String): Identifier = Identifier.fromNamespaceAndPath("mutils", path)

fun GuiGraphicsExtractor.uiSprite(path: String, x: Int, y: Int, width: Int, height: Int, color: Int = -1) =
    blitSprite(RenderPipelines.GUI_TEXTURED, uiId(path), x, y, width, height, color)

class Sprite(val id: Identifier, val width: Int = 0, val height: Int = 0)

class MenuColors(
    val label: Int, val labelShadow: Boolean, val text: Int, val textOff: Int, val header: Int, val count: Int, val arrow: Int,
    val name: Int, val desc: Int, val argument: Int, val cardShadow: Boolean, val separator: Int,
    val selected: Int, val premium: Int, val start: Int, val stop: Int, val pause: Int, val star: Int, val starEmpty: Int, val locked: Int,
    val tagText: Int, val tags: Map<String, Int>
)

class MenuIcons(val star: Sprite, val starEmpty: Sprite, val play: Sprite, val pause: Sprite, val stop: Sprite, val clock: Sprite, val gem: Sprite,
                val down: Sprite, val right: Sprite, val back: Sprite, val search: Sprite, val gear: Sprite)

/** Every sprite and color of the menus. Widgets only use these, so another theme swaps the look without code changes */
class MenuTheme(
    val id: String,
    val panel: Sprite, val inset: Sprite, val card: Sprite, val cardHover: Sprite,
    val cardFeatured: Sprite, val cardFeaturedHover: Sprite, val cardOn: Sprite, val check: Sprite, val slot: Sprite,
    val radio: Sprite, val radioHover: Sprite, val radioOn: Sprite, val divider: Sprite, val tag: Sprite,
    val button: Sprite, val buttonHover: Sprite, val buttonOff: Sprite, val field: Sprite, val fieldFocus: Sprite,
    val slider: Sprite, val sliderFocus: Sprite, val handle: Sprite, val handleHover: Sprite,
    val scroller: Sprite, val scrollerOff: Sprite,
    val padlock: Sprite, val linkRing: Sprite, val linkBar: Sprite,
    val tooltip: Identifier?,
    val icons: MenuIcons,
    val colors: MenuColors,
)

object MenuThemes {
    private fun game(path: String, w: Int = 0, h: Int = 0) = Sprite(Identifier.withDefaultNamespace(path), w, h)
    private fun own(path: String, w: Int = 0, h: Int = 0) = Sprite(uiId("menu/$path"), w, h)
    private fun dark(path: String, w: Int = 0, h: Int = 0) = own("dark/$path", w, h)

    // White with an outline, tinted in code, so every theme can use them
    private val icons = MenuIcons(
        star = own("icon/star", 9, 9), starEmpty = own("icon/star_empty", 9, 9), play = own("icon/play", 7, 9), pause = own("icon/pause", 7, 9),
        stop = own("icon/stop", 7, 7), clock = own("icon/clock", 9, 9), gem = own("icon/gem", 9, 8), down = own("icon/down", 9, 6),
        right = own("icon/right", 6, 8), back = own("icon/back", 6, 8), search = game("icon/search", 12, 12), gear = own("icon/gear", 9, 9)
    )

    val VANILLA = MenuTheme(
        id = "vanilla",
        panel = own("panel"), inset = own("inset"), card = own("card"), cardHover = own("card_highlighted"),
        cardFeatured = own("card_featured"), cardFeaturedHover = own("card_featured_highlighted"), cardOn = own("card_on"),
        check = own("check", 9, 9), slot = game("container/slot", 18, 18),
        radio = own("radio", 9, 9), radioHover = own("radio_highlighted", 9, 9), radioOn = own("radio_on", 9, 9), divider = own("divider"), tag = own("tag"),
        button = game("widget/button"), buttonHover = game("widget/button_highlighted"), buttonOff = game("widget/button_disabled"),
        field = game("widget/text_field"), fieldFocus = game("widget/text_field_highlighted"),
        slider = game("widget/slider"), sliderFocus = game("widget/slider_highlighted"),
        handle = game("widget/slider_handle", 8), handleHover = game("widget/slider_handle_highlighted", 8),
        scroller = game("container/creative_inventory/scroller", 12, 15), scrollerOff = game("container/creative_inventory/scroller_disabled", 12, 15),
        padlock = own("padlock", 13, 16), linkRing = own("link_ring", 7, 5), linkBar = own("link_bar", 5, 3),
        tooltip = null,
        icons = icons,
        colors = MenuColors(
            label = 0xFF404040.toInt(), labelShadow = false, text = -1, textOff = 0xFFA0A0A0.toInt(), header = -1, count = 0xFFC6C6C6.toInt(),
            arrow = 0xFFE0E0E0.toInt(), name = 0xFF404040.toInt(), desc = 0xFF3A3A3A.toInt(), argument = 0xFF1F5FA8.toInt(), cardShadow = false,
            separator = 0xFF555555.toInt(), selected = 0xFFFFFF55.toInt(), premium = 0xFFFFAA00.toInt(), start = 0xFF55FF55.toInt(),
            stop = 0xFFFF5555.toInt(), pause = 0xFFFFFF55.toInt(), star = 0xFFFFAA00.toInt(), starEmpty = 0xFF8B8B8B.toInt(),
            locked = 0x46FFAA00, tagText = 0xFF303030.toInt(),
            tags = mapOf(
                "FUN" to 0xFF9BE07F.toInt(), "MEDIUM" to 0xFFF0D070.toInt(), "HARD" to 0xFFF08A7A.toInt(),
                "RANDOMIZER" to 0xFFC8A8F0.toInt(), "FORCE" to 0xFF8CC0F0.toInt(), "MULTIPLAYER" to 0xFFF0B070.toInt(),
                "BETA" to 0xFFB8B8B8.toInt()
            )
        )
    )

    /** The plates and colors of the HUD (STYLE.md) */
    val DARK = MenuTheme(
        id = "dark",
        panel = Sprite(uiId("plate/normal")), inset = dark("inset"), card = dark("card"), cardHover = dark("card_highlighted"),
        cardFeatured = dark("card_featured"), cardFeaturedHover = dark("card_featured_highlighted"), cardOn = dark("card_on"),
        check = dark("check", 9, 9), slot = dark("slot", 18, 18),
        radio = dark("radio", 9, 9), radioHover = dark("radio_highlighted", 9, 9), radioOn = dark("radio_on", 9, 9), divider = dark("divider"), tag = own("tag"),
        button = dark("button"), buttonHover = dark("button_highlighted"), buttonOff = dark("button_disabled"),
        field = dark("field"), fieldFocus = dark("field_highlighted"),
        slider = dark("slider"), sliderFocus = dark("slider_highlighted"),
        handle = dark("slider_handle", 8), handleHover = dark("slider_handle_highlighted", 8),
        scroller = dark("scroller", 12, 15), scrollerOff = dark("scroller_disabled", 12, 15),
        padlock = own("padlock", 13, 16), linkRing = own("link_ring", 7, 5), linkBar = own("link_bar", 5, 3),
        tooltip = uiId("dark"),
        icons = icons,
        colors = MenuColors(
            label = 0xFFF4EFFA.toInt(), labelShadow = true, text = 0xFFF4EFFA.toInt(), textOff = 0xFF837C94.toInt(), header = 0xFFF4EFFA.toInt(),
            count = 0xFF837C94.toInt(), arrow = 0xFFB5AEC6.toInt(), name = 0xFFF4EFFA.toInt(), desc = 0xFFB5AEC6.toInt(), argument = 0xFF9AD8FF.toInt(),
            cardShadow = true,
            separator = 0xFF17121F.toInt(), selected = 0xFFFFE08A.toInt(), premium = 0xFFFFB02E.toInt(), start = 0xFF3FCF7A.toInt(),
            stop = 0xFFE8364A.toInt(), pause = 0xFFFFB02E.toInt(), star = 0xFFFFB02E.toInt(), starEmpty = 0xFF6E6285.toInt(),
            locked = 0x46FFB02E, tagText = 0xFF17121F.toInt(),
            tags = mapOf(
                "FUN" to 0xFF9AF0B8.toInt(), "MEDIUM" to 0xFFFFE08A.toInt(), "HARD" to 0xFFFF8A8F.toInt(),
                "RANDOMIZER" to 0xFFC8A8F0.toInt(), "FORCE" to 0xFF9AD8FF.toInt(), "MULTIPLAYER" to 0xFFF0B070.toInt(),
                "BETA" to 0xFFB5AEC6.toInt()
            )
        )
    )

    val all = listOf(VANILLA, DARK)

    @Serializable
    private class Config(val theme: String = VANILLA.id, val compact: Boolean = false)

    // Shared by all MUtils mods. The challenge mod kept it in its own folder before
    private val folder get() = FabricLoader.getInstance().configDir.resolve("MUtils").toFile()
    private val file get() = folder.resolve("menu.json")
    private val oldFile get() = folder.resolve("Challenges/menu.json")

    var current = VANILLA
        private set

    /** Small cards with icon and name only, the rest moves into the tooltip. Works with every theme */
    var compact = false
        private set

    fun load() {
        val source = if (!file.exists() && oldFile.exists()) oldFile else file
        val config = runCatching { CoreNetwork.json.decodeFromString(Config.serializer(), source.readText()) }.getOrElse { Config() }
        current = all.firstOrNull { it.id == config.theme } ?: VANILLA
        compact = config.compact
    }

    fun select(theme: MenuTheme) {
        current = theme
        save()
    }

    fun selectCompact(on: Boolean) {
        compact = on
        save()
    }

    private fun save() {
        file.parentFile.mkdirs()
        file.writeText(CoreNetwork.json.encodeToString(Config.serializer(), Config(current.id, compact)))
    }
}

val theme get() = MenuThemes.current
val compact get() = MenuThemes.compact

fun GuiGraphicsExtractor.sprite(sprite: Sprite, x: Int, y: Int, width: Int = sprite.width, height: Int = sprite.height, color: Int = -1) =
    blitSprite(RenderPipelines.GUI_TEXTURED, sprite.id, x, y, width, height, color)

/** Half size, rounded to whole screen pixels per font pixel, but at least 2 of them (normal size at GUI scale 2 and below) */
object Small {
    val scale: Float
        get() {
            val gui = Minecraft.getInstance().window.guiScale
            return maxOf(min(gui, 2), (gui / 2f).roundToInt()) / gui.toFloat()
        }
    val lineHeight get() = ceil(10 * scale).toInt()

    fun text(graphics: GuiGraphicsExtractor, font: Font, text: String, x: Int, y: Int, color: Int, shadow: Boolean) {
        val pose = graphics.pose()
        pose.pushMatrix()
        pose.translate(x.toFloat(), y.toFloat())
        pose.scale(scale, scale)
        graphics.text(font, text, 0, 0, color, shadow)
        pose.popMatrix()
    }

    // Pills are drawn in font pixels together with their text: 1 edge, 1 gap, 8 rows of text (the last one is the descender row), 1 edge
    private const val PILL = 11
    val pillHeight get() = ceil(PILL * scale).toInt()

    /** Small text on a colored pill, returns its width in GUI pixels */
    fun pill(graphics: GuiGraphicsExtractor, font: Font, text: String, x: Int, y: Int, color: Int): Int {
        val width = font.width(text) + 5
        val pose = graphics.pose()
        pose.pushMatrix()
        pose.translate(x.toFloat(), y.toFloat())
        pose.scale(scale, scale)
        graphics.sprite(theme.tag, 0, 0, width, PILL, color)
        graphics.text(font, text, 3, 2, theme.colors.tagText, false)
        pose.popMatrix()
        return pillWidth(font, text)
    }

    fun pillWidth(font: Font, text: String) = ceil((font.width(text) + 5) * scale).toInt()

    /** Wraps [text] into at most [lines] lines that fit into [width] GUI pixels, the last one ends with "..." when cut */
    fun wrap(font: Font, text: String, width: Int, lines: Int): List<String> {
        val raw = (width / scale).toInt()
        val all = font.splitter.splitLines(text, raw, Style.EMPTY).map { it.string.trim() }
        if (all.size <= lines) return all
        return all.take(lines - 1) + cut(font, all[lines - 1] + " " + all[lines], raw, true)
    }

    fun cut(font: Font, text: String, raw: Int, force: Boolean = false): String =
        if (!force && font.width(text) <= raw) text else font.plainSubstrByWidth(text, raw - font.width("...")).trimEnd() + "..."
}

fun cut(font: Font, text: String, width: Int) = Small.cut(font, text, width)

/** Tooltip in the style of the theme */
fun GuiGraphicsExtractor.themeTooltip(font: Font, lines: List<net.minecraft.network.chat.Component>, mouseX: Int, mouseY: Int) {
    val style = theme.tooltip
    if (style == null) setComponentTooltipForNextFrame(font, lines, mouseX, mouseY)
    else setComponentTooltipForNextFrame(font, lines, mouseX, mouseY, style)
}

/** Colored dots from the tag sprite, right aligned at [right]. Returns their width */
fun GuiGraphicsExtractor.dots(colors: List<Int>, right: Int, y: Int): Int {
    colors.forEachIndexed { i, color -> sprite(theme.tag, right - (colors.size - i) * 6, y, 5, 5, color) }
    return colors.size * 6
}

/** Gold overlay with the padlock on the right, for cards too small for chains */
fun GuiGraphicsExtractor.smallLock(x: Int, y: Int, width: Int, height: Int) {
    val t = theme
    fill(x, y, x + width, y + height, t.colors.locked)
    sprite(t.padlock, x + width - t.padlock.width - 3, y + (height - t.padlock.height) / 2)
}

/** Gold overlay, chains from all four corners and a padlock in the middle. The links are only moved in whole pixels, never rotated */
fun GuiGraphicsExtractor.chains(x: Int, y: Int, width: Int, height: Int) {
    val t = theme
    fill(x, y, x + width, y + height, t.colors.locked)
    val cx = x + width / 2
    val cy = y + height / 2
    for ((sx, sy) in listOf(x + 4 to y + 3, x + width - 5 to y + 3, x + 4 to y + height - 4, x + width - 5 to y + height - 4)) {
        val dx = (cx - sx).toFloat()
        val dy = (cy - sy).toFloat()
        val length = sqrt(dx * dx + dy * dy)
        var step = 0
        while (true) {
            val px = sx + dx * step * 5 / length
            val py = sy + dy * step * 5 / length
            if (abs(px - cx) < 12 && abs(py - cy) < 10) break
            val link = if (step % 2 == 0) t.linkRing else t.linkBar
            sprite(link, px.roundToInt() - link.width / 2, py.roundToInt() - link.height / 2)
            step++
        }
    }
    sprite(t.padlock, cx - t.padlock.width / 2, cy - t.padlock.height / 2)
}
