package com.aptv.tv

import android.content.Context
import android.net.ConnectivityManager
import android.net.RouteInfo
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
import java.net.InetAddress
import java.net.Socket
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * TV-side client for the phone's local hotspot. The phone listens on a fixed
 * local TCP port; the TV connects to the default route gateway (the hotspot host).
 */
object TvLocalPairingClient {
    private const val PHONE_PORT = 43721
    private const val CODE_TTL_MS = 5 * 60 * 1000L
    private val random = SecureRandom()
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)

    @Volatile private var socket: Socket? = null
    @Volatile private var sessionToken: String? = null
    @Volatile private var codeCreatedAt = 0L
    @Volatile private var failedAttempts = 0
    @Volatile private var blockedUntil = 0L

    var pairingCode by mutableStateOf(newCode())
        private set
    var isPaired by mutableStateOf(false)
        private set
    var phoneDetected by mutableStateOf(false)
        private set

    @Volatile var commandHandler: ((String, String?) -> Unit)? = null

    private fun newCode(): String = random.nextInt(1_000_000).toString().padStart(6, '0')

    fun start(context: Context) {
        if (!running.compareAndSet(false, true)) return
        val app = context.applicationContext
        executor.execute {
            while (running.get()) {
                try {
                    val gateway = findGateway(app)
                    if (gateway == null) {
                        Thread.sleep(2500)
                        continue
                    }
                    val client = Socket()
                    client.connect(java.net.InetSocketAddress(gateway, PHONE_PORT), 2500)
                    client.keepAlive = true
                    socket = client
                    sessionToken = null
                    isPaired = false
                    pairingCode = newCode()
                    codeCreatedAt = SystemClock.elapsedRealtime()
                    phoneDetected = true

                    val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
                    val writer = PrintWriter(client.getOutputStream(), true)
                    writer.println(JSONObject()
                        .put("action", "hello")
                        .put("code", pairingCode)
                        .put("device", "APTV Smart TV")
                        .toString())

                    while (running.get() && !client.isClosed) {
                        val line = reader.readLine() ?: break
                        val request = JSONObject(line)
                        val action = request.optString("action")
                        if (action == "pair") {
                            val now = SystemClock.elapsedRealtime()
                            if (now < blockedUntil || now - codeCreatedAt > CODE_TTL_MS || request.optString("code") != pairingCode) {
                                failedAttempts++
                                if (failedAttempts >= 5) {
                                    blockedUntil = now + 60_000L
                                    failedAttempts = 0
                                }
                                writer.println(JSONObject().put("ok", false).put("error", "Code invalide, expiré ou temporairement bloqué"))
                            } else {
                                failedAttempts = 0
                                val token = UUID.randomUUID().toString()
                                sessionToken = token
                                isPaired = true
                                writer.println(JSONObject().put("ok", true).put("token", token))
                            }
                            continue
                        }
                        if (sessionToken.isNullOrBlank() || request.optString("token") != sessionToken) {
                            writer.println(JSONObject().put("ok", false).put("error", "Téléphone non associé"))
                            continue
                        }
                        val url = request.optString("url").takeIf { it.isNotBlank() }
                        if (action == "play" && (url == null || !(url.startsWith("https://") || url.startsWith("http://")))) {
                            writer.println(JSONObject().put("ok", false).put("error", "Adresse vidéo invalide"))
                            continue
                        }
                        mainHandler.post { commandHandler?.invoke(action, url) }
                        writer.println(JSONObject().put("ok", true))
                    }
                } catch (_: Exception) {
                    // The hotspot may not be ready yet. Retry without blocking the UI.
                } finally {
                    try { socket?.close() } catch (_: Exception) { }
                    socket = null
                    sessionToken = null
                    isPaired = false
                    phoneDetected = false
                }
                if (running.get()) Thread.sleep(2500)
            }
        }
    }

    private fun findGateway(context: Context): InetAddress? {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return null
        val properties = manager.getLinkProperties(network) ?: return null
        return properties.routes.firstOrNull { it.isDefaultRoute }?.gateway
    }

    fun resetPairing() {
        sessionToken = null
        isPaired = false
        pairingCode = newCode()
        codeCreatedAt = SystemClock.elapsedRealtime()
        failedAttempts = 0
        blockedUntil = 0L
        try { socket?.close() } catch (_: Exception) { }
    }

    fun stop() {
        running.set(false)
        try { socket?.close() } catch (_: Exception) { }
        socket = null
        sessionToken = null
        isPaired = false
        phoneDetected = false
        commandHandler = null
    }
}
