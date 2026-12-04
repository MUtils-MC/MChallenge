package de.miraculixx.mbridge.login

import de.miraculixx.mbridge.WebClient
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/** Login through the Minecraft account, see API.md */
class MinecraftLogin(private val api: String = System.getProperty("mutils.api", "https://api.mutils.net")) {
    companion object {
        /**
         * The id the client tells Mojang it is joining. Hashed with a fixed prefix, so a code can never be the
         * id of a real server and confirming it can not be abused to join one in the players name.
         */
        fun serverId(code: String) = MessageDigest.getInstance("SHA-1")
            .digest("mutils-login:$code".toByteArray()).joinToString("") { "%02x".format(it) }
    }

    @PublishedApi
    internal val json = Json { ignoreUnknownKeys = true }

    suspend fun requestCode() = call<LoginCode>("code")
    suspend fun verify(code: String, name: String) = call<LoginToken>("verify", json.encodeToString(VerifyRequest(code, name)))
    suspend fun renew(token: String) = call<LoginToken>("renew", token = token)
    suspend fun logout(token: String) {
        WebClient.post("$api/public/minecraft/logout", "{}", token)
    }

    private suspend inline fun <reified T> call(path: String, body: String = "{}", token: String? = null): LoginResult<T> {
        val (status, answer) = WebClient.post("$api/public/minecraft/$path", body, token) ?: return LoginResult.Unreachable
        return when (status) {
            200 -> try {
                LoginResult.Success(json.decodeFromString<T>(answer))
            } catch (_: SerializationException) {
                LoginResult.Unreachable
            }
            in 400..499 if status != 429 -> LoginResult.Rejected(status)
            else -> LoginResult.Unreachable
        }
    }
}
