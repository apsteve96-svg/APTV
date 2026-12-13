package com.aptv.app.ui

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Phone-side listener for its own hotspot. The Smart TV connects to the phone's
 * hotspot gateway, so the phone does not need mDNS discovery on its AP interface.
 */
object LocalTvPairingSession {
    private const val PORT = 43721
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)
    private val lock = Any()

    @Volatile private var server: ServerSocket? = null
    @Volatile private var client: Socket? = null
    @Volatile private var reader: BufferedReader? = null
    @Volatile private var writer: PrintWriter? = null
    @Volatile private var authToken: String? = null

    var tvDetected by mutableStateOf(false)
        private set
    var tvCode by mutableStateOf("")
        private set
    var paired by mutableStateOf(false)
        private set
    var message by mutableStateOf("En attente de la télévision APTV…")
        private set

    fun start() {
        if (!running.compareAndSet(false, true)) return
        executor.execute {
            try {
                val listener = ServerSocket()
                listener.reuseAddress = true
                listener.bind(InetSocketAddress(PORT))
                server = listener
                mainHandler.post { message = "Point de connexion APTV prêt. Allumez la TV." }
                while (running.get()) {
                    val incoming = listener.accept()
                    incoming.soTimeout = 5000
                    val input = BufferedReader(InputStreamReader(incoming.getInputStream(), Charsets.UTF_8))
                    val output = PrintWriter(incoming.getOutputStream(), true)
                    val hello = try { input.readLine() } catch (_: Exception) { null }
                    val data = runCatching { JSONObject(hello ?: "") }.getOrNull()
                    if (data == null || data.optString("action") != "hello" || data.optString("device") != "APTV Smart TV") {
                        incoming.close()
                        continue
                    }
                    incoming.soTimeout = 5000
                    synchronized(lock) {
                        try { client?.close() } catch (_: Exception) { }
                        client = incoming
                        reader = input
                        writer = output
                        authToken = null
                    }
                    val code = data.optString("code")
                    mainHandler.post {
                        tvCode = code
                        tvDetected = true
                        paired = false
                        message = "APTV Smart TV détectée. Saisissez le code affiché sur la télévision."
                    }
                }
            } catch (e: Exception) {
                if (running.get()) mainHandler.post {
                    message = "Écoute locale indisponible : ${e.message ?: "erreur réseau"}"
                }
            } finally {
                running.set(false)
            }
        }
    }

    suspend fun pair(code: String): JSONObject = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val response = exchange(JSONObject().put("action", "pair").put("code", code))
            if (response.optBoolean("ok")) {
                authToken = response.optString("token")
                mainHandler.post {
                    paired = true
                    message = "Téléphone associé à APTV TV."
                }
            } else {
                mainHandler.post { message = response.optString("error", "Code refusé.") }
            }
            response
        }
    }

    suspend fun send(action: String, url: String? = null): JSONObject = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val token = authToken ?: throw IllegalStateException("Associez d’abord la télévision.")
            val payload = JSONObject().put("action", action).put("token", token)
            if (url != null) payload.put("url", url)
            exchange(payload)
        }
    }

    private fun exchange(payload: JSONObject): JSONObject {
        val active = client
        val input = reader
        val output = writer
        if (active == null || active.isClosed || input == null || output == null) {
            throw IllegalStateException("Télévision APTV non connectée. Vérifiez le point d’accès.")
        }
        return try {
            output.println(payload.toString())
            val line = input.readLine() ?: throw IllegalStateException("La télévision a fermé la connexion.")
            JSONObject(line)
        } catch (e: Exception) {
            try { active.close() } catch (_: Exception) { }
            client = null
            reader = null
            writer = null
            authToken = null
            mainHandler.post {
                tvDetected = false
                paired = false
                message = "La TV s’est déconnectée. Vérifie le point d’accès."
            }
            throw e
        }
    }

    fun disconnect() {
        synchronized(lock) {
            try { client?.close() } catch (_: Exception) { }
            client = null
            reader = null
            writer = null
            authToken = null
        }
        tvDetected = false
        paired = false
        tvCode = ""
        message = "Association interrompue. La TV pourra se reconnecter."
    }

    fun stop() {
        running.set(false)
        try { server?.close() } catch (_: Exception) { }
        server = null
        disconnect()
    }
}
