@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge

import de.miraculixx.mchallenge.test.ChallengeTestContext
import net.minecraft.core.BlockPos
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.phys.Vec3

/** Stone floor at y 148 to 150 over 3x3 chunks, the player in survival in the middle of chunk [chunkX] 0, also the spawn point */
class Arena(private val test: ChallengeTestContext, chunkX: Int) {
    val chunk = ChunkPos(chunkX, 0)
    val floor = 150
    val center = BlockPos(chunk.minBlockX + 8, floor + 1, chunk.minBlockZ + 8)

    init {
        val server = test.server
        listOf("immediate_respawn true", "spawn_mobs false", "advance_time false", "advance_weather false").forEach { server.runCommand("gamerule $it") }
        server.runCommand("time set day")
        server.runCommand("gamemode survival @a")
        tp(center, 0f, 30f)
        test.context.waitTicks(10)
        val x0 = chunk.minBlockX - 16
        val z0 = chunk.minBlockZ - 16
        server.runCommand("fill $x0 ${floor - 2} $z0 ${x0 + 47} $floor ${z0 + 47} stone")
        server.runCommand("fill $x0 ${floor + 1} $z0 ${x0 + 47} ${floor + 12} ${z0 + 47} air")
        server.runCommand("kill @e[type=!player]")
        server.runCommand("spawnpoint @a ${center.x} ${center.y} ${center.z}")
        // The player fell while the floor was missing
        tp(center, 0f, 30f)
        test.context.waitTicks(5)
        heal()
        test.context.waitTicks(5)
    }

    fun at(dx: Int, dy: Int, dz: Int): BlockPos = center.offset(dx, dy, dz)

    /** Waits until the client took it, the server ignores moves before that */
    fun tp(pos: BlockPos, yaw: Float = 0f, pitch: Float = 30f) {
        test.server.runCommand("tp @a ${pos.x + 0.5} ${pos.y} ${pos.z + 0.5} $yaw $pitch")
        test.context.waitTicks(4)
    }

    fun heal() = test.player {
        it.health = it.maxHealth
        it.inventory.clearContent()
        it.foodData.foodLevel = 20
        it.deltaMovement = Vec3.ZERO
        it.fallDistance = 0.0
        it.removeAllEffects()
    }

    /** Moves the own player on the client, so the server gets real move packets */
    fun walk(dx: Double, dz: Double, steps: Int = 1) = repeat(steps) {
        test.context.runOnClient<Exception> { client -> client.player!!.let { it.setPos(it.x + dx, it.y, it.z + dz) } }
        test.context.waitTicks(2)
    }
}
