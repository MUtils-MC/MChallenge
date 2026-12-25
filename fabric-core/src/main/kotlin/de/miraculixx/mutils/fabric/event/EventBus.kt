package de.miraculixx.mutils.fabric.event

import de.miraculixx.mutils.fabric.logger
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.reflect.KClass

interface GameEvent

interface Cancellable {
    var cancelled: Boolean
}

class Listener<T : GameEvent>(private val bus: EventBus, internal val type: KClass<T>, internal val handler: (T) -> Unit) {
    fun register() = bus.add(this)
    fun unregister() = bus.remove(this)
}

/** Fabric listeners can not be removed, so every Fabric event is hooked once and passed on from here */
class EventBus {
    private val listeners = HashMap<KClass<*>, CopyOnWriteArrayList<Listener<*>>>()

    inline fun <reified T : GameEvent> listen(register: Boolean = true, noinline handler: (T) -> Unit) =
        Listener(this, T::class, handler).also { if (register) it.register() }

    inline fun <reified T : GameEvent> has() = has(T::class)

    fun has(type: KClass<out GameEvent>) = !listeners[type].isNullOrEmpty()

    fun <T : GameEvent> call(event: T): T {
        @Suppress("UNCHECKED_CAST")
        listeners[event::class]?.forEach {
            try {
                (it as Listener<T>).handler(event)
            } catch (e: Exception) {
                logger.error("Listener for ${event::class.simpleName} failed", e)
            }
        }
        return event
    }

    internal fun add(listener: Listener<*>) {
        listeners.getOrPut(listener.type) { CopyOnWriteArrayList() }.addIfAbsent(listener)
    }

    internal fun remove(listener: Listener<*>) {
        listeners[listener.type]?.remove(listener)
    }
}
