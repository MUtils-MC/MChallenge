package de.miraculixx.mchallenge.fabric.client

import de.miraculixx.mchallenge.fabric.network.ChallengeChannels
import de.miraculixx.mchallenge.fabric.network.ChallengeMessage
import de.miraculixx.mchallenge.fabric.network.ChallengeSync
import de.miraculixx.mutils.fabric.client.ClientNetwork
import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import org.slf4j.LoggerFactory

/** The client part of a challenge. Exists from start to stop, also while paused */
abstract class ClientChallenge(protected val ctx: ClientChallengeContext) {
    open fun start() = Unit
    open fun stop() = Unit

    /** Every client tick, not while paused */
    open fun tick() = Unit

    /** When the challenge is paused or resumed, not at the start. [ClientChallengeContext.paused] is already changed */
    open fun paused(paused: Boolean) = Unit
}

class ClientState<T> internal constructor(private val serializer: KSerializer<T>, initial: T, private val onChange: (T) -> Unit) {
    var value = initial
        private set

    internal fun receive(data: JsonElement) {
        val new = CoreNetwork.json.decodeFromJsonElement(serializer, data)
        if (new == value) return
        value = new
        onChange(new)
    }
}

/** Names and serializers have to be the same as on the server */
class ClientChallengeContext internal constructor(val id: String, private val run: Int, private val initial: Map<String, JsonElement>) {
    internal val states = HashMap<String, ClientState<*>>()
    internal val events = HashMap<String, (JsonElement) -> Unit>()
    var paused = false
        internal set

    /** A `playerState` or `globalState`. [onChange] is not called for the value at the start */
    fun <T> state(name: String, serializer: KSerializer<T>, default: T, onChange: (T) -> Unit = {}): ClientState<T> {
        val start = initial[name]?.let { CoreNetwork.json.decodeFromJsonElement(serializer, it) } ?: default
        return ClientState(serializer, start, onChange).also { states[name] = it }
    }

    fun <T> event(name: String, serializer: KSerializer<T>, handler: (T) -> Unit) {
        events[name] = { handler(CoreNetwork.json.decodeFromJsonElement(serializer, it)) }
    }

    fun <T> request(name: String, serializer: KSerializer<T>): (T) -> Unit = { value ->
        val data = CoreNetwork.json.encodeToJsonElement(serializer, value)
        ClientNetwork.send(ChallengeChannels.CHALLENGE_REQUEST, ChallengeMessage(id, run, name, data))
    }
}

/** Client parts by challenge name. Challenges without one are missing here */
object ClientChallenges {
    private class Running(val run: Int, val ctx: ClientChallengeContext, val challenge: ClientChallenge)

    private val logger = LoggerFactory.getLogger("MChallenge")
    private val factories = HashMap<String, (ClientChallengeContext) -> ClientChallenge>()
    private val active = LinkedHashMap<String, Running>()

    val running get() = active.mapValues { it.value.challenge }

    fun register(id: String, factory: (ClientChallengeContext) -> ClientChallenge) {
        factories[id] = factory
    }

    fun unregister(id: String) = factories.remove(id)

    internal fun register() {
        ClientNetwork.receive(ChallengeChannels.CHALLENGE_SYNC) { sync(it) }
        ClientNetwork.receive(ChallengeChannels.CHALLENGE_STOP) { stop(it) }
        ClientNetwork.receive(ChallengeChannels.CHALLENGE_STATE) { msg -> find(msg)?.states?.get(msg.name)?.receive(msg.data) }
        ClientNetwork.receive(ChallengeChannels.CHALLENGE_EVENT) { msg -> find(msg)?.events?.get(msg.name)?.invoke(msg.data) }
        ClientPlayConnectionEvents.DISCONNECT.register { _, client -> client.execute { active.keys.toList().forEach { stop(it) } } }
        ClientTickEvents.END_LEVEL_TICK.register { active.values.toList().forEach { if (!it.ctx.paused) guard(it.ctx.id) { it.challenge.tick() } } }
    }

    private fun find(msg: ChallengeMessage) = active[msg.id]?.takeIf { it.run == msg.run }?.ctx

    private fun sync(msg: ChallengeSync) {
        val current = active[msg.id]
        if (current?.run == msg.run) {
            if (current.ctx.paused != msg.paused) {
                current.ctx.paused = msg.paused
                guard(msg.id) { current.challenge.paused(msg.paused) }
            }
            msg.states.forEach { (name, data) -> guard(msg.id) { current.ctx.states[name]?.receive(data) } }
            return
        }
        stop(msg.id)
        val factory = factories[msg.id] ?: return
        val ctx = ClientChallengeContext(msg.id, msg.run, msg.states).apply { paused = msg.paused }
        guard(msg.id) {
            val challenge = factory(ctx)
            active[msg.id] = Running(msg.run, ctx, challenge)
            challenge.start()
        }
    }

    private fun stop(id: String) {
        active.remove(id)?.let { guard(id) { it.challenge.stop() } }
    }

    /** One broken challenge must not take the others down */
    private fun guard(id: String, action: () -> Unit) = try {
        action()
    } catch (e: Exception) {
        logger.error("Client part of $id failed", e)
    }
}
