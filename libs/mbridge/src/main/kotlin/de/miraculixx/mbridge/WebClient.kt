package de.miraculixx.mbridge

import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.engine.cio.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import kotlinx.coroutines.CancellationException
import java.net.URI

object WebClient {
    private val client = HttpClient(CIO)

    suspend fun get(destination: String, headers: Map<String, String> = emptyMap(), body: String? = null): String {
        return try {
            proceedCall(destination, headers, body).bodyAsText()
        } catch (e: Exception) {
            if (MUtilsBridge.debug) {
                MUtilsBridge.LOGGER.warning("Failed to resolve $destination")
                MUtilsBridge.LOGGER.warning("Error: ${e.message}")
            }
            return ""
        }
    }

    suspend fun getFile(destination: String, headers: Map<String, String> = emptyMap(), body: String? = null): ByteArray? {
        return try {
            proceedCall(destination, headers, body).body() as ByteArray
        } catch (e: Exception) {
            if (MUtilsBridge.debug) MUtilsBridge.LOGGER.warning("Failed to resolve $destination (file)")
            return null
        }
    }

    /** @return status code and body, null if the server could not be reached */
    suspend fun post(destination: String, body: String, token: String? = null): Pair<Int, String>? = try {
        val response = client.post(URI(destination).toURL()) {
            header("User-Agent", "MUtils-API-1.1")
            header("Content-Type", "application/json")
            token?.let { header("Authorization", "Bearer $it") }
            setBody(body)
        }
        response.status.value to response.bodyAsText()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (MUtilsBridge.debug) MUtilsBridge.LOGGER.warning("Failed to reach $destination: ${e.message}")
        null
    }

    private suspend fun proceedCall(
        destination: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
    ): HttpResponse = client.get(URI(destination).toURL()) {
        //if (debug) consoleAudience.sendMessage(prefix + cmp("DEBUG BRIDGE - $destination ($headers)"))
        header("User-Agent", "MUtils-API-1.1")
        headers.forEach { (key, value) -> header(key, value) }
        body?.let { setBody(it) }
    }
}