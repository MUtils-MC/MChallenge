package de.miraculixx.mutils.fabric.network

import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.Identifier

private fun <T : CustomPacketPayload> type(id: String) = CustomPacketPayload.Type<T>(Identifier.fromNamespaceAndPath("mutils", id))

/** Server -> client, before the player enters */
class HelloPayload(val protocol: Int) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = type<HelloPayload>("hello")
        val CODEC: StreamCodec<FriendlyByteBuf, HelloPayload> = StreamCodec.of({ b, p -> b.writeVarInt(p.protocol) }, { HelloPayload(it.readVarInt()) })
    }
}

/** The answer to [HelloPayload] */
class HelloAnswerPayload(val protocol: Int, val version: String) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = type<HelloAnswerPayload>("hello_answer")
        val CODEC: StreamCodec<FriendlyByteBuf, HelloAnswerPayload> = StreamCodec.of(
            { b, p -> b.writeVarInt(p.protocol).writeUtf(p.version, 64) },
            { HelloAnswerPayload(it.readVarInt(), it.readUtf(64)) }
        )
    }
}

class ServerMessage(val session: Int, val channel: String, val data: ByteArray) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        const val MAX_SIZE = 1 shl 22
        val TYPE = type<ServerMessage>("to_client")
        val CODEC = messageCodec(MAX_SIZE, { it.session }, { it.channel }, { it.data }, ::ServerMessage)
    }
}

class ClientMessage(val session: Int, val channel: String, val data: ByteArray) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        const val MAX_SIZE = 30_000
        val TYPE = type<ClientMessage>("to_server")
        val CODEC = messageCodec(MAX_SIZE, { it.session }, { it.channel }, { it.data }, ::ClientMessage)
    }
}

private fun <T : CustomPacketPayload> messageCodec(
    max: Int, session: (T) -> Int, channel: (T) -> String, data: (T) -> ByteArray, create: (Int, String, ByteArray) -> T
): StreamCodec<FriendlyByteBuf, T> = StreamCodec.of(
    { b, p ->
        b.writeVarInt(session(p))
        b.writeUtf(channel(p), 128)
        b.writeByteArray(data(p))
    },
    { create(it.readVarInt(), it.readUtf(128), it.readByteArray(max)) }
)
