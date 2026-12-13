package com.aptv.app.ui

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetAddress
import java.net.Socket

private data class LocalTvEndpoint(val host: InetAddress, val port: Int)

@Composable
fun LocalTvRemoteScreen(initialUrl: String = "") {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var endpoint by remember { mutableStateOf<LocalTvEndpoint?>(null) }
    var discoveryState by remember { mutableStateOf("Recherche de votre télévision APTV sur le réseau local…") }
    var code by remember { mutableStateOf("") }
    var token by remember { mutableStateOf<String?>(null) }
    var url by remember { mutableStateOf(initialUrl) }
    var status by remember { mutableStateOf("Connectez le téléphone et la TV au même point d’accès.") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(initialUrl) {
        if (initialUrl.isNotBlank() && url.isBlank()) url = initialUrl
    }

    DisposableEffect(context) {
        val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val lock = runCatching { wifi.createMulticastLock("aptv-local-pairing").apply { setReferenceCounted(false); acquire() } }.getOrNull()
        var active = true
        var resolving = false
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) { discoveryState = "Recherche de la TV APTV…" }
            override fun onServiceFound(service: NsdServiceInfo) {
                if (!active || resolving || !service.serviceType.contains("_aptvremote._tcp")) return
                resolving = true
                nsd.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        resolving = false
                    }
                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        if (active && endpoint == null) {
                            endpoint = LocalTvEndpoint(serviceInfo.host, serviceInfo.port)
                            discoveryState = "Télévision APTV détectée sur le réseau local."
                        }
                        resolving = false
                    }
                })
            }
            override fun onServiceLost(service: NsdServiceInfo) {
                if (endpoint != null) {
                    endpoint = null
                    token = null
                    discoveryState = "Télévision non détectée. Nouvelle recherche…"
                }
            }
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                discoveryState = "Impossible de rechercher la TV (code $errorCode)."
                runCatching { nsd.stopServiceDiscovery(this) }
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        runCatching { nsd.discoverServices("_aptvremote._tcp.", NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure { discoveryState = "Recherche réseau indisponible : ${it.message ?: "erreur"}" }
        onDispose {
            active = false
            runCatching { nsd.stopServiceDiscovery(listener) }
            runCatching { lock?.release() }
        }
    }

    suspend fun request(action: String, codeValue: String? = null, auth: String? = null, streamUrl: String? = null): JSONObject {
        val target = endpoint ?: throw IllegalStateException("Télévision APTV introuvable sur le réseau.")
        return withContext(Dispatchers.IO) {
            Socket().use { socket ->
                socket.connect(java.net.InetSocketAddress(target.host, target.port), 3500)
                socket.soTimeout = 4000
                val writer = PrintWriter(socket.getOutputStream(), true)
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val payload = JSONObject().put("action", action)
                if (codeValue != null) payload.put("code", codeValue)
                if (auth != null) payload.put("token", auth)
                if (streamUrl != null) payload.put("url", streamUrl)
                writer.println(payload.toString())
                val line = reader.readLine() ?: throw IllegalStateException("La TV n'a pas répondu.")
                JSONObject(line)
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("CONNECTER À APTV TV", color = Color.White, fontSize = 25.sp)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF121D32)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(discoveryState, color = Color(0xFF19D4C5), fontSize = 14.sp)
                Text("1. Activez le point d’accès du téléphone et connectez-y la télévision.", color = Color.White)
                Text("2. Ouvrez APTV sur la TV : un code à 6 chiffres apparaît sur l’accueil.", color = Color.White)
                Text("3. Saisissez ce code ci-dessous pour associer les appareils.", color = Color.White)
            }
        }
        if (token == null) {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.filter(Char::isDigit).take(6) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Code affiché sur la télévision") },
                singleLine = true
            )
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        try {
                            val response = request("pair", codeValue = code)
                            if (response.optBoolean("ok")) {
                                token = response.optString("token")
                                status = "Téléphone associé à APTV TV."
                            } else status = response.optString("error", "Association refusée.")
                        } catch (e: Exception) {
                            status = e.message ?: "Échec de l’association."
                        } finally { busy = false }
                    }
                },
                enabled = !busy && endpoint != null && code.length == 6,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (busy) "CONNEXION…" else "ASSOCIER LA TÉLÉVISION") }
        } else {
            Text("Télévision associée", color = Color(0xFF19D4C5), fontSize = 18.sp)
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Adresse du flux à lire sur la TV") },
                singleLine = true
            )
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        try {
                            val response = request("play", auth = token, streamUrl = url.trim())
                            status = if (response.optBoolean("ok")) "Lecture envoyée à la télévision." else response.optString("error")
                        } catch (e: Exception) { status = e.message ?: "Commande impossible." }
                        finally { busy = false }
                    }
                },
                enabled = !busy && url.startsWith("http"),
                modifier = Modifier.fillMaxWidth()
            ) { Text("LIRE SUR LA TÉLÉVISION") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { scope.launch { runCatching { request("pause", auth = token) }.onSuccess { status = "Pause envoyée." }.onFailure { status = it.message ?: "Erreur" } } }, modifier = Modifier.weight(1f)) { Text("PAUSE") }
                OutlinedButton(onClick = { scope.launch { runCatching { request("resume", auth = token) }.onSuccess { status = "Reprise envoyée." }.onFailure { status = it.message ?: "Erreur" } } }, modifier = Modifier.weight(1f)) { Text("REPRENDRE") }
                OutlinedButton(onClick = { scope.launch { runCatching { request("stop", auth = token) }.onSuccess { status = "Arrêt envoyé." }.onFailure { status = it.message ?: "Erreur" } } }, modifier = Modifier.weight(1f)) { Text("ARRÊT") }
            }
            OutlinedButton(
                onClick = { token = null; code = ""; status = "Association locale terminée." },
                modifier = Modifier.fillMaxWidth()
            ) { Text("DÉCONNECTER") }
        }
        Spacer(Modifier.height(2.dp))
        Text(status, color = Color(0xFFB8C5D8), fontSize = 14.sp)
        if (endpoint == null) Text("Vérifiez que la TV est allumée, connectée au point d’accès et que l’accueil APTV est ouvert.", color = Color(0xFFFFC46B), fontSize = 13.sp)
    }
}
