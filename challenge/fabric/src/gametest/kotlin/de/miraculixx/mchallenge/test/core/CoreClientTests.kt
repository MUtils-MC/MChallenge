@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.core

import de.miraculixx.mutils.fabric.client.ui.*
import com.mojang.blaze3d.platform.InputConstants
import de.miraculixx.mchallenge.test.*
import de.miraculixx.challenge.api.modules.challenges.ChallengeStatus
import de.miraculixx.challenge.api.modules.challenges.ChallengeTags
import de.miraculixx.mbridge.login.MinecraftLogin
import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenges
import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.client.ClientChallenges
import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.client.display.StatusTitleHud
import de.miraculixx.mchallenge.fabric.display.StatusTitle
import de.miraculixx.mchallenge.fabric.client.login.ClientLogin
import de.miraculixx.mchallenge.fabric.client.tr
import de.miraculixx.mchallenge.fabric.client.menu.ChallengeScreen
import de.miraculixx.mchallenge.fabric.client.menu.ClientMenu
import de.miraculixx.mchallenge.fabric.client.menu.FeaturedChallenges
import de.miraculixx.mchallenge.fabric.client.menu.HelpScreen
import de.miraculixx.mchallenge.fabric.client.menu.SettingsScreen
import de.miraculixx.mchallenge.fabric.login.ServerLogin
import de.miraculixx.mchallenge.fabric.network.MenuActionType
import de.miraculixx.mchallenge.fabric.utils.capture
import de.miraculixx.mcommons.text.plainText
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.modules.challenges.flatten
import de.miraculixx.mchallenge.utils.config.configFolder
import de.miraculixx.mutils.fabric.client.ClientNetwork
import de.miraculixx.mutils.fabric.network.ClientSupport
import kotlinx.serialization.serializer
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.ChatScreen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.MouseButtonInfo
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.DeathScreen
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.GameType
import java.io.File
import java.util.*

/** Login, menu, packets and the mod gate. Uses Health Drainer as the example challenge */
class CoreClientTests(private val messages: MutableList<String>) {
    private val accountFile get() = File(configFolder, "account.json")
    private val confirmed: MutableList<String> = Collections.synchronizedList(ArrayList())

    fun run(context: ClientGameTestContext) {
        // The dev module skips the login, these tests need the real one
        ServerLogin.devPremium = false
        checkEquals(setOf(Challenges.PARTNER_ITEMS), FeaturedChallenges.parse("""[{"key":"PARTNER_ITEMS","version":1,"new":true},{"key":"FLY"},{"key":"FUTURE","new":true}]"""),
            "parsed featured challenges")
        FeaturedChallenges.current = setOf(Challenges.PARTNER_ITEMS, Challenges.HP_DRAIN)
        val api = FakeApi(context.computeOnClient<UUID, Exception> { it.user.profileId })
        System.setProperty("mutils.api", api.url)
        ClientLogin.confirmAccount = { _, serverId -> confirmed += serverId }
        accountFile.delete()
        try {
            singleplayer(context, api)
            dedicated(context, api)
        } finally {
            api.stop()
        }
    }

    /** Featured challenges stand at the top, locked ones at the bottom and only there. With premium nothing is locked */
    private fun categories(context: ClientGameTestContext, premium: Boolean) {
        val ids = context.computeOnClient<List<String>, Exception> { mc ->
            mc.gui.screen()!!.children().filterIsInstance<CardGrid>().first().children().map { (it as AbstractWidget).message.string }
        }
        fun name(challenge: Challenges) = context.computeOnClient<String, Exception> { tr("items.ch.${challenge.name}.n").string }
        val locked = ids.indexOf("Locked")
        checkEquals("Featured", ids.first(), "first category")
        checkEquals(setOf(name(Challenges.PARTNER_ITEMS), name(Challenges.HP_DRAIN)), ids.subList(1, 3).toSet(), "featured challenges")
        checkEquals(1, ids.count { it == name(Challenges.PARTNER_ITEMS) }, "cards of a featured challenge")
        checkEquals(!premium, locked >= 0, "locked category")
        if (!premium) {
            val expected = Challenges.entries.filter { ClientMenu.get(it) != null && ChallengeTags.FREE !in it.filter && it != Challenges.PARTNER_ITEMS }.map { name(it) }
            checkEquals(expected.sorted(), ids.drop(locked + 1).sorted(), "locked challenges")
        }
    }

