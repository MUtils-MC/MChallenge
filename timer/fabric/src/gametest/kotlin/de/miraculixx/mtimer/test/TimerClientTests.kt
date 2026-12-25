@file:Suppress("UnstableApiUsage")

package de.miraculixx.mtimer.test

import de.miraculixx.mtimer.data.TimerPresets
import de.miraculixx.mtimer.fabric.TimerAction
import de.miraculixx.mtimer.fabric.TimerConfig
import de.miraculixx.mtimer.fabric.TimerSession
import de.miraculixx.mtimer.fabric.client.DesignScreen
import de.miraculixx.mtimer.fabric.client.TimerHud
import de.miraculixx.mtimer.fabric.client.TimerMenu
import de.miraculixx.mtimer.fabric.client.TimerResults
import de.miraculixx.mtimer.fabric.client.TimerScreen
import de.miraculixx.mutils.fabric.client.ui.MenuThemes
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.minecraft.client.Minecraft
import net.minecraft.sounds.SoundSource

/** The plate above the hotbar, the menu and the design editor, with screenshots of each */
class TimerClientTests : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.runOnClient<Exception> { it.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0) }
        context.worldBuilder().create().use { world ->
            val server = world.server
            fun command(text: String) = context.runOnClient<Exception> { it.player!!.connection.sendCommand(text) }
            fun reinit() = context.runOnClient<Exception> { it.gui.screen()!!.init(it.window.guiScaledWidth, it.window.guiScaledHeight) }
            context.waitTicks(20)

            command("timer start")
            context.waitFor { TimerHud.state?.running == true }
            context.waitTicks(30)
            check(TimerHud.time >= 1000, "the plate counts on by itself: ${TimerHud.time}")
            context.takeScreenshot("timer-hud")
            server.runCommand("title @a actionbar \"Action bar message\"")
            context.waitTicks(5)
            context.takeScreenshot("timer-hud-actionbar")

            command("timer pause")
            command("timer time set 5s")
            command("timer direction down")
            command("timer start")
            context.waitTicks(10)
            context.takeScreenshot("timer-hud-critical")
            context.waitFor { TimerHud.state?.running == false }
            checkEquals(0L, TimerHud.time, "countdown ends at 0")
            command("timer direction up")

            // The end of the run: a card above the crosshair and a chat message with sprites
            val spectate = TimerConfig.rules.specOnDeath
            command("timer rule specOnDeath false")
            command("timer goal wither true")
            command("timer start")
            context.waitFor { TimerHud.state?.running == true }
            // Peaceful removes the wither right away
            val difficulty = context.computeOnClient<String, Exception> { it.singleplayerServer!!.worldData.difficulty.serializedName }
            server.runCommand("difficulty easy")
            server.runCommand("execute as @p at @s run summon wither ~ ~ ~6 {NoAI:1b}")
            server.runCommand("kill @e[type=wither]")
            server.runCommand("difficulty $difficulty")
            context.waitFor { TimerResults.showing }
            check(TimerResults.result?.success == true, "killed wither ends the run")
            context.waitTicks(10)
            context.takeScreenshot("timer-result-success")
            command("timer goal wither false")
            command("timer goal playerDeath true")
            command("timer start")
            context.waitFor { TimerHud.state?.running == true }
            server.runCommand("kill @a")
            context.waitFor { TimerResults.result?.success == false }
            context.waitTicks(5)
            check(!TimerResults.showing, "the card waits for the death screen")
            context.runOnClient<Exception> {
                it.player!!.respawn()
                it.gui.setScreen(null)
            }
            context.waitFor { TimerResults.showing }
            context.waitTicks(10)
            context.takeScreenshot("timer-result-fail")
            command("timer goal playerDeath false")
            command("timer rule specOnDeath $spectate")
            context.waitFor({ TimerResults.result == null }, 200)

            command("timer")
            context.waitForScreen(TimerScreen::class.java)
            context.waitTicks(5)
            context.takeScreenshot("timer-menu")
            context.runOnClient<Exception> {
                check(TimerMenu.memory.collapsed == setOf("designs", "rules", "goals"), "only the first group starts open")
                TimerMenu.memory.collapsed.clear()
            }
            reinit()
            context.runOnClient<Exception> { TimerMenu.memory.personal = true }
            reinit()
            context.takeScreenshot("timer-menu-personal")
            context.runOnClient<Exception> {
                TimerMenu.memory.personal = false
                MenuThemes.select(MenuThemes.DARK)
            }
            reinit()
            context.takeScreenshot("timer-menu-dark")
            context.runOnClient<Exception> { MenuThemes.select(MenuThemes.VANILLA) }
            reinit()

            // A new design is saved for everyone and used by the timer of the open tab
            context.runOnClient<Exception> { (it.gui.screen() as TimerScreen).edit(null) }
            context.waitForScreen(DesignScreen::class.java)
            context.waitTicks(3)
            context.takeScreenshot("timer-editor")
            context.runOnClient<Exception> { (it.gui.screen() as DesignScreen).switchMode() }
            context.waitTicks(3)
            context.takeScreenshot("timer-editor-advanced")
            context.runOnClient<Exception> { (it.gui.screen() as DesignScreen).switchMode() }
            context.waitTicks(3)
            context.runOnClient<Exception> { (it.gui.screen() as DesignScreen).save() }
            context.waitForScreen(TimerScreen::class.java)
            context.waitFor { TimerMenu.state.designs.any { !it.preset && it.editable } }
            val id = context.computeOnClient<String, Exception> { TimerMenu.state.designs.first { !it.preset }.id }
            context.waitFor { TimerSession.current?.global?.designId?.toString() == id }
            check(TimerConfig.designs.keys.any { it.toString() == id }, "design saved on the server")
            context.runOnClient<Exception> { TimerMenu.memory.collapsed += "timer" }
            reinit()
            context.takeScreenshot("timer-menu-designs")
            context.runOnClient<Exception> { TimerMenu.memory.collapsed.clear() }

            context.runOnClient<Exception> { TimerMenu.send(TimerAction.DELETE_DESIGN, false, id) }
            context.waitFor { TimerSession.current?.global?.designId == TimerPresets.CLASSIC.uuid }
            check(TimerConfig.designs.keys.none { it.toString() == id }, "design deleted")
            context.runOnClient<Exception> { Minecraft.getInstance().gui.setScreen(null) }
            command("timer reset")
        }
    }
}
