package de.miraculixx.mchallenge.fabric.login

import de.miraculixx.mbridge.login.LoginKeeper
import de.miraculixx.mbridge.login.LoginResult
import de.miraculixx.mbridge.login.MinecraftLogin
import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.logger
import de.miraculixx.mchallenge.fabric.network.*
import de.miraculixx.mchallenge.fabric.utils.isAdmin
import de.miraculixx.mchallenge.fabric.utils.locale
import de.miraculixx.mchallenge.fabric.utils.send
import de.miraculixx.mchallenge.utils.config.configFolder
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mutils.fabric.event.PlayerJoinEvent
import de.miraculixx.mutils.fabric.network.CoreNetwork
import kotlinx.coroutines.*
import net.minecraft.server.level.ServerPlayer
import java.io.File
import java.util.*

/** The account of this server. Guests never need one */
class ServerLogin(private val session: ChallengeSession) {
    private val server = session.server
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val keeper = LoginKeeper(MinecraftLogin(), File(configFolder, "account.json")) { onServer { sendMenuUpdate(session) } }
    private var waiting: UUID? = null

    val premium get() = devPremium || keeper.premium
    val account get() = keeper.account

    internal fun start() {
        if (devPremium) return logger.warn("Premium without an account, only for development")
        if (server.isDedicatedServer) keeper.start(scope)
        else session.scope.events.listen<PlayerJoinEvent> { event ->
            val player = event.player
            if (!server.isSingleplayerOwner(player.nameAndId())) return@listen
            scope.launch {
                keeper.keepOnly(player.uuid)
                if (keeper.account == null) onServer { request(player, true) }
                keeper.start(scope)
            }
        }
    }

    fun request(player: ServerPlayer, auto: Boolean = false) {
        if (!CoreNetwork.hasMod(player)) return player.send(player.locale.msg("fabric.login.needMod"))
        waiting = player.uuid
        CoreNetwork.send(player, ChallengeChannels.LOGIN_REQUEST, LoginRequest(auto))
    }

    fun logout() = scope.launch { keeper.logout() }

    private fun answer(player: ServerPlayer, answer: LoginAnswer) {
        // Only the admin who asked for it may log the server in
        if (waiting != player.uuid || !player.isAdmin) return
        waiting = null
        val token = answer.token ?: return player.tell(answer.error ?: LoginError.REJECTED)
        scope.launch {
            val result = keeper.accept(token)
            onServer {
                when (result) {
                    is LoginResult.Success -> {
                        logger.info("Logged in as ${result.value.name}, premium: ${result.value.premium}")
                        player.send(player.locale.msg(if (result.value.premium) "fabric.login.success" else "fabric.login.noPremium", listOf(result.value.name)))
                        sendMenuUpdate(session)
                    }
                    is LoginResult.Rejected -> player.tell(LoginError.REJECTED)
                    LoginResult.Unreachable -> player.tell(LoginError.UNREACHABLE)
                }
            }
        }
    }

    private fun ServerPlayer.tell(error: LoginError) {
        logger.info("Login failed: $error")
        send(locale.msg("fabric.login.error.${error.name.lowercase()}"))
    }

    private fun onServer(action: () -> Unit) {
        if (ChallengeSession.of(server) === session) server.execute(action)
    }

    internal fun close() = scope.cancel()

    companion object {
        /** Only set by the dev module, which is never shipped. Skips the login */
        @Volatile
        var devPremium = false

        internal fun registerNetwork() = CoreNetwork.receive(ChallengeChannels.LOGIN_ANSWER) { player, answer ->
            ChallengeSession.of(player.level().server)?.login?.answer(player, answer)
        }
    }
}
