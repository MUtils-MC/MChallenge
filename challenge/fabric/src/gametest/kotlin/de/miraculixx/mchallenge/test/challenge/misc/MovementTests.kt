@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.misc

import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.decoration.Mannequin
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.AABB

/** Ways to move that the challenge gives: checkpoints to travel back, a rocket */
object MovementTests : ChallengeTestGroup(Challenges.CHECKPOINTS, Challenges.ROCKET) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 72)
        checkpoints(test, arena)
        rocket(test, arena)
    }

    private fun ServerPlayer.swap() =
        connection.handlePlayerAction(ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN))

    private fun ghosts(test: ChallengeTestContext, arena: Arena) =
        test.server.computeOnServer<Int, Exception> { it.overworld().getEntitiesOfClass(Mannequin::class.java, AABB(arena.center).inflate(10.0)).size }

    private fun checkpoints(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.CHECKPOINTS)
        val floor = arena.at(2, -1, 0)
        test.player { it.swap() }
        checkEquals(1, ghosts(test, arena), "ghosts")
        test.context.waitTicks(10)
        test.context.takeScreenshot("checkpoint")
        test.player { player ->
            player.gameMode.destroyBlock(floor)
            player.health = 10f
        }
        arena.walk(1.0, 0.0, 3)
        val result = test.player { player ->
            player.swap()
            Triple(player.health, player.level().getBlockState(floor).`is`(Blocks.STONE), player.blockPosition() == arena.center)
        }
        checkEquals(Triple(20f, true, true), result, "health, block, position")
        checkEquals(0, ghosts(test, arena), "ghosts after going back")
        test.stop()
        arena.heal()
    }

    private fun rocket(test: ChallengeTestContext, arena: Arena) {
        test.start(Challenges.ROCKET, "capacity" to 1)
        val start = test.player { it.y }
        test.context.runOnClient<Exception> { it.options.keyJump.setDown(true) }
        try {
            test.server.waitFor({ it.playerList.players.first().y > start + 3 }, 40)
            test.waitForCue("ROCKET.heat", Cue.HURT, 60)
        } finally {
            test.context.runOnClient<Exception> { it.options.keyJump.setDown(false) }
        }
        test.server.waitFor({ it.playerList.players.first().onGround() || !it.playerList.players.first().isAlive }, 200)
        check(test.player { it.level().getBlockState(arena.at(0, -1, 0)).`is`(Blocks.STONE) }, "explosion broke blocks")
        test.stop()
        if (!test.player { it.isAlive }) test.waitForRespawn()
        arena.tp(arena.center)
        arena.heal()
    }
}
