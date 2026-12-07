package de.miraculixx.mutils.fabric.client

import de.miraculixx.mutils.fabric.client.render.EntityMarks
import de.miraculixx.mutils.fabric.client.render.GhostBlocks
import de.miraculixx.mutils.fabric.client.render.HiddenBlocks
import de.miraculixx.mutils.fabric.client.render.ItemMarks
import de.miraculixx.mutils.fabric.client.render.WorldMarks
import de.miraculixx.mutils.fabric.client.ui.MenuThemes
import de.miraculixx.mutils.fabric.network.*
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.fabricmc.loader.api.FabricLoader
import org.slf4j.LoggerFactory

object ClientNetwork {
    private val logger = LoggerFactory.getLogger("MUtils")
    private val handlers = HashMap<String, (ByteArray) -> Unit>()

    /** 0 if the server does not have the mod */
    var session = 0
        private set

    /** Called on the client thread. Only call this while the mod starts */
    fun <T> receive(channel: Channel<T>, handler: (T) -> Unit) {
        handlers[channel.id] = { handler(CoreNetwork.decode(channel, it)) }
    }

    /** Does nothing if the server does not have the mod */
    fun <T> send(channel: Channel<T>, value: T) {
        if (session == 0 || !ClientPlayNetworking.canSend(ClientMessage.TYPE)) return
        ClientPlayNetworking.send(ClientMessage(session, channel.id, CoreNetwork.encode(channel, value)))
    }

    internal fun register() {
        ClientConfigurationNetworking.registerGlobalReceiver(HelloPayload.TYPE) { _, ctx ->
            val version = FabricLoader.getInstance().getModContainer("mutils_fabric_core").get().metadata.version.friendlyString
            ctx.responseSender().sendPacket(HelloAnswerPayload(CoreNetwork.PROTOCOL, version.take(64)))
        }
        ClientPlayNetworking.registerGlobalReceiver(ServerMessage.TYPE) { msg, _ ->
            if (msg.channel == CoreNetwork.SESSION.id) session = msg.session
            if (msg.session != session) return@registerGlobalReceiver
            try {
                handlers[msg.channel]?.invoke(msg.data)
            } catch (e: Exception) {
                logger.warn("Skipped broken packet ${msg.channel}", e)
            }
        }
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ -> session = 0 }
    }
}

object FabricCoreClient : ClientModInitializer {
    override fun onInitializeClient() {
        ClientNetwork.register()
        HiddenBlocks.register()
        GhostBlocks.register()
        WorldMarks.register()
        EntityMarks.register()
        ItemMarks.register()
        MenuThemes.load()
    }
}
