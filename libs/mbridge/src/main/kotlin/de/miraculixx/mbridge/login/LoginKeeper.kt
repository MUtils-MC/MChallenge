package de.miraculixx.mbridge.login

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.File
import java.util.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * Holds the token of a server or singleplayer world and renews it.
 * If the API is unreachable, the current token keeps working until it expires.
 */
class LoginKeeper(
    private val login: MinecraftLogin,
    private val file: File,
    private val onChange: (premium: Boolean) -> Unit
) {
    private val mutex = Mutex()
    private var lastPremium = false

    @Volatile
    private var token: LoginToken? = runCatching { Json.decodeFromString<LoginToken>(file.readText()) }.getOrNull()

    val account get() = token?.takeIf { it.valid }
    val premium get() = account?.premium == true

    /** Takes over a token received from a client. It is checked with the API first, the client is not trusted */
    suspend fun accept(new: String): LoginResult<LoginToken> = mutex.withLock {
        login.renew(new).also { if (it is LoginResult.Success) update(it.value) }
    }

    suspend fun renew() = mutex.withLock {
        token?.let {
            when (val result = login.renew(it.token)) {
                is LoginResult.Success -> update(result.value)
                is LoginResult.Rejected -> update(null)
                LoginResult.Unreachable -> notifyChange()
            }
        }
        Unit
    }

    /** Forgets the saved account if it belongs to someone else, used when a singleplayer world is opened */
    suspend fun keepOnly(owner: UUID) = mutex.withLock { if (token != null && token?.uuid != owner) update(null) }

    suspend fun logout() = mutex.withLock {
        token?.let { login.logout(it.token) }
        update(null)
    }

    fun start(scope: CoroutineScope, interval: Duration = 1.hours) = scope.launch {
        while (true) {
            renew()
            delay(interval)
        }
    }

    private fun update(new: LoginToken?) {
        token = new
        if (new == null) file.delete()
        else {
            file.absoluteFile.parentFile.mkdirs()
            file.writeText(Json.encodeToString(new))
        }
        notifyChange()
    }

    private fun notifyChange() {
        if (premium == lastPremium) return
        lastPremium = premium
        onChange(premium)
    }
}