    private fun guiScale(context: ClientGameTestContext, scale: Int) {
        context.runOnClient<Exception> {
            it.options.guiScale().set(scale)
            it.resizeGui()
        }
        context.waitTicks(3)
    }

    /** Filters, open groups, scroll position and the settings screen stay when the menu is closed and opened again. Esc in the settings goes back */
    private fun menuMemory(context: ClientGameTestContext) {
        fun reopen(close: (net.minecraft.client.Minecraft) -> Unit = { it.gui.screen()!!.onClose() }) {
            context.runOnClient<Exception> { close(it) }
            context.waitFor { it.gui.screen() == null }
            context.runOnClient<Exception> { it.player!!.connection.sendCommand("challenge") }
        }
        context.runOnClient<Exception> {
            ClientMenu.memory.tag = ChallengeTags.FREE
            ClientMenu.memory.collapsed += "CHUNKY"
            it.gui.screen()!!.init(it.window.guiScaledWidth, it.window.guiScaledHeight)
            it.gui.screen()!!.mouseScrolled(it.window.guiScaledWidth - 20.0, it.window.guiScaledHeight - 20.0, 0.0, -3.0)
        }
        val scroll = context.computeOnClient<Double, Exception> { ClientMenu.memory.scroll }
        check(scroll > 0, "menu did not scroll")
        reopen()
        context.waitForScreen(ChallengeScreen::class.java)
        context.waitTicks(5)
        context.takeScreenshot("menu-remembered")
        checkEquals(scroll, context.computeOnClient<Double, Exception> { ClientMenu.memory.scroll }, "scroll after reopening")
        checkEquals(ChallengeTags.FREE, context.computeOnClient<ChallengeTags?, Exception> { ClientMenu.memory.tag }, "tag after reopening")

        context.runOnClient<Exception> { it.gui.setScreen(SettingsScreen(it.gui.screen() as ChallengeScreen, Challenges.HP_DRAIN)) }
        context.waitForScreen(SettingsScreen::class.java)
        context.runOnClient<Exception> { it.gui.screen()!!.onClose() }
        context.waitForScreen(ChallengeScreen::class.java)
        context.runOnClient<Exception> { it.gui.setScreen(SettingsScreen(it.gui.screen() as ChallengeScreen, Challenges.HP_DRAIN)) }
        context.waitForScreen(SettingsScreen::class.java)
        reopen { it.gui.setScreen(null) }
        context.waitForScreen(SettingsScreen::class.java)
        context.clickScreenButton("gui.back")
        context.waitForScreen(ChallengeScreen::class.java)
        context.runOnClient<Exception> {
            ClientMenu.memory.tag = null
            ClientMenu.memory.collapsed.clear()
            ClientMenu.memory.scroll = 0.0
            it.gui.screen()!!.init(it.window.guiScaledWidth, it.window.guiScaledHeight)
        }
    }

