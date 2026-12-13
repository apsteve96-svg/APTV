package com.aptv.tv

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Local-only APTV pairing endpoint. The TV advertises its ephemeral TCP port
 * over DNS-SD; the six-digit code is exchanged once for a random session token.
 */
object TvLocalPairingServer {
    private const val SERVICE_TYPE = "_aptvremote._tcp."
    private const val SERVICE_NAME = "APTV-TV"
    private const val CODE_TTL_MS = 5 * 60 * 1000L
    private val random = SecureRandom()
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var nsdManager: NsdManager? = null
    @Volatile private var registration: NsdManager.RegistrationListener? = null
    @Volatile private var sessionToken: String? = null
    @Volatile private var codeCreatedAt = 0L
    @Volatile private var failedAttempts = 0
    @Volatile private var blockedUntil = 0L

    var pairingCode by mutableStateOf(newCode())
        private set
    var isPaired by mutableStateOf(false)
        private set
    var serviceReady by mutableStateOf(false)
        private set

    @Volatile var commandHandler: ((String, String?) -> Unit)? = null

    private fun newCode(): String = random.nextInt(1_000_000).toString().padStart(6, '0')

    fun start(context: Context) {
        if (!running.compareAndSet(false, true)) return
        val app = context.applicationContext
        nsdManager = app.getSystemService(Context.NSD_SERVICE) as? NsdManager
        pairingCode = newCode()
        codeCreatedAt = SystemClock.elapsedRealtime()
        executor.execute {
            try {
                val socket = ServerSocket(0)
                socket.reuseAddress = true
                serverSocket = socket
                val info = NsdServiceInfo().apply {
                    serviceName = SERVICE_NAME
                    serviceType = SERVICE_TYPE
                    port = socket.localPort
                }
                val manager = nsdManager
                if (manager != null) {
                    val listener = object : NsdManager.RegistrationListener {
                        override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                            serviceReady = true
                        }
                        override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                            serviceReady = false
                        }
                        override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
                            serviceReady = false
                        }
                        override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                            serviceReady = false
                        }
                    }
                    registration = listener
                    manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
                }
                while (running.get()) {
                    val client = socket.accept()
                    executor.execute { handleClient(client) }
                }
            } catch (_: Exception) {
                serviceReady = false
            } finally {
                running.set(false)
            }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            try {
                client.soTimeout = 5_000
                val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
                val writer = PrintWriter(client.getOutputStream(), true, Charsets.UTF_8)
                val line = reader.readLine()?.take(16_384) ?: return
                val request = JSONObject(line)
                val action = request.optString("action")
                when (action) {
                    "pair" -> {
                        val now = SystemClock.elapsedRealtime()
                        if (now < blockedUntil || now - codeCreatedAt > CODE_TTL_MS ||
                            request.optString("code") != pairingCode) {
                            failedAttempts++
                            if (failedAttempts >= 5) {
                                blockedUntil = now + 60_000L
                                failedAttempts = 0
                            }
                            writer.println(JSONObject().put("ok", false).put("error", "Code invalide ou expiré"))
                            return
                        }
                        failedAttempts = 0
                        val token = UUID.randomUUID().toString()
                        sessionToken = token
                        isPaired = true
                        writer.println(JSONObject().put("ok", true).put("token", token))
                    }
                    else -> {
                        if (sessionToken.isNullOrBlank() || request.optString("token") != sessionToken) {
                            writer.println(JSONObject().put("ok", false).put("error", "Téléphone non associé"))
                            return
                        }
                        val value = request.optString("url").takeIf { it.isNotBlank() }
                        if (action == "play" && (value == null || !(value.startsWith("https://") || value.startsWith("http://")))) {
                            writer.println(JSONObject().put("ok", false).put("error", "Adresse vidéo invalide"))
                            return
                        }
                        mainHandler.post { commandHandler?.invoke(action, value) }
                        writer.println(JSONObject().put("ok", true))
                    }
                }
            } catch (_: Exception) {
                // A disconnected or malformed local client must not stop the receiver.
            }
        }
    }

    fun resetPairing() {
        sessionToken = null
        isPaired = false
        pairingCode = newCode()
        codeCreatedAt = SystemClock.elapsedRealtime()
        failedAttempts = 0
        blockedUntil = 0L
    }

    fun stop() {
        running.set(false)
        try { serverSocket?.close() } catch (_: Exception) { }
        serverSocket = null
        try {
            val listener = registration
            if (listener != null) nsdManager?.unregisterService(listener)
        } catch (_: Exception) { }
        registration = null
        serviceReady = false
        sessionToken = null
        isPaired = false
    }
}
