@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test

import de.miraculixx.challenge.api.modules.challenges.ChallengeStatus
import de.miraculixx.mbridge.login.MinecraftLogin
import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenge
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenges
import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.client.ClientChallenges
import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.client.display.HudSound
import de.miraculixx.mchallenge.fabric.client.login.ClientLogin
import de.miraculixx.mchallenge.fabric.client.menu.ChallengeScreen
import de.miraculixx.mchallenge.fabric.client.menu.ClientMenu
import de.miraculixx.mchallenge.fabric.client.menu.SettingsScreen
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.display.CueData
import de.miraculixx.mchallenge.fabric.display.Display
import de.miraculixx.mchallenge.fabric.display.DisplayData
import de.miraculixx.mchallenge.fabric.display.Urgency
import de.miraculixx.mchallenge.fabric.network.MenuActionType
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.modules.challenges.flatten
import de.miraculixx.mchallenge.utils.config.configFolder
import de.miraculixx.mcommons.text.cmp
import de.miraculixx.mutils.fabric.client.ClientNetwork
import de.miraculixx.mutils.fabric.network.ClientSupport
import kotlinx.serialization.serializer
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.DeathScreen
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.GameType
import java.io.File
import java.util.*

class ClientTests : FabricClientGameTest {
    private val accountFile get() = File(configFolder, "account.json")
    private val messages: MutableList<String> = Collections.synchronizedList(ArrayList())
    private val confirmed: MutableList<String> = Collections.synchronizedList(ArrayList())

    override fun runTest(context: ClientGameTestContext) {
        val api = FakeApi(context.computeOnClient<UUID, Exception> { it.user.profileId })
        System.setProperty("mutils.api", api.url)
        ClientLogin.confirmAccount = { _, serverId -> confirmed += serverId }
        ClientReceiveMessageEvents.GAME.register { message, _ -> messages += message.string }
        accountFile.delete()
        try {
            singleplayer(context, api)
            dedicated(context, api)
        } finally {
            api.stop()
        }
    }

    private fun TestServerContext.session(action: (ChallengeSession) -> Boolean) = waitFor { server -> ChallengeSession.of(server)?.let(action) == true }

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
            context.takeScreenshot("menu")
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
            context.clickScreenButton("gui.done")
            context.waitForScreen(ChallengeScreen::class.java)

            context.clickScreenButton("Start")
            context.waitFor { ClientMenu.state.status == ChallengeStatus.RUNNING }
            context.waitTicks(5)
            context.takeScreenshot("menu-running")
            context.clickScreenButton("gui.done")
            context.waitFor { ClientDisplays.shown.isNotEmpty() }
            context.waitTicks(30)
            context.takeScreenshot("hud")
            checkEquals(0, world.server.computeOnServer<Int, Exception> { it.customBossEvents.events.size }, "bossbars for a modded player")
            hud(context, world.server)
            utility(context, world.server)

            context.runOnClient<Exception> { it.player!!.connection.sendCommand("challenge stop") }
            context.waitFor { ClientDisplays.shown.isEmpty() }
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
        val challenge = Challenges.MIRROR
        FabricChallenges.register(challenge, ClientSupport.REQUIRED, ::PacketTest)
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
            FabricChallenges.unregister(challenge)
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

    private fun hud(context: ClientGameTestContext, server: TestServerContext) {
        context.runOnClient<Exception> { client -> HudSound.entries.forEach { check(client.soundManager.getSoundEvent(it.id) != null, "sound ${it.id} is missing") } }
        fun waitFor(timeout: Int, condition: (DisplayData) -> Boolean) = context.waitFor({ ClientDisplays.shown.firstOrNull()?.let(condition) == true }, timeout)

        waitFor(800) { it.urgency == Urgency.CRITICAL }
        context.takeScreenshot("hud-critical")
        server.runCommand("challenge pause")
        waitFor(40) { it.paused }
        context.waitTicks(5)
        context.takeScreenshot("hud-paused")
        server.runCommand("challenge resume")
        waitFor(40) { !it.paused }
        server.runCommand("bossbar add test \"Boss\"")
        server.runCommand("bossbar set test players @a")
        waitFor(300) { it.seconds!! <= 2 }
        context.takeScreenshot("hud-last")
        context.waitFor({ ClientDisplays.lastCue != null }, 100)
        listOf(1, 1, 2, 4, 8, 20).forEachIndexed { i, ticks ->
            context.waitTicks(ticks)
            context.takeScreenshot("hud-cue-$i")
        }
        checkEquals(CueData("HP_DRAIN.next", Cue.HURT, "-5.0"), ClientDisplays.lastCue, "cue")
        checkEquals(10f, context.computeOnClient<Float, Exception> { it.player!!.maxHealth }, "max health")
        checkEquals(0, messages.count { "Current Health" in it }, "chat about health")
        checkEquals(1, messages.count { "Next health draining" in it }, "chat about the next drain")
        check(ClientDisplays.shown.first().urgency == Urgency.CALM, "still urgent after the drain")
        var second: Display? = null
        server.runOnServer<Exception> { s -> second = ChallengeSession.of(s)!!.displays.create("test", "CLOCK").also { it.update(0.2f, 150) { cmp("Second challenge") } } }
        context.waitFor { ClientDisplays.shown.any { it.urgency == Urgency.WARN } }
        context.waitTicks(10)
        context.takeScreenshot("hud-two")
        server.runOnServer<Exception> { second!!.remove() }
        context.waitFor { ClientDisplays.shown.size == 1 }
        server.runCommand("bossbar remove test")

        fun settings(interval: Int, percentage: Int) = server.runOnServer<Exception> { s ->
            val values = ChallengeSession.of(s)!!.data(Challenges.HP_DRAIN).settings.flatten()
            values["interval"]!!.toInt()!!.setValue(interval)
            values["percentage"]!!.toInt()!!.setValue(percentage)
        }
        server.runCommand("challenge stop")
        context.waitFor { ClientDisplays.shown.isEmpty() }
        settings(2, 90)
        server.runCommand("challenge start")
        waitFor(200) { it.note != null }
        context.waitTicks(5)
        context.takeScreenshot("hud-done-0")
        context.waitTicks(60)
        context.takeScreenshot("hud-done-1")
        checkEquals(CueData("HP_DRAIN.next", Cue.HURT, "-0.5"), ClientDisplays.lastCue, "no drain after the minimum")
        checkEquals(1f, context.computeOnClient<Float, Exception> { it.player!!.maxHealth }, "minimum health")
        checkEquals(null, ClientDisplays.shown.first().seconds, "time after the minimum")
        settings(30, 50)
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