    /** Min and max share one card. The middle moves both ends, a handle only its own end, which never passes the other one */
    private fun rangeSettings(context: ClientGameTestContext, server: TestServerContext) {
        context.runOnClient<Exception> { it.gui.setScreen(SettingsScreen(it.gui.screen() as ChallengeScreen, Challenges.MLG)) }
        context.waitForScreen(SettingsScreen::class.java)
        context.waitTicks(3)
        fun controls() = context.computeOnClient<List<AbstractWidget>, Exception> { mc ->
            mc.gui.screen()!!.children().flatMap { (it as? CardGrid)?.children().orEmpty() }.filterIsInstance<AbstractWidget>().filter { it is MenuRangeSlider || it is MenuSlider }
        }
        checkEquals(listOf(true, true), controls().map { it is MenuRangeSlider }, "one range slider per min and max")
        context.takeScreenshot("settings-range")
        fun drag(fromX: Int, toX: Int) = context.runOnClient<Exception> { mc ->
            val slider = controls().first()
            val screen = mc.gui.screen()!!
            val y = slider.y + 10.0
            val left = MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)
            screen.mouseClicked(MouseButtonEvent(slider.x + fromX.toDouble(), y, left), false)
            screen.mouseDragged(MouseButtonEvent(slider.x + toX.toDouble(), y, left), (toX - fromX).toDouble(), 0.0)
            screen.mouseReleased(MouseButtonEvent(slider.x + toX.toDouble(), y, left))
        }
        fun values() = ClientMenu.get(Challenges.MLG)?.values.orEmpty().let { it["delay.minDelay"] to it["delay.maxDelay"] }
        // 30 to 600 seconds on 82 pixels: the handles of 120 and 240 start at 12 and 30, 20 pixels are 140 seconds
        drag(25, 45)
        context.waitFor { values() == ("260" to "380") }
        val high = (380 - 30) * 82 / 570 + 4
        drag(high, 0)
        context.waitFor { values() == ("260" to "260") }
        context.waitTicks(3)
        context.takeScreenshot("settings-range-moved")
        context.runOnClient<Exception> {
            MenuThemes.select(MenuThemes.DARK)
            it.gui.screen()!!.init(it.window.guiScaledWidth, it.window.guiScaledHeight)
        }
        context.waitTicks(3)
        context.takeScreenshot("settings-range-dark")
        context.runOnClient<Exception> { MenuThemes.select(MenuThemes.VANILLA) }
        server.runOnServer<Exception> { ChallengeSession.of(it)!!.reset(Challenges.MLG) }
        context.clickScreenButton("gui.back")
        context.waitForScreen(ChallengeScreen::class.java)
    }

    /** The settings button under History switches the theme, which is saved and changes every menu screen */
    private fun themes(context: ClientGameTestContext) {
        context.clickScreenButton("Settings")
        context.waitForScreen(MenuSettingsScreen::class.java)
        context.waitTicks(3)
        context.takeScreenshot("menu-settings")
        context.runOnClient<Exception> {
            it.gui.screen()!!.children().flatMap { child -> (child as? CardGrid)?.children().orEmpty() }
                .filterIsInstance<Button>().first { button -> button.message.string == "Vanilla" }.onPress(KeyEvent(0, 0, 0, false))
        }
        checkEquals(MenuThemes.DARK, context.computeOnClient<Any, Exception> { MenuThemes.current }, "theme after clicking")
        context.runOnClient<Exception> { MenuThemes.load() }
        checkEquals(MenuThemes.DARK, context.computeOnClient<Any, Exception> { MenuThemes.current }, "theme after loading")
        context.waitTicks(3)
        context.takeScreenshot("menu-settings-dark")
        context.clickScreenButton("gui.back")
        context.waitForScreen(ChallengeScreen::class.java)
        context.waitTicks(3)
        context.takeScreenshot("menu-dark")
        context.runOnClient<Exception> { it.gui.setScreen(SettingsScreen(it.gui.screen() as ChallengeScreen, Challenges.HP_DRAIN)) }
        context.waitForScreen(SettingsScreen::class.java)
        context.waitTicks(3)
        context.takeScreenshot("settings-dark")
        context.clickScreenButton("gui.back")
        context.waitForScreen(ChallengeScreen::class.java)
        context.runOnClient<Exception> {
            MenuThemes.select(MenuThemes.VANILLA)
            it.gui.screen()!!.init(it.window.guiScaledWidth, it.window.guiScaledHeight)
        }
    }

    /** Compact is saved apart from the theme and makes every card of the menu and the settings one line high */
    private fun compactMode(context: ClientGameTestContext) {
        context.clickScreenButton("Settings")
        context.waitForScreen(MenuSettingsScreen::class.java)
        context.runOnClient<Exception> {
            it.gui.screen()!!.children().flatMap { child -> (child as? CardGrid)?.children().orEmpty() }
                .filterIsInstance<Button>().first { button -> button.message.string == CommonComponents.OPTION_OFF.string }.onPress(KeyEvent(0, 0, 0, false))
        }
        checkEquals(true, context.computeOnClient<Boolean, Exception> { MenuThemes.compact }, "compact after clicking")
        context.runOnClient<Exception> { MenuThemes.load() }
        checkEquals(true, context.computeOnClient<Boolean, Exception> { MenuThemes.compact }, "compact after loading")
        checkEquals(MenuThemes.VANILLA, context.computeOnClient<Any, Exception> { MenuThemes.current }, "theme after compact")
        context.waitTicks(3)
        context.takeScreenshot("menu-settings-compact")
        context.clickScreenButton("gui.back")
        context.waitForScreen(ChallengeScreen::class.java)
        context.waitTicks(3)
        context.takeScreenshot("menu-compact")
        context.runOnClient<Exception> { it.gui.setScreen(SettingsScreen(it.gui.screen() as ChallengeScreen, Challenges.HP_DRAIN)) }
        context.waitForScreen(SettingsScreen::class.java)
        context.waitTicks(3)
        context.takeScreenshot("settings-compact")
        context.clickScreenButton("gui.back")
        context.waitForScreen(ChallengeScreen::class.java)
        context.runOnClient<Exception> {
            MenuThemes.select(MenuThemes.DARK)
            it.gui.screen()!!.init(it.window.guiScaledWidth, it.window.guiScaledHeight)
        }
        context.waitTicks(3)
        context.takeScreenshot("menu-compact-dark")
        context.runOnClient<Exception> {
            MenuThemes.select(MenuThemes.VANILLA)
            MenuThemes.selectCompact(false)
            it.gui.screen()!!.init(it.window.guiScaledWidth, it.window.guiScaledHeight)
        }
    }

    private fun TestServerContext.session(action: (ChallengeSession) -> Boolean) = waitFor { server -> ChallengeSession.of(server)?.let(action) == true }

    /** Help screen: groups start closed, left click opens the details of a complex command, right click writes it into the chat. Players without the mod get a chat list */
    private fun help(context: ClientGameTestContext, server: TestServerContext) {
        val usage = "/reset [<seed>|recreate]"
        fun card(mc: Minecraft) = mc.gui.screen()!!.children().filterIsInstance<CardGrid>().first().children()
            .filterIsInstance<AbstractWidget>().first { it.message.string == usage }
        fun clickCard(button: Int) = context.runOnClient<Exception> { mc ->
            val card = card(mc)
            mc.gui.screen()!!.mouseClicked(MouseButtonEvent(card.x + 40.0, card.y + 8.0, MouseButtonInfo(button, 0)), false)
        }

        context.runOnClient<Exception> { it.player!!.connection.sendCommand("challenge help") }
        context.waitForScreen(HelpScreen::class.java)
        context.waitTicks(3)
        context.takeScreenshot("help")
        check(context.computeOnClient<Boolean, Exception> { mc ->
            mc.gui.screen()!!.children().filterIsInstance<CardGrid>().first().children().none { (it as AbstractWidget).message.string.startsWith("/") }
        }, "help groups are not closed")
        fun show() = context.computeOnClient<Int, Exception> { mc ->
            mc.gui.screen()!!.children().filterIsInstance<CardGrid>().first().scrollTo(card(mc), "UTILITY")
            card(mc).height
        }
        context.runOnClient<Exception> { mc ->
            val header = mc.gui.screen()!!.children().filterIsInstance<CardGrid>().first().children()
                .filterIsInstance<AbstractWidget>().first { it.message.string == "Utility" }
            mc.gui.screen()!!.mouseClicked(MouseButtonEvent(header.x + 40.0, header.y + 8.0, MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false)
        }
        context.waitTicks(2)
        context.takeScreenshot("help-group")
        val closed = show()
        context.waitTicks(2)
        clickCard(InputConstants.MOUSE_BUTTON_LEFT)
        context.waitTicks(3)
        check(context.computeOnClient<Int, Exception> { card(it).height } > closed, "card did not open")
        context.takeScreenshot("help-expanded")
        context.runOnClient<Exception> {
            MenuThemes.select(MenuThemes.DARK)
            it.gui.screen()!!.init(it.window.guiScaledWidth, it.window.guiScaledHeight)
        }
        context.waitTicks(3)
        context.takeScreenshot("help-dark")
        context.runOnClient<Exception> {
            MenuThemes.select(MenuThemes.VANILLA)
            MenuThemes.selectCompact(true)
            it.gui.screen()!!.init(it.window.guiScaledWidth, it.window.guiScaledHeight)
        }
        context.waitTicks(3)
        context.takeScreenshot("help-compact")
        context.runOnClient<Exception> {
            MenuThemes.selectCompact(false)
            it.gui.screen()!!.init(it.window.guiScaledWidth, it.window.guiScaledHeight)
        }
        show()
        context.waitTicks(2)
        clickCard(InputConstants.MOUSE_BUTTON_RIGHT)
        context.waitForScreen(ChatScreen::class.java)
        checkEquals("/reset ", context.computeOnClient<String, Exception> { mc ->
            mc.gui.screen()!!.children().filterIsInstance<EditBox>().first().value
        }, "suggested command")
        context.runOnClient<Exception> { it.gui.setScreen(null) }

        val lines = server.computeOnServer<List<String>, Exception> { s ->
            val vanilla = s.playerList.players.first().let { fakePlayer(it.level(), it.position(), "helpless") }
            val (_, sent) = capture(vanilla) { s.commands.performPrefixedCommand(vanilla.createCommandSourceStack(), "challenge help") }
            s.playerList.remove(vanilla)
            sent.map { it.plainText() }
        }
        check(lines.any { it.startsWith("/backpack [<player>]") }, "chat help misses /backpack: $lines")
        check(lines.any { it.startsWith("/rivalscollect") }, "chat help misses /rivalscollect, its score is for everyone: $lines")
        check(lines.none { it.startsWith("/reset") || it.startsWith("/challenge start") }, "chat help shows admin commands: $lines")
    }

    private fun singleplayer(context: ClientGameTestContext, api: FakeApi) {
        var firstSession = 0
        context.worldBuilder().create().use { world ->
            world.server.session { it.login.premium }
            firstSession = ClientNetwork.session
            checkEquals(listOf(MinecraftLogin.serverId("test-code")), confirmed.toList(), "confirmed with Mojang")
            checkEquals(listOf("code", "verify", "renew"), api.calls.take(3).map { it.substringBefore(' ') }, "api calls")
            check(accountFile.exists(), "account not saved")

            context.runOnClient<Exception> { it.player!!.connection.sendCommand("challenge") }
            context.waitForScreen(ChallengeScreen::class.java)
            context.waitTicks(5)
            categories(context, true)
            // 1080p: the default GUI scale 4 is the smallest size the menu is made for
            val size = context.computeOnClient<Pair<Int, Int>, Exception> { it.window.width to it.window.height }
            for ((window, scale) in listOf(1080 to 4, 1080 to 3, 1080 to 2, 1440 to 6, 2160 to 9)) {
                context.input.resizeWindow(window * 16 / 9, window)
                guiScale(context, scale)
                context.input.setCursorPos(0.0, 0.0)
                context.waitTicks(2)
                context.takeScreenshot("menu-${window}p-scale$scale")
            }
            val start = context.computeOnClient<Pair<Double, Double>, Exception> { mc ->
                val button = mc.gui.screen()!!.children().filterIsInstance<Button>().first { it.message.string == "Start" }
                val factor = mc.window.guiScale.toDouble()
                (button.x + button.width / 2) * factor to (button.y + button.height / 2) * factor
            }
            context.input.setCursorPos(start.first, start.second)
            context.waitTicks(15)
            context.takeScreenshot("menu-start-tooltip")
            guiScale(context, 0)
            context.input.resizeWindow(size.first, size.second)
            context.runOnClient<Exception> {
                ClientMenu.send(MenuActionType.TOGGLE, Challenges.HP_DRAIN)
                ClientMenu.send(MenuActionType.FAVORITE, Challenges.HP_DRAIN)
                ClientMenu.send(MenuActionType.SET, Challenges.HP_DRAIN, "interval", "30")
                ClientMenu.send(MenuActionType.SET, Challenges.HP_DRAIN, "percentage", "9000")
                ClientMenu.send(MenuActionType.SET, Challenges.HP_DRAIN, "unknown", "1")
            }
            context.waitFor { ClientMenu.get(Challenges.HP_DRAIN)?.values?.get("interval") == "30" }
            checkEquals("50", ClientMenu.get(Challenges.HP_DRAIN)?.values?.get("percentage"), "invalid value")
            checkEquals(true, ClientMenu.get(Challenges.HP_DRAIN)?.active, "active")

            context.runOnClient<Exception> { it.gui.setScreen(SettingsScreen(it.gui.screen() as ChallengeScreen, Challenges.HP_DRAIN)) }
            context.waitForScreen(SettingsScreen::class.java)
            context.waitTicks(5)
            context.takeScreenshot("settings")
            context.clickScreenButton("gui.back")
            context.waitForScreen(ChallengeScreen::class.java)
            rangeSettings(context, world.server)
            menuMemory(context)
            themes(context)
            compactMode(context)

            context.clickScreenButton("Start")
            context.waitFor { ClientMenu.state.status == ChallengeStatus.RUNNING }
            checkEquals(StatusTitle.START, context.computeOnClient<StatusTitle?, Exception> { StatusTitleHud.shown }, "status title")
            context.waitTicks(5)
            context.takeScreenshot("menu-running")
            context.clickScreenButton("Stop")
            context.waitForScreen(ConfirmScreen::class.java)
            context.clickScreenButton("gui.no")
            context.waitForScreen(ChallengeScreen::class.java)
            checkEquals(ChallengeStatus.RUNNING, ClientMenu.state.status, "stopped without confirming")
            context.runOnClient<Exception> { it.gui.setScreen(null) }
            context.waitFor { ClientDisplays.shown.isNotEmpty() }
            context.waitTicks(30)
            context.takeScreenshot("hud")
            checkEquals(0, world.server.computeOnServer<Int, Exception> { it.customBossEvents.events.size }, "bossbars for a modded player")
            utility(context, world.server)
            help(context, world.server)

            context.runOnClient<Exception> { it.player!!.connection.sendCommand("challenge stop") }
            context.waitFor { ClientDisplays.shown.isEmpty() }
            context.waitFor { StatusTitleHud.shown == StatusTitle.STOP }
            context.waitTicks(4)
            context.takeScreenshot("status-title")
            packets(context, world.server)
        }
        checkEquals(0, ClientNetwork.session, "session after leaving")

        // A second world starts clean, but keeps settings and account
        api.calls.clear()
        confirmed.clear()
        context.worldBuilder().create().use { world ->
            world.server.session { it.login.premium && it.status == ChallengeStatus.STOPPED && it.data(Challenges.HP_DRAIN).active }
            check(ClientNetwork.session != firstSession && ClientNetwork.session != 0, "session number")
            checkEquals("30", world.server.computeOnServer<String, Exception> { s ->
                ChallengeSession.of(s)!!.data(Challenges.HP_DRAIN).settings.flatten()["interval"]!!.getValue().toString()
            }, "interval")
            context.waitTicks(20)
            check(confirmed.isEmpty(), "asked Mojang again although the token is valid")
            world.server.runOnServer<Exception> { ChallengeSession.of(it)!!.reset(Challenges.HP_DRAIN) }
        }
        accountFile.delete()
    }

    private fun utility(context: ClientGameTestContext, server: TestServerContext) {
        context.runOnClient<Exception> { it.player!!.connection.sendCommand("backpack") }
        context.waitForScreen(ContainerScreen::class.java)
        context.waitTicks(5)
        context.takeScreenshot("backpack")
        context.runOnClient<Exception> { it.player!!.closeContainer() }

        var other: ServerPlayer? = null
        server.runOnServer<Exception> { s -> other = s.playerList.players.first().let { fakePlayer(it.level(), it.position().add(1.0, 0.0, 0.0), "hider") } }
        fun inWorld(client: Minecraft) = client.level!!.players().any { it.plainTextName == "hider" }
        fun inTab(client: Minecraft) = client.connection!!.onlinePlayers.any { it.profile.name == "hider" }
        context.waitFor { inWorld(it) && inTab(it) }
        server.runCommand("hide hider")
        context.waitFor { !inWorld(it) && !inTab(it) }
        server.runCommand("show hider")
        context.waitFor { inWorld(it) && inTab(it) }
        server.runOnServer<Exception> { it.playerList.remove(other!!) }
    }

    private fun packets(context: ClientGameTestContext, server: TestServerContext) {
        // A free challenge without a client part, it is taken over for the test
        val challenge = Challenges.entries.first {
            it != Challenges.HP_DRAIN && ChallengeTags.FREE in it.filter && FabricChallenges.clientSupport(it) == ClientSupport.NONE
        }
        val restore = FabricChallenges.takeOver(challenge, ClientSupport.REQUIRED, ::PacketTest)
        ClientChallenges.register(challenge.name, ::PacketTestClient)
        fun client() = ClientChallenges.running[challenge.name] as PacketTestClient?
        try {
            server.runOnServer<Exception> { s ->
                val session = ChallengeSession.of(s)!!
                session.data(Challenges.HP_DRAIN).active = false
                session.data(challenge).active = true
            }
            server.runCommand("challenge start")
            context.waitFor { client() != null }
            checkEquals("before", client()!!.global.value, "state set before the start")
            checkEquals(-1, client()!!.personal.value, "default of a player state")
            server.runOnServer<Exception> { s ->
                PacketTest.instance!!.global.value = "changed"
                PacketTest.instance!!.personal[s.playerList.players.first()] = 5
                PacketTest.instance!!.pulse.sendAll("pulse")
            }
            context.waitFor { client()!!.run { global.value == "changed" && personal.value == 5 && pulses == listOf("pulse") && changes == listOf("changed") } }
            context.runOnClient<Exception> { client()!!.toggle(3) }
            server.waitFor { PacketTest.instance!!.toggles == listOf(3) }

            server.runCommand("challenge pause")
            context.waitFor { client()!!.paused }
            val ticks = client()!!.ticks
            check(ticks > 0, "client ticks")
            context.runOnClient<Exception> { client()!!.toggle(4) }
            context.waitTicks(10)
            checkEquals(listOf(3), PacketTest.instance!!.toggles.toList(), "request while paused")
            checkEquals(ticks, client()!!.ticks, "ticks while paused")
            server.runCommand("challenge resume")
            context.waitFor { !client()!!.paused }

            val same = client()
            server.runOnServer<Exception> { s -> s.playerList.players.first().kill(s.overworld()) }
            context.waitForScreen(DeathScreen::class.java)
            context.runOnClient<Exception> { it.player!!.respawn() }
            context.waitFor { it.player?.isAlive == true }
            context.waitTicks(10)
            check(client() === same && client()!!.personal.value == 5, "after respawn")

            // Leftovers of the first run must not reach the second one
            val old = client()!!
            server.runCommand("challenge stop")
            context.waitFor { client() == null }
            checkEquals(true, old.stopped, "client part stopped")
            server.runCommand("challenge start")
            context.waitFor { client() != null && client() !== old }
            context.runOnClient<Exception> { old.toggle(9) }
            context.waitTicks(10)
            checkEquals(emptyList(), PacketTest.instance!!.toggles.toList(), "request of an old run")

            gate(context, server)
        } finally {
            restore()
            ClientChallenges.unregister(challenge.name)
            server.runOnServer<Exception> { s ->
                ChallengeSession.of(s)!!.data(challenge).active = false
                ChallengeSession.of(s)!!.data(Challenges.HP_DRAIN).active = true
            }
        }
    }

    private fun gate(context: ClientGameTestContext, server: TestServerContext) {
        fun status() = server.computeOnServer<ChallengeStatus, Exception> { ChallengeSession.of(it)!!.status }
        fun join(name: String): ServerPlayer = server.computeOnServer<ServerPlayer, Exception> { s ->
            s.playerList.players.first().let { fakePlayer(it.level(), it.position(), name) }
        }
        fun leave(player: ServerPlayer) = server.runOnServer<Exception> { it.playerList.remove(player) }

        val kicked = join("kicked")
        context.waitTicks(5)
        checkEquals(false, kicked.connection.isAcceptingMessages, "vanilla player still connected")
        leave(kicked)

        server.runCommand("challenge settings vanillaSpectators true")
        val watching = join("watching")
        context.waitTicks(5)
        check(watching.isSpectator && watching.connection.isAcceptingMessages, "vanilla player is no spectator")
        server.runCommand("challenge stop")
        context.waitTicks(5)
        checkEquals(GameType.SURVIVAL, watching.gameMode(), "game mode after the stop")
        server.runCommand("challenge settings vanillaSpectators false")

        messages.clear()
        server.runCommand("challenge start")
        context.waitTicks(10)
        checkEquals(ChallengeStatus.STOPPED, status(), "started although a player has no mod")
        check(messages.any { "watching" in it }, "missing players are not named: $messages")
        leave(watching)
        server.runCommand("challenge start")
        checkEquals(ChallengeStatus.RUNNING, status(), "start without vanilla players")
        server.runCommand("challenge stop")
    }

    private class PacketTest(ctx: ChallengeContext) : FabricChallenge(ctx) {
        val global = ctx.globalState("global", serializer<String>(), "initial")
        val personal = ctx.playerState("personal", serializer<Int>(), -1)
        val pulse = ctx.event("pulse", serializer<String>())
        val toggles: MutableList<Int> = Collections.synchronizedList(ArrayList())

        init {
            ctx.request("toggle", serializer<Int>()) { _, value -> toggles += value }
            instance = this
        }

        override fun start(): Boolean {
            global.value = "before"
            return true
        }

        companion object {
            @Volatile
            var instance: PacketTest? = null
        }
    }

    private class PacketTestClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
        val changes = ArrayList<String>()
        val pulses = ArrayList<String>()
        val global = ctx.state("global", serializer<String>(), "none") { changes += it }
        val personal = ctx.state("personal", serializer<Int>(), 0)
        val toggle = ctx.request("toggle", serializer<Int>())
        var ticks = 0
        var stopped = false
        val paused get() = ctx.paused

        init {
            ctx.event("pulse", serializer<String>()) { pulses += it }
        }

        override fun tick() {
            ticks++
        }

        override fun stop() {
            stopped = true
        }
    }

    private fun dedicated(context: ClientGameTestContext, api: FakeApi) {
        api.calls.clear()
        confirmed.clear()
        context.worldBuilder().createServer().use { server ->
            server.connect().use {
                val name = context.computeOnClient<String, Exception> { it.user.name }
                server.session { !it.login.premium }
                context.waitFor { ClientNetwork.session != 0 }

                fun send(command: String) = context.runOnClient<Exception> { it.player!!.connection.sendCommand(command) }

                // Without permission nothing happens, not even with packets sent by hand
                send("challenge")
                context.runOnClient<Exception> { ClientMenu.send(MenuActionType.START) }
                context.waitTicks(20)
                checkEquals(null, context.computeOnClient<Any?, Exception> { it.gui.screen() }, "menu without permission")
                checkEquals(ChallengeStatus.STOPPED, server.computeOnServer<ChallengeStatus, Exception> { ChallengeSession.of(it)!!.status }, "status")

                server.runCommand("op $name")
                context.waitTicks(10)
                // Without premium: chains on the locked cards, hovering one tells why
                val size = context.computeOnClient<Pair<Int, Int>, Exception> { it.window.width to it.window.height }
                context.input.resizeWindow(1920, 1080)
                guiScale(context, 4)
                send("challenge")
                context.waitForScreen(ChallengeScreen::class.java)
                categories(context, false)
                fun hover(challenge: Challenges, group: String, screenshot: String) {
                    val card = context.computeOnClient<AbstractWidget, Exception> { mc ->
                        val grid = mc.gui.screen()!!.children().filterIsInstance<CardGrid>().first()
                        grid.children().filterIsInstance<AbstractWidget>().first { it.message.string == tr("items.ch.${challenge.name}.n").string }
                            .also { grid.scrollTo(it, group) }
                    }
                    // Cards move with the next frame
                    context.waitTicks(2)
                    val (x, y) = context.computeOnClient<Pair<Double, Double>, Exception> { mc ->
                        (card.x + 20.0) * mc.window.guiScale to (card.y + 10.0) * mc.window.guiScale
                    }
                    context.input.setCursorPos(x, y)
                    context.waitTicks(5)
                    context.takeScreenshot(screenshot)
                }
                hover(Challenges.PARTNER_ITEMS, ChallengeScreen.FEATURED, "menu-featured-locked")
                hover(Challenges.SNAKE, ChallengeScreen.LOCKED, "menu-locked")
                context.runOnClient<Exception> { it.gui.setScreen(null) }
                guiScale(context, 0)
                context.input.resizeWindow(size.first, size.second)
                send("challenge login")
                context.waitForScreen(ConfirmScreen::class.java)
                context.waitTicks(5)
                context.takeScreenshot("login-confirm")
                checkEquals(emptyList(), confirmed.toList(), "confirmed without asking")
                context.clickScreenButton("gui.no")
                context.waitTicks(20)
                check(api.calls.isEmpty(), "called the API although cancelled")

                api.status = 503
                send("challenge login")
                context.waitForScreen(ConfirmScreen::class.java)
                context.clickScreenButton("gui.yes")
                context.waitTicks(40)
                checkEquals(false, server.computeOnServer<Boolean, Exception> { ChallengeSession.of(it)!!.login.premium }, "premium while the API is down")
                api.status = 200

                val real = ClientLogin.confirmAccount
                ClientLogin.confirmAccount = { _, _ -> error("Mojang says no") }
                send("challenge login")
                context.waitForScreen(ConfirmScreen::class.java)
                context.clickScreenButton("gui.yes")
                context.waitTicks(40)
                checkEquals(false, server.computeOnServer<Boolean, Exception> { ChallengeSession.of(it)!!.login.premium }, "premium without Mojang")
                ClientLogin.confirmAccount = real

                send("challenge login")
                context.waitForScreen(ConfirmScreen::class.java)
                context.clickScreenButton("gui.yes")
                server.session { it.login.premium }

                send("challenge manage enable HP_DRAIN")
                send("challenge start")
                context.waitFor { ClientDisplays.shown.isNotEmpty() }
                send("challenge pause")
                server.session { it.status == ChallengeStatus.PAUSED }
                send("challenge resume")
                server.session { it.status == ChallengeStatus.RUNNING }
                context.waitTicks(10)
                context.takeScreenshot("server")
                send("challenge logout")
                server.session { !it.login.premium }
                check(!accountFile.exists(), "account still saved")
                send("challenge stop")
                context.waitFor { ClientDisplays.shown.isEmpty() }
            }
        }
    }
}
