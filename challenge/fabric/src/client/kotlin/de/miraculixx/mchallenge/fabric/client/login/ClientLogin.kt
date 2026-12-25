package de.miraculixx.mchallenge.fabric.client.login

import de.miraculixx.mbridge.login.LoginResult
import de.miraculixx.mbridge.login.MinecraftLogin
import de.miraculixx.mchallenge.fabric.client.tr
import de.miraculixx.mchallenge.fabric.network.ChallengeChannels
import de.miraculixx.mchallenge.fabric.network.LoginAnswer
import de.miraculixx.mchallenge.fabric.network.LoginError
import de.miraculixx.mutils.fabric.client.ClientNetwork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.ConfirmScreen
import org.slf4j.LoggerFactory
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean

object ClientLogin {
    private val logger = LoggerFactory.getLogger("MChallenge")
    private val api by lazy { MinecraftLogin() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val busy = AtomicBoolean()

    /** Tells Mojang that this player joins [MinecraftLogin.serverId]. The access token goes nowhere else. Replaced in tests */
    var confirmAccount: (UUID, String) -> Unit = { uuid, serverId ->
        val mc = Minecraft.getInstance()
        mc.services().sessionService().joinServer(uuid, mc.user.accessToken, serverId)
    }

    internal fun register() = ClientNetwork.receive(ChallengeChannels.LOGIN_REQUEST) { request ->
        val mc = Minecraft.getInstance()
        // Other servers always need the players okay
        if (mc.hasSingleplayerServer()) login()
        else if (!request.auto) mc.gui.setScreen(ConfirmScreen({ ok ->
            mc.gui.setScreen(null)
            if (ok) login() else answer(LoginAnswer(error = LoginError.CANCELLED))
        }, tr("fabric.login.confirmTitle").copy().append(" (${mc.currentServer?.ip ?: "?"})"), tr("fabric.login.confirmText")))
    }

    private fun login() {
        if (!busy.compareAndSet(false, true)) return
        val mc = Minecraft.getInstance()
        val session = ClientNetwork.session
        scope.launch {
            try {
                val result = request(mc.user.profileId, mc.user.name, session)
                mc.execute { if (session != 0 && ClientNetwork.session == session) answer(result) }
            } finally {
                busy.set(false)
            }
        }
    }

    private suspend fun request(uuid: UUID, name: String, session: Int): LoginAnswer {
        val code = when (val result = api.requestCode()) {
            is LoginResult.Success -> result.value.code
            is LoginResult.Rejected -> return LoginAnswer(error = LoginError.REJECTED)
            LoginResult.Unreachable -> return LoginAnswer(error = LoginError.UNREACHABLE)
        }
        // The player left, joining another server now must not be disturbed
        if (ClientNetwork.session != session) return LoginAnswer(error = LoginError.CANCELLED)
        try {
            confirmAccount(uuid, MinecraftLogin.serverId(code))
        } catch (e: Exception) {
            logger.info("Mojang did not confirm the account: ${e.message}")
            return LoginAnswer(error = LoginError.MOJANG)
        }
        return when (val result = api.verify(code, name)) {
            is LoginResult.Success -> LoginAnswer(result.value.token)
            is LoginResult.Rejected -> LoginAnswer(error = LoginError.REJECTED)
            LoginResult.Unreachable -> LoginAnswer(error = LoginError.UNREACHABLE)
        }
    }

    private fun answer(answer: LoginAnswer) = ClientNetwork.send(ChallengeChannels.LOGIN_ANSWER, answer)
}
