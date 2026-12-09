@file:Suppress("unused", "MemberVisibilityCanBePrivate") // used in mutils projects

package de.miraculixx.mbridge

import de.miraculixx.mbridge.data.MUtilsModule
import de.miraculixx.mbridge.data.MUtilsPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.InetAddress
import java.util.*
import java.util.logging.Logger
import kotlin.time.Duration.Companion.hours

class MUtilsBridge(
    private val platform: MUtilsPlatform,
    private val module: MUtilsModule,
    private val serverVersion: String,
    port: Int,
    debugMode: Boolean,
    moduleVersion: Int = 0
) {
    companion object {
        val LOGGER: Logger = Logger.getLogger("MBridge")
        var debug = false
    }

    init {
        debug = debugMode
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val serverIP = InetAddress.getLocalHost().hostAddress + ":" + port
    private val accountData: AccountData
    private var accountConnected = false
    private val configFile: File
    private val noConnection = "API - Failed to communicate with MUtils-API! Please check the MUtils version or your firewall. " +
            "Free server hoster tend to block any outgoing communication, please contact them to whitelist https://api.mutils.net"
    private var loginFailTask: (() -> Unit)? = null
    private var loginSuccessTask: ((HeartbeatData) -> Unit)? = null
    private var activeLoginJob = false
    private var serviceVersion = moduleVersion

    fun getAccountStatus(): Boolean {
        return accountConnected
    }

    /**
     * @return false if plugin is too outdated to be used or if no connection could be established to MUtils API
     */
    suspend fun versionCheck(moduleVersion: Int, destination: File): Boolean {
        serviceVersion = moduleVersion
        val target = "https://api.modrinth.com/v2/project/${module.modrinth}/version?loaders=%5B%22${platform.modrinth}%22%5D&game_versions=%5B%22$serverVersion%22%5D"
        val response = kotlin.runCatching {
            json.decodeFromString<List<ModrinthVersion>>(WebClient.get(target))
        }.getOrNull() ?: return true
        val latest = response.firstOrNull()?.version_number?.substringBefore('-')?.toIntOrNull()

        if (latest == null) {
            LOGGER.warning("You are running an unsupported version for ${module.module} ($serverVersion). Proceed at your own risk!")
            return true
        }
        val outdated = "Latest Version: $latest - Installed Version: $moduleVersion"

        if (moduleVersion < latest) {
            LOGGER.warning("You are running an outdated version of ${module.module}!")
            LOGGER.warning(outdated)
//            if (accountData.autoUpdate) {
//                LOGGER.info("Auto update is active. Try to install the latest version...")
//            }
            return false
        }

        if (moduleVersion > latest) {
            LOGGER.info("You are running a beta version. Bugs may appear!")
            return true
        }

        modrinthUpdate(destination)
        return true
    }

    suspend fun modrinthUpdate(destination: File) {
        val target = "https://api.modrinth.com/v2/project/${module.modrinth}/version?loaders=%5B%22${platform.modrinth}%22%5D&game_versions=%5B%22$serverVersion%22%5D"
        val response = json.decodeFromString<List<ModrinthVersion>>(WebClient.get(target))
        val latestVersion = response.firstOrNull() ?: return
        val primaryFile = latestVersion.files.firstOrNull() ?: return
        val downloadResponse = WebClient.getFile(primaryFile.url)
        if (downloadResponse == null) {
            LOGGER.warning("Download failed! Unexpected response: null")
            return
        }
        destination.mkdirs()
        val targetFile = File(destination, primaryFile.filename)
        if (debug) LOGGER.info("Install update to ${targetFile.path}")
        if (targetFile.exists()) {
            try {
                targetFile.delete()
            } catch (_: Exception) {
                LOGGER.warning("Failed to delete old ${module.module} version! Autoupdates only work on paper servers or on linux systems")
                return
            }
        }
        try {
            targetFile.writeBytes(downloadResponse)
        } catch (e: Exception) {
            LOGGER.warning("Download failed! Unexpected response: ${e.message}")
            return
        }
        if (debug) LOGGER.info("Latest version successfully downloaded! Restart your server to take effect of it")
    }

    /**
     * Login in a server instance
     */
    suspend fun login(onFail: () -> Unit, onSuccess: (HeartbeatData) -> Unit) {
        loginFailTask = onFail
        loginSuccessTask = onSuccess
        proceedLogin()
    }

    fun saveData(key: String? = null, uuid: UUID? = null, autoUpdate: Boolean? = null) {
        key?.let { accountData.key = it }
        autoUpdate?.let { accountData.autoUpdate = it }
        uuid?.let { accountData.uuid = it }
        if (!configFile.exists()) configFile.parentFile.mkdirs()
        configFile.writeText(json.encodeToString(accountData))
    }

    /**
     * Activate an account slot on this server/client
     */
    fun activate(uuid: UUID, key: String, onResponse: (Boolean, String) -> Unit) {
        CoroutineScope(Dispatchers.Default).launch {
            val response = WebClient.get("https://api.mutils.net/public/activate", mapOf("key" to key, "ip" to serverIP, "uuid" to uuid.toString()))
            val loginResponse = serialize<LoginResponse>(response)
            if (loginResponse == null) {
                LOGGER.warning(noConnection)
                onResponse.invoke(false, "Failed to connect to the MUtils servers - No internet connection?")
                return@launch
            } else if (!loginResponse.success) {
                val message = when (loginResponse.protocol) {
                    1 -> {
                        //Connection is already established but is ok
                        LOGGER.info("API - Successfully reconnected your MUtils account to this server/account! Please restart to fully enable all features")
                        saveData(key, uuid)
                        onResponse.invoke(true, "")
                        launch { proceedLogin() }
                        return@launch
                    }

                    2 -> {
                        accountConnected = false
                        LOGGER.info("API - Slots used: ${loginResponse.slots}")
                        "Your MUtils account reached the maximum amount of simultaneous connections! Consider updating your plan on https://mutils.de/shop"
                    }

                    3 -> {
                        accountConnected = false
                        "Your entered key ($key) is invalid! Join https://dc.mutils.de to receive your key or ask for help"
                    }

                    else -> "Unknown error occurred while connecting your MUtils account"
                }
                LOGGER.warning("API - $message")
                onResponse.invoke(false, message)
                return@launch
            } else {
                LOGGER.info("API - Successfully connected your MUtils account to this server/account! Please restart to fully enable all features")
                LOGGER.info("API - Slots left: ${loginResponse.slots}")
                saveData(key, uuid)
                onResponse.invoke(true, "")
                launch { proceedLogin() }
                return@launch
            }
        }
    }

    /**
     * @return Success or not
     */
    fun sendData(t: String, s: String, onResponse: (Boolean) -> Unit) {
        CoroutineScope(Dispatchers.Default).launch {
            when (val code = WebClient.get("https://api.mutils.net/public/lib", mapOf("MType" to t, "Key" to accountData.key, "UUID" to accountData.uuid.toString()), s)) {
                "0" -> {
                    LOGGER.warning("Unexpected server response - Please report to the MUtils Support")
                    LOGGER.warning("Error Code: ${Base64.getUrlEncoder().encodeToString(t.toByteArray()).replace("=", "")}")
                    onResponse.invoke(false)
                }

                "1" -> onResponse.invoke(true)
                "2", "3" -> {
                    LOGGER.warning("Unexpected server call - Please report to the MUtils Support")
                    LOGGER.warning("Error Code: $code")
                    onResponse.invoke(false)
                }

                else -> {
                    LOGGER.warning("Unauthorized server call - Please authenticate with /login")
                    onResponse.invoke(false)
                }
            }
        }
    }

    fun receiveData(t: String, onResponse: (String) -> Unit) {
        CoroutineScope(Dispatchers.Default).launch {
            val response = WebClient.get("https://api.mutils.net/public/lib", mapOf("MType" to t, "Key" to accountData.key, "UUID" to accountData.uuid.toString()))
            onResponse.invoke(response)
        }
    }

    fun likeData(t: String, id: String) {
        CoroutineScope(Dispatchers.Default).launch {
            when (WebClient.get("https://api.mutils.net/public/lib", mapOf("MType" to t, "Key" to accountData.key, "UUID" to accountData.uuid.toString(), "Entry_ID" to id))) {
                "0" -> LOGGER.warning("Unexpected server response - Do you use an updated version?")
                "1" -> true
                "2" -> if (debug) LOGGER.warning("Already liked that Entry")
            }
        }
    }

    private suspend fun loadStyle(): Style {
        val response = WebClient.get("https://api.mutils.net/public/style", mapOf("Key" to accountData.key, "UUID" to accountData.uuid.toString()))
        return try {
            json.decodeFromString<Style>(response)
        } catch (_: Exception) {
            return Style()
        }
//            cHighlight = style.color
//            cMark = style.colorSec
//            _reloadPrefix()
    }

    suspend fun loadAllStyles(): List<Style> {
        val response = WebClient.get("https://api.mutils.net/public/style/all", mapOf("Key" to accountData.key, "UUID" to accountData.uuid.toString()))
        return serialize<List<Style>>(response) ?: emptyList()
    }

    /*
     * Utilities
     */
    private inline fun <reified T> serialize(input: String): T? {
        return try {
            json.decodeFromString(input)
        } catch (e: IllegalArgumentException) {
            LOGGER.warning(e.message.toString())
            if (debug) LOGGER.warning(input)
            LOGGER.warning("API - Failed to read api data! ^ Reason above ^")
            null
        } catch (e: SerializationException) {
            LOGGER.warning(noConnection)
            null
        }
    }

    private suspend fun proceedLogin() {
        val loginData = serialize<LoginResponse>(
            WebClient.get(
                "https://api.mutils.net/public/login",
                mapOf("key" to accountData.key, "ip" to serverIP, "uuid" to "${accountData.uuid}", "sversion" to serverVersion, "mversion" to "$serviceVersion")
            )
        )
        accountConnected = !(loginData == null || !loginData.success)
        if (accountConnected) {
            val style = loadStyle()
            loginSuccessTask?.invoke(HeartbeatData(style))
            if (debug) LOGGER.info("API - Heartbeat success")
            if (!activeLoginJob) {
                if (debug) LOGGER.info("API - Launch heartbeat scheduler")
                activeLoginJob = true
                delay(1.hours)
                activeLoginJob = false
                proceedLogin()
            }
        } else {
            if (debug) LOGGER.warning("API - Heartbeat failed! Disabling premium features and abort heartbeats")
            loginFailTask?.invoke()
        }
    }

    init {
        val dataFolder = when (platform) {
            MUtilsPlatform.PAPER -> File("plugins/MUtils/Bridge")
            MUtilsPlatform.FABRIC -> File("config/MUtils/Bridge")
        }
        if (!dataFolder.exists()) dataFolder.mkdirs()
        configFile = File("${dataFolder.path}/account.json")
        accountData = if (!configFile.exists()) AccountData()
        else serialize<AccountData>(configFile.readText()) ?: AccountData()
    }
}