@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.worldChanging

import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import de.miraculixx.mutils.fabric.mixin.EnderDragonFightAccessor
import net.minecraft.world.entity.boss.enderdragon.EndCrystal
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.Portal
import net.minecraft.world.phys.AABB

/** Nether, then end, then the dragon in the overworld */
object DimSwapTests : ChallengeTestGroup(Challenges.DIM_SWAP) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 116)
        test.start(Challenges.DIM_SWAP, "starter" to true)
        test.server.waitFor({ it.playerList.players.first().level().dimension() == Level.NETHER }, 100)
        check(test.player { it.inventory.countItem(Items.WOODEN_PICKAXE) == 1 }, "no starter pickaxe")
        val crystals = test.server.computeOnServer<Int, Exception> { it.overworld().getEntitiesOfClass(EndCrystal::class.java, AABB.ofSize(net.minecraft.world.phys.Vec3.ZERO, 120.0, 600.0, 120.0)).size }
        checkEquals(10, crystals, "crystals around the overworld spawn")
        check(test.server.computeOnServer<Boolean, Exception> { (it.getLevel(Level.END)!!.dragonFight as EnderDragonFightAccessor).`mutils$dragonKilled`() }, "end fight still waits for a dragon")

        val (toEnd, z) = test.player { p ->
            val t = (Blocks.NETHER_PORTAL as Portal).getPortalDestination(p.level(), p, p.blockPosition())!!
            t.newLevel().dimension() to t.position().z
        }
        checkEquals(Level.END to 1130.5, toEnd to z, "nether portal")
        val toOverworld = test.player { p ->
            val end = p.level().server.getLevel(Level.END)!!
            val t = (Blocks.END_PORTAL as Portal).getPortalDestination(end, p, p.blockPosition())!!
            p.teleport(t)
            t.newLevel().dimension()
        }
        checkEquals(Level.OVERWORLD, toOverworld, "end exit portal")
        checkEquals(Level.NETHER, test.player { it.respawnConfig?.respawnData?.dimension() }, "respawn point")
        val dragons = test.server.computeOnServer<Int, Exception> { it.overworld().getEntitiesOfClass(EnderDragon::class.java, AABB.ofSize(net.minecraft.world.phys.Vec3.ZERO, 200.0, 800.0, 200.0)).size }
        checkEquals(1, dragons, "dragons in the overworld")
        test.context.waitTicks(60)
        test.context.takeScreenshot("dim-swap-arena")
        test.stop()
        check(test.server.computeOnServer<Boolean, Exception> { !(it.getLevel(Level.END)!!.dragonFight as EnderDragonFightAccessor).`mutils$dragonKilled`() }, "end fight not restored")
        check(test.player { it.respawnConfig?.respawnData?.dimension() != Level.NETHER }, "nether respawn point left after stop")
        test.server.runCommand("kill @e[type=ender_dragon]")
        test.server.runCommand("execute in minecraft:overworld run tp @a ${arena.center.x} ${arena.center.y} ${arena.center.z}")
        test.context.waitTicks(20)
        arena.heal()
    }
}
