package de.miraculixx.mchallenge.fabric.network

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mutils.fabric.network.Channel
import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import net.minecraft.server.level.ServerPlayer
import java.util.*

/** Everything the client needs to know, also after a rejoin or respawn */
@Serializable
data class ChallengeSync(val id: String, val run: Int, val paused: Boolean, val states: Map<String, JsonElement>)

/** @param run changes with every start, so leftovers from a stopped challenge are ignored */
@Serializable
data class ChallengeMessage(val id: String, val run: Int, val name: String, val data: JsonElement)

/** A value the client always knows */
abstract class SyncedState<T> internal constructor(
    private val network: ChallengeNetwork, private val name: String, private val serializer: KSerializer<T>
) {
    protected fun send(player: ServerPlayer) = network.send(player, ChallengeChannels.CHALLENGE_STATE, name, json(player))
    protected abstract fun of(player: ServerPlayer): T
    internal fun json(player: ServerPlayer) = CoreNetwork.json.encodeToJsonElement(serializer, of(player))
}

class GlobalState<T> internal constructor(
    private val network: ChallengeNetwork, name: String, serializer: KSerializer<T>, initial: T
) : SyncedState<T>(network, name, serializer) {
    var value = initial
        set(new) {
            if (field == new) return
            field = new
            network.players.forEach { send(it) }
        }

    override fun of(player: ServerPlayer) = value
}

/** Kept when the player leaves */
class PlayerState<T> internal constructor(
    network: ChallengeNetwork, name: String, serializer: KSerializer<T>, private val initial: T
) : SyncedState<T>(network, name, serializer) {
    private val values = HashMap<UUID, T>()

    operator fun get(player: ServerPlayer) = values.getOrDefault(player.uuid, initial)
    operator fun set(player: ServerPlayer, value: T) {
        if (get(player) == value) return
        values[player.uuid] = value
        send(player)
    }

    override fun of(player: ServerPlayer) = get(player)
}

/** Something that happens once. Lost if the challenge is not running yet */
class ChallengeEvent<T> internal constructor(private val network: ChallengeNetwork, private val name: String, private val serializer: KSerializer<T>) {
    fun send(player: ServerPlayer, value: T) =
        network.send(player, ChallengeChannels.CHALLENGE_EVENT, name, CoreNetwork.json.encodeToJsonElement(serializer, value))

    fun sendAll(value: T) = network.players.forEach { send(it, value) }
}

/** The connection of one challenge to its client part */
class ChallengeNetwork internal constructor(private val ctx: ChallengeContext, private val run: Int) {
    private val id = ctx.challenge.name
    private val states = LinkedHashMap<String, SyncedState<*>>()
    private val requests = HashMap<String, (ServerPlayer, JsonElement) -> Unit>()
    private var open = false

    internal val players get() = ctx.players

    internal fun <T> globalState(name: String, serializer: KSerializer<T>, initial: T) =
        GlobalState(this, name, serializer, initial).also { states[name] = it }

    internal fun <T> playerState(name: String, serializer: KSerializer<T>, initial: T) =
        PlayerState(this, name, serializer, initial).also { states[name] = it }

    internal fun <T> event(name: String, serializer: KSerializer<T>) = ChallengeEvent(this, name, serializer)

    internal fun <T> request(name: String, serializer: KSerializer<T>, handler: (ServerPlayer, T) -> Unit) {
        requests[name] = { player, data -> handler(player, CoreNetwork.json.decodeFromJsonElement(serializer, data)) }
    }

    internal fun send(player: ServerPlayer, channel: Channel<ChallengeMessage>, name: String, data: JsonElement) {
        if (open) CoreNetwork.send(player, channel, ChallengeMessage(id, run, name, data))
    }

    internal fun syncAll() {
        open = true
        players.forEach { sync(it) }
    }

    internal fun sync(player: ServerPlayer) {
        if (!open || !CoreNetwork.hasMod(player)) return
        CoreNetwork.send(player, ChallengeChannels.CHALLENGE_SYNC, ChallengeSync(id, run, !ctx.running, states.mapValues { it.value.json(player) }))
    }

    internal fun close() {
        if (!open) return
        open = false
        players.forEach { CoreNetwork.send(it, ChallengeChannels.CHALLENGE_STOP, id) }
    }

    internal fun receive(player: ServerPlayer, message: ChallengeMessage) {
        if (open && ctx.running && message.id == id && message.run == run) requests[message.name]?.invoke(player, message.data)
    }

    companion object {
        internal fun register() = CoreNetwork.receive(ChallengeChannels.CHALLENGE_REQUEST) { player, message ->
            ChallengeSession.of(player.level().server)?.contexts?.forEach { it.network.receive(player, message) }
        }
    }
}
