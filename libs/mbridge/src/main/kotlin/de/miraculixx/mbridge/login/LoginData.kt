package de.miraculixx.mbridge.login

import de.miraculixx.mbridge.data.UUIDSerializer
import kotlinx.serialization.Serializable
import java.util.*

@Serializable
data class LoginCode(val code: String)

@Serializable
internal data class VerifyRequest(val code: String, val name: String)

/** @param expires unix time in seconds */
@Serializable
data class LoginToken(
    val token: String,
    val uuid: @Serializable(with = UUIDSerializer::class) UUID,
    val name: String,
    val premium: Boolean,
    val expires: Long
) {
    val valid get() = expires > System.currentTimeMillis() / 1000

    // The token must never end up in a log
    override fun toString() = "LoginToken($name, $uuid, premium=$premium)"
}

sealed interface LoginResult<out T> {
    data class Success<T>(val value: T) : LoginResult<T>

    /** The API answered, but said no */
    data class Rejected(val status: Int) : LoginResult<Nothing>
    data object Unreachable : LoginResult<Nothing>
}
