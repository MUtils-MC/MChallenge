package de.miraculixx.mbridge

import com.sun.net.httpserver.HttpServer
import de.miraculixx.mbridge.login.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import java.io.File
import java.net.InetSocketAddress
import java.util.*
import kotlin.test.*
import kotlin.time.Duration.Companion.milliseconds

class MinecraftLoginTest {
    private val uuid = UUID.randomUUID()
    private val file = File.createTempFile("login", ".json").apply { delete() }
    private var premium = true
    private var status = 200
    private var lifetime = 3600L
    private val calls = Collections.synchronizedList(mutableListOf<String>())
    private var server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/public/minecraft/") { ex ->
            val path = ex.requestURI.path.substringAfterLast('/')
            calls += "$path ${ex.requestHeaders.getFirst("Authorization") ?: ""} ${ex.requestBody.readAllBytes().decodeToString()}"
            val body = when (path) {
                "code" -> """{"code":"abc","expires":60}"""
                else -> """{"token":"t${calls.size}","uuid":"$uuid","name":"Dev","premium":$premium,"expires":${System.currentTimeMillis() / 1000 + lifetime}}"""
            }.toByteArray()
            ex.sendResponseHeaders(status, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        start()
    }
    private val login = MinecraftLogin("http://127.0.0.1:${server.address.port}")
    private val changes = mutableListOf<Boolean>()
    private fun keeper() = LoginKeeper(login, file) { changes += it }

    @AfterTest
    fun cleanup() {
        server.stop(0)
        file.delete()
    }

    @Test
    fun fullLogin() = runBlocking {
        val code = assertIs<LoginResult.Success<LoginCode>>(login.requestCode()).value.code
        val token = assertIs<LoginResult.Success<LoginToken>>(login.verify(code, "Dev")).value
        assertEquals(uuid, token.uuid)
        assertFalse(token.token in token.toString())
        assertTrue(calls.last().contains("\"abc\""))
    }

    @Test
    fun serverIdIsNotTheCode() {
        assertEquals(40, MinecraftLogin.serverId("abc").length)
        assertNotEquals(MinecraftLogin.serverId("abc"), MinecraftLogin.serverId("abd"))
    }

    @Test
    fun acceptStoresAndSurvivesRestart() = runBlocking {
        assertIs<LoginResult.Success<LoginToken>>(keeper().accept("client"))
        assertTrue(calls.single().contains("Bearer client"))
        assertTrue(keeper().premium)
        assertEquals(listOf(true), changes)
    }

    @Test
    fun rejectedTokenIsNotStored() = runBlocking {
        status = 401
        val keeper = keeper()
        assertIs<LoginResult.Rejected>(keeper.accept("fake"))
        assertFalse(keeper.premium)
        assertFalse(file.exists())
    }

    @Test
    fun losingPremiumTurnsItOff() = runBlocking {
        val keeper = keeper().apply { accept("client") }
        premium = false
        keeper.renew()
        assertFalse(keeper.premium)
        assertEquals(listOf(true, false), changes)
    }

    @Test
    fun unreachableKeepsTokenUntilItExpires() = runBlocking {
        lifetime = 2
        val keeper = keeper().apply { accept("client") }
        server.stop(0)
        keeper.renew()
        assertTrue(keeper.premium)
        delay(2100.milliseconds)
        assertFalse(keeper.premium)
        keeper.renew()
        assertEquals(listOf(true, false), changes)
    }

    @Test
    fun serverErrorIsNotARejection() = runBlocking {
        val keeper = keeper().apply { accept("client") }
        status = 503
        keeper.renew()
        status = 429
        keeper.renew()
        assertTrue(keeper.premium)
    }

    @Test
    fun otherAccountIsForgotten() = runBlocking {
        val keeper = keeper().apply { accept("client") }
        keeper.keepOnly(uuid)
        assertTrue(keeper.premium)
        keeper.keepOnly(UUID.randomUUID())
        assertFalse(keeper.premium)
    }

    @Test
    fun logoutRemovesToken() = runBlocking {
        val keeper = keeper().apply { accept("client") }
        keeper.logout()
        assertTrue(calls.last().startsWith("logout"))
        assertFalse(file.exists())
    }

    @Test
    fun startRenewsRepeatedly() = runBlocking {
        val keeper = keeper().apply { accept("client") }
        val scope = CoroutineScope(Dispatchers.Default)
        keeper.start(scope, 50.milliseconds)
        delay(400.milliseconds)
        scope.cancel()
        assertTrue(calls.size > 3)
    }
}
