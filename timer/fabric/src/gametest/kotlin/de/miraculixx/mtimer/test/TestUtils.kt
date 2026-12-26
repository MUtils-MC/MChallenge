package de.miraculixx.mtimer.test

import com.mojang.authlib.GameProfile
import io.netty.channel.embedded.EmbeddedChannel
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.network.Connection
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.PacketFlow
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.network.CommonListenerCookie
import net.minecraft.world.level.GameType
import java.util.*

/** A vanilla player in survival, without the mod */
fun GameTestHelper.player(name: String = "test${(0..99999).random()}", uuid: UUID = UUID.randomUUID()): ServerPlayer {
    val cookie = CommonListenerCookie.createInitial(GameProfile(uuid, name), false)
    val player = ServerPlayer(level.server, level, cookie.gameProfile(), cookie.clientInformation())
    val connection = Connection(PacketFlow.SERVERBOUND)
    EmbeddedChannel(connection)
    level.server.playerList.placeNewPlayer(connection, player, cookie)
    player.setGameMode(GameType.SURVIVAL)
    player.connection.handleAcceptPlayerLoad(ServerboundPlayerLoadedPacket())
    val pos = absoluteVec(net.minecraft.world.phys.Vec3(1.5, 1.0, 1.5))
    player.teleportTo(pos.x, pos.y, pos.z)
    return player
}

/** Leaves with the quit event. Fabric only reports players that really logged in, so the event is called here */
fun GameTestHelper.remove(player: ServerPlayer) {
    de.miraculixx.mutils.fabric.ServerScope.of(level.server)!!.events.call(de.miraculixx.mutils.fabric.event.PlayerQuitEvent(player))
    level.server.playerList.remove(player)
}

fun GameTestHelper.run(command: String) = level.server.commands.performPrefixedCommand(level.server.createCommandSourceStack(level), command)

fun check(condition: Boolean, message: String) {
    if (!condition) throw GameTestAssertException(Component.literal(message), 0)
}

fun <T> checkEquals(expected: T, actual: T, message: String) = check(expected == actual, "$message: expected $expected but was $actual")
