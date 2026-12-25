@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.worldChanging

import de.miraculixx.mchallenge.fabric.client.ClientChallenges
import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.client.mods.worldChanging.LowVisionClient
import de.miraculixx.mchallenge.fabric.client.mods.worldChanging.LowVisionScreen
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import de.miraculixx.mutils.fabric.client.render.HiddenBlocks
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.core.BlockPos
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import java.awt.Color
import javax.imageio.ImageIO

/**
 * Hidden blocks, World Decay and Low Vision. Run once more with `-Psodium` to test with Sodium.
 * The player looks at a wall of dirt that fills whole chunk sections, with gold behind it.
 */
object WorldChangingTests : ChallengeTestGroup(Challenges.WORLD_DECAY, Challenges.LOW_VISION) {
    override fun client(test: ChallengeTestContext) = Run(test).run()
}

private class Run(private val test: ChallengeTestContext) {
    private val context = test.context
    private val server = test.server
    private val renderer = if (FabricLoader.getInstance().isModLoaded("sodium")) "sodium" else "vanilla"

    fun run() {
        server.runOnServer<Exception> { s ->
            val level = s.overworld()
            for (x in -24..23) for (y in 80..127) {
                for (z in 0..31) level.setBlock(BlockPos(x, y, z), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS)
                level.setBlock(BlockPos(x, y, 32), Blocks.GOLD_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS)
            }
            level.setBlock(BlockPos(0, 100, -5), Blocks.GLASS.defaultBlockState(), Block.UPDATE_CLIENTS)
        }
        server.runCommand("gamemode creative @a")
        server.runCommand("tp @a 0.5 101 -4.5 0 0")
        test.hud(false)
        try {
            hiddenBlocks()
            worldDecay()
            lowVision()
        } finally {
            test.hud(true)
        }
    }

    private fun hiddenBlocks() {
        view("scene", gold = false)
        context.runOnClient<Exception> { HiddenBlocks.set("test", setOf(Blocks.DIRT)) }
        view("hidden", gold = true)
        context.runOnClient<Exception> { HiddenBlocks.remove("test") }
        view("shown", gold = false)
    }

    private fun worldDecay() {
        test.start(Challenges.WORLD_DECAY, "steps" to 3, "delay" to 1)
        context.waitFor { HiddenBlocks.isActive() }
        // The ground stays for the first half
        check(!hidden(Blocks.DIRT), "ground hidden in the first step")
        context.waitFor({ hidden(Blocks.DIRT) && hidden(Blocks.GOLD_BLOCK) }, 200)
        check(!hidden(Blocks.LAVA) && !hidden(Blocks.BEDROCK), "lava or bedrock hidden")
        checkEquals(Cue.LOSS, ClientDisplays.lastCue?.cue, "cue")
        test.hud(true)
        context.waitTicks(20)
        context.takeScreenshot("$renderer-world-decay")
        test.hud(false)
        stop()
        view("after-decay", gold = false)
    }

    private fun lowVision() {
        test.start(Challenges.LOW_VISION, "amount" to 2)
        context.waitForScreen(LowVisionScreen::class.java)
        context.waitTicks(5)
        context.takeScreenshot("$renderer-low-vision")
        check(hidden(Blocks.DIRT) && hidden(Blocks.GOLD_BLOCK) && !hidden(Blocks.LAVA), "everything is hidden before choosing")
        fun client() = ClientChallenges.running[Challenges.LOW_VISION.name] as LowVisionClient

        context.runOnClient<Exception> {
            client().selected.add(Items.GOLD_BLOCK)
            client().confirm()
        }
        context.waitTicks(10)
        check(!client().done, "accepted less blocks than the amount")

        context.runOnClient<Exception> { client().selected.add(Items.GLASS) }
        context.waitTicks(2)
        context.clickScreenButton("Confirm")
        context.waitFor { client().done && it.gui.screen() == null }
        check(hidden(Blocks.DIRT) && !hidden(Blocks.GOLD_BLOCK) && !hidden(Blocks.GLASS), "visible blocks after choosing")
        view("low-vision-chosen", gold = true)
        stop()
    }

    private fun hidden(block: Block) = context.computeOnClient<Boolean, Exception> { HiddenBlocks.isHidden(block) }

    private fun stop() {
        test.stop()
        context.waitFor { !HiddenBlocks.isActive() }
    }

    /** Gold has to be bright, so this also checks the light of faces next to hidden blocks */
    private fun view(name: String, gold: Boolean) {
        var color = Color.BLACK
        repeat(30) {
            context.waitTicks(10)
            color = sample(context.takeScreenshot("$renderer-$name").toFile())
            if (isGold(color) == gold) return
        }
        check(false, "$renderer $name: expected ${if (gold) "gold" else "dirt"} but saw $color")
    }

    // Next to the crosshair
    private fun sample(file: java.io.File): Color {
        val image = ImageIO.read(file)
        val cx = image.width / 2 + image.width / 10
        val cy = image.height / 2
        var r = 0
        var g = 0
        var b = 0
        for (x in cx - 4..cx + 4) for (y in cy - 4..cy + 4) {
            val c = Color(image.getRGB(x, y))
            r += c.red
            g += c.green
            b += c.blue
        }
        return Color(r / 81, g / 81, b / 81)
    }

    // Fog makes it duller with distance, unlit gold would be almost black
    private fun isGold(color: Color) = color.green > 90 && color.green > color.blue * 1.8
}
