package de.miraculixx.mutils.fabric.network

import de.miraculixx.mutils.fabric.ServerScope
import de.miraculixx.mutils.fabric.logger
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import net.fabricmc.fabric.api.event.Event
import net.fabricmc.fabric.api.networking.v1.*
import net.minecraft.network.protocol.Packet
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.network.ConfigurationTask
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Consumer

/** A named message type, [id] is "mod:name" */
class Channel<T>(val id: String, val serializer: KSerializer<T>)

object CoreNetwork {
    const val PROTOCOL = 1
    val json = Json { ignoreUnknownKeys = true }

    /** Tells the client the session number it has to answer with */
    val SESSION = Channel("mutils:session", kotlinx.serialization.serializer<Int>())

    private val EARLY = Identifier.fromNamespaceAndPath("mutils", "early")
    private val versions = ConcurrentHashMap<UUID, HelloAnswerPayload>()
    private val handlers = HashMap<String, (ServerPlayer, ByteArray) -> Unit>()

    /** @return the mod version of the player, null without the mod or with an incompatible version */
    fun modVersion(player: ServerPlayer) = versions[player.uuid]?.takeIf { it.protocol == PROTOCOL }?.version
    fun hasMod(player: ServerPlayer) = modVersion(player) != null && ServerPlayNetworking.canSend(player, ServerMessage.TYPE)

    /** Does nothing for players without the mod */
    fun <T> send(player: ServerPlayer, channel: Channel<T>, value: T) {
        if (!hasMod(player)) return
        val session = ServerScope.of(player.level().server)?.sessionId ?: return
        ServerPlayNetworking.send(player, ServerMessage(session, channel.id, encode(channel, value)))
    }

    /** Called on the server thread. Only call this while the mod starts */
    fun <T> receive(channel: Channel<T>, handler: (ServerPlayer, T) -> Unit) {
        handlers[channel.id] = { player, data -> handler(player, decode(channel, data)) }
    }

    fun <T> encode(channel: Channel<T>, value: T) = json.encodeToString(channel.serializer, value).encodeToByteArray()
    fun <T> decode(channel: Channel<T>, data: ByteArray) = json.decodeFromString(channel.serializer, data.decodeToString())

    internal fun register() {
        PayloadTypeRegistry.clientboundConfiguration().register(HelloPayload.TYPE, HelloPayload.CODEC)
        PayloadTypeRegistry.serverboundConfiguration().register(HelloAnswerPayload.TYPE, HelloAnswerPayload.CODEC)
        PayloadTypeRegistry.clientboundPlay().registerLarge(ServerMessage.TYPE, ServerMessage.CODEC, ServerMessage.MAX_SIZE)
        PayloadTypeRegistry.serverboundPlay().register(ClientMessage.TYPE, ClientMessage.CODEC)

        ServerConfigurationConnectionEvents.CONFIGURE.register { listener, _ ->
            versions.remove(listener.owner.id)
            if (ServerConfigurationNetworking.canSend(listener, HelloPayload.TYPE)) listener.addTask(HelloTask)
        }
        ServerConfigurationNetworking.registerGlobalReceiver(HelloAnswerPayload.TYPE) { answer, ctx ->
            val owner = ctx.packetListener().owner
            versions[owner.id] = answer
            if (answer.protocol != PROTOCOL) logger.warn("${owner.name} uses incompatible mod version ${answer.version}, treated as a player without the mod")
            ctx.packetListener().completeTask(HelloTask.type())
        }
        ServerPlayConnectionEvents.JOIN.apply {
            addPhaseOrdering(EARLY, Event.DEFAULT_PHASE)
            register(EARLY) { listener, _, server -> ServerScope.of(server)?.let { send(listener.player, SESSION, it.sessionId) } }
        }
        ServerPlayConnectionEvents.DISCONNECT.register { listener, server ->
            if (server.playerList.getPlayer(listener.player.uuid).let { it == null || it === listener.player }) versions.remove(listener.player.uuid)
        }
        ServerPlayNetworking.registerGlobalReceiver(ClientMessage.TYPE) { msg, ctx ->
            if (msg.session != ServerScope.of(ctx.server())?.sessionId) return@registerGlobalReceiver
            try {
                handlers[msg.channel]?.invoke(ctx.player(), msg.data)
            } catch (e: Exception) {
                logger.warn("Skipped broken packet ${msg.channel} from ${ctx.player().plainTextName}", e)
            }
        }
    }

    private object HelloTask : ConfigurationTask {
        private val TYPE = ConfigurationTask.Type("mutils:hello")
        override fun type() = TYPE
        override fun start(connection: Consumer<Packet<*>>) = connection.accept(ServerConfigurationNetworking.createClientboundPacket(HelloPayload(PROTOCOL)))
    }
}
