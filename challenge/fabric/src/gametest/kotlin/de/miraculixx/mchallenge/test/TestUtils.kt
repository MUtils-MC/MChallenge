package de.miraculixx.mchallenge.test

import com.mojang.authlib.GameProfile
import com.sun.net.httpserver.HttpServer
import de.miraculixx.mutils.fabric.ServerScope
import de.miraculixx.mutils.fabric.event.Cancellable
import de.miraculixx.mutils.fabric.event.GameEvent
import io.netty.channel.embedded.EmbeddedChannel
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.network.Connection
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.PacketFlow
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.network.CommonListenerCookie
import net.minecraft.world.level.GameType
import net.minecraft.world.phys.Vec3
import java.net.InetSocketAddress
import java.util.*

/** A vanilla player in survival */
fun GameTestHelper.player(name: String = "test${(0..99999).random()}", uuid: UUID = UUID.randomUUID()): ServerPlayer =
    fakePlayer(level, absoluteVec(Vec3(1.5, 1.0, 1.5)), name, uuid)

fun fakePlayer(level: ServerLevel, pos: Vec3, name: String, uuid: UUID = UUID.randomUUID()): ServerPlayer {
    val cookie = CommonListenerCookie.createInitial(GameProfile(uuid, name), false)
    val player = ServerPlayer(level.server, level, cookie.gameProfile(), cookie.clientInformation())
    val connection = Connection(PacketFlow.SERVERBOUND)
    EmbeddedChannel(connection)
    level.server.playerList.placeNewPlayer(connection, player, cookie)
    player.setGameMode(GameType.SURVIVAL)
    player.connection.handleAcceptPlayerLoad(ServerboundPlayerLoadedPacket())
    (1..5).forEach { id -> runCatching { player.acceptTeleport(id) } }
    player.connection.teleport(pos.x, pos.y, pos.z, 0f, 0f)
    player.connection.resetPosition()
    (1..5).forEach { id -> runCatching { player.acceptTeleport(id) } }
    return player
}

private fun ServerPlayer.acceptTeleport(id: Int) = connection.handleAcceptTeleportPacket(ServerboundAcceptTeleportationPacket(id, x, y, z, yRot, xRot))

fun GameTestHelper.remove(player: ServerPlayer) = level.server.playerList.remove(player)

/** Runs the action once with the event cancelled and once without */
inline fun <reified T : GameEvent> GameTestHelper.cancelling(noinline action: () -> Unit, result: (cancelled: Boolean, events: List<T>) -> Unit) =
    listOf(true, false).forEach { cancel ->
        val events = recording<T>(cancel, action)
        result(cancel, events)
    }

inline fun <reified T : GameEvent> GameTestHelper.recording(cancel: Boolean = false, noinline action: () -> Unit): List<T> {
    val events = ArrayList<T>()
    val listener = ServerScope.of(level.server)!!.events.listen<T> {
        events.add(it)
        if (cancel) (it as Cancellable).cancelled = true
    }
    try {
        action()
    } finally {
        listener.unregister()
    }
    return events
}

fun check(condition: Boolean, message: String) {
    if (!condition) throw GameTestAssertException(Component.literal(message), 0)
}

fun <T> checkEquals(expected: T, actual: T, message: String) = check(expected == actual, "$message: expected $expected but was $actual")

/** Stands in for api.mutils.net */
class FakeApi(var uuid: UUID = UUID(0, 0)) {
    var premium = true
    var status = 200
    val calls: MutableList<String> = Collections.synchronizedList(ArrayList())
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/public/minecraft/") { ex ->
            val path = ex.requestURI.path.substringAfterLast('/')
            calls += "$path ${ex.requestHeaders.getFirst("Authorization") ?: ""} ${ex.requestBody.readAllBytes().decodeToString()}".trim()
            val body = if (path == "code") """{"code":"test-code"}"""
            else """{"token":"secret-$path","uuid":"$uuid","name":"Tester","premium":$premium,"expires":${System.currentTimeMillis() / 1000 + 3600}}"""
            ex.sendResponseHeaders(status, body.length.toLong())
            ex.responseBody.use { it.write(body.toByteArray()) }
        }
        start()
    }
    val url = "http://127.0.0.1:${server.address.port}"
    fun stop() = server.stop(0)
}
