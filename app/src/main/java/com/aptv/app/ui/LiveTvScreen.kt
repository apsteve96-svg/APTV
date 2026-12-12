package com.aptv.app.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.session.MediaController
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private data class LiveChannel(
    val name: String,
    val url: String,
    val group: String = "Chaînes"
)

private data class SatellitePreset(val name: String, val orbital: String)

private val satellitePresets = listOf(
    SatellitePreset("Eutelsat 7B/7C", "7.0° E"),
    SatellitePreset("Eutelsat 16A", "16.0° E"),
    SatellitePreset("Astra 2", "28.2° E"),
    SatellitePreset("SES-5", "5.0° E"),
    SatellitePreset("Intelsat 20", "68.5° E"),
    SatellitePreset("Eutelsat 8 West B", "8.0° W"),
    SatellitePreset("Autre satellite", "Personnalisé")
)

private object LiveTvStore {
    private const val PREFS = "aptv_live_tv"
    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun get(context: Context, key: String, fallback: String = ""): String =
        prefs(context).getString(key, fallback) ?: fallback

    fun save(context: Context, values: Map<String, String>) {
        prefs(context).edit().apply {
            values.forEach { (key, value) -> putString(key, value) }
        }.apply()
    }
}

private fun parseM3u(content: String): List<LiveChannel> {
    val channels = mutableListOf<LiveChannel>()
    var pendingName = ""
    var pendingGroup = "Chaînes"
    content.lineSequence().forEach { raw ->
        val line = raw.trim()
        if (line.startsWith("#EXTINF", ignoreCase = true)) {
            val metadata = line.substringAfter("#EXTINF:", "")
            pendingName = metadata.substringAfterLast(",", "").trim()
                .ifBlank { metadata.substringAfter("tvg-name=\"", "").substringBefore("\"") }
                .ifBlank { "Chaîne ${channels.size + 1}" }
            pendingGroup = Regex("group-title=\"([^\"]*)\"")
                .find(metadata)?.groupValues?.getOrNull(1)?.ifBlank { "Chaînes" } ?: "Chaînes"
        } else if (line.isNotBlank() && !line.startsWith("#") &&
            (line.startsWith("http://", true) || line.startsWith("https://", true))) {
            channels += LiveChannel(
                name = pendingName.ifBlank { "Chaîne ${channels.size + 1}" },
                url = line,
                group = pendingGroup
            )
            pendingName = ""
            pendingGroup = "Chaînes"
        }
    }
    return channels.distinctBy { it.url }
}

private suspend fun downloadPlaylist(address: String): List<LiveChannel> =
    withContext(Dispatchers.IO) {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 12_000
            connection.readTimeout = 20_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "APTV/2.4 Android")
            val code = connection.responseCode
            if (code !in 200..299) error("Le serveur a répondu HTTP $code.")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsed = parseM3u(body)
            if (parsed.isEmpty()) error("Aucune chaîne M3U valide trouvée dans cette liste.")
            parsed
        } finally {
            connection.disconnect()
        }
    }

@Composable
fun LiveTvScreen(controller: MediaController?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedReceiver = remember { LiveTvStore.get(context, "receiver") }
    val savedPlaylist = remember { LiveTvStore.get(context, "playlist") }
    var receiver by remember { mutableStateOf(savedReceiver) }
    var playlistUrl by remember { mutableStateOf(savedPlaylist) }
    var satellite by remember { mutableStateOf(LiveTvStore.get(context, "satellite", "Eutelsat 16A")) }
    var orbital by remember { mutableStateOf(LiveTvStore.get(context, "orbital", "16.0° E")) }
    var frequency by remember { mutableStateOf(LiveTvStore.get(context, "frequency")) }
    var polarization by remember { mutableStateOf(LiveTvStore.get(context, "polarization", "H")) }
    var symbolRate by remember { mutableStateOf(LiveTvStore.get(context, "symbol_rate")) }
    var lnb by remember { mutableStateOf(LiveTvStore.get(context, "lnb", "Universal 9750/10600")) }
    var diseqc by remember { mutableStateOf(LiveTvStore.get(context, "diseqc", "A / 1")) }
    var channels by remember { mutableStateOf(emptyList<LiveChannel>()) }
    var search by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Ajoutez une playlist M3U ou connectez un récepteur satellite réseau.") }
    var selectedGroup by remember { mutableStateOf("Toutes") }

    val groups = remember(channels) { listOf("Toutes") + channels.map { it.group }.distinct().sorted() }
    val visibleChannels = remember(channels, search, selectedGroup) {
        channels.filter {
            (selectedGroup == "Toutes" || it.group == selectedGroup) &&
                it.name.contains(search, ignoreCase = true)
        }
    }

    fun load(url: String) {
        val clean = url.trim()
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
            message = "Saisissez une adresse HTTP ou HTTPS valide."
            return
        }
        loading = true
        message = "Connexion à la source TV…"
        scope.launch {
            runCatching { downloadPlaylist(clean) }
                .onSuccess { result ->
                    channels = result
                    playlistUrl = clean
                    LiveTvStore.save(context, mapOf("playlist" to clean))
                    message = "${result.size} chaîne(s) chargée(s)."
                }
                .onFailure { error ->
                    message = error.message ?: "Impossible de charger la playlist."
                }
            loading = false
        }
    }

    fun play(channel: LiveChannel) {
        val player = controller
        if (player == null) {
            message = "Le moteur de lecture n'est pas encore prêt."
            return
        }
        val itemBuilder = MediaItem.Builder()
            .setUri(channel.url)
            .setMediaId(channel.url)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(channel.name).build())
        if (channel.url.substringBefore("?").endsWith(".m3u8", true)) {
            itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        player.setMediaItem(itemBuilder.build())
        player.prepare()
        player.play()
        message = "Lecture demandée : ${channel.name}"
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFF070B16)).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("TÉLÉVISION EN DIRECT", color = Color(0xFF19D4C5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text("Internet + satellite", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text("Les chaînes proviennent de votre playlist ou de votre propre récepteur. Aucune chaîne payante ou source externe n'est fournie par défaut.", color = Color(0xFF9AA8BB), fontSize = 12.sp)

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121D32))) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("1 · Télévision par Internet", color = Color.White, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = playlistUrl, onValueChange = { playlistUrl = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("URL de playlist M3U / M3U8") },
                    placeholder = { Text("https://serveur.exemple/playlist.m3u") }
                )
                Button(onClick = { load(playlistUrl) }, enabled = !loading && playlistUrl.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                    if (loading) CircularProgressIndicator()
                    else Text("Charger les chaînes")
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121D32))) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("2 · Récepteur satellite réseau", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Compatible avec les récepteurs Enigma2 / OpenWebif accessibles sur le même réseau Wi-Fi.", color = Color(0xFF9AA8BB), fontSize = 12.sp)
                OutlinedTextField(
                    value = receiver, onValueChange = { receiver = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Adresse du récepteur") },
                    placeholder = { Text("http://192.168.1.20") }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val base = receiver.trim().trimEnd('/')
                            val url = if (base.endsWith("/web/services.m3u")) base else "$base/web/services.m3u"
                            LiveTvStore.save(context, mapOf("receiver" to base))
                            playlistUrl = url
                            load(url)
                        },
                        enabled = !loading && receiver.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Importer les bouquets") }
                    TextButton(onClick = {
                        val base = receiver.trim().trimEnd('/')
                        LiveTvStore.save(context, mapOf("receiver" to base))
                        message = "Adresse du récepteur enregistrée."
                    }) { Text("Enregistrer") }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121D32))) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("3 · Réglages satellite", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Profil de configuration à appliquer sur le décodeur ou le tuner compatible.", color = Color(0xFF9AA8BB), fontSize = 12.sp)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    satellitePresets.forEach { preset ->
                        Surface(
                            color = if (satellite == preset.name) Color(0xFF1685FF) else Color(0xFF1B2A47),
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier.clickable {
                                satellite = preset.name
                                orbital = preset.orbital
                            }
                        ) {
                            Text(preset.name, color = Color.White, fontSize = 10.sp, modifier = Modifier.padding(8.dp))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = orbital, onValueChange = { orbital = it }, modifier = Modifier.weight(1f), label = { Text("Position orbitale") }, singleLine = true)
                    OutlinedTextField(value = polarization, onValueChange = { polarization = it.uppercase(Locale.ROOT) }, modifier = Modifier.weight(1f), label = { Text("Polarisation H/V") }, singleLine = true)
                }
                OutlinedTextField(value = frequency, onValueChange = { frequency = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Fréquence (MHz)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = symbolRate, onValueChange = { symbolRate = it }, modifier = Modifier.weight(1f), label = { Text("Débit symbole (kS/s)") }, singleLine = true)
                    OutlinedTextField(value = diseqc, onValueChange = { diseqc = it }, modifier = Modifier.weight(1f), label = { Text("DiSEqC") }, singleLine = true)
                }
                OutlinedTextField(value = lnb, onValueChange = { lnb = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Type / oscillateur LNB") }, singleLine = true)
                Button(onClick = {
                    LiveTvStore.save(context, mapOf(
                        "satellite" to satellite, "orbital" to orbital, "frequency" to frequency,
                        "polarization" to polarization, "symbol_rate" to symbolRate, "lnb" to lnb, "diseqc" to diseqc
                    ))
                    message = "Configuration satellite enregistrée sur cet appareil."
                }, modifier = Modifier.fillMaxWidth()) { Text("Enregistrer les réglages") }
            }
        }

        Text(message, color = Color(0xFF19D4C5), fontSize = 12.sp)
        if (controller?.currentMediaItem != null) {
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(190.dp),
                factory = { PlayerView(it).apply { player = controller; useController = true; keepScreenOn = true } },
                update = { it.player = controller }
            )
        }
        if (channels.isNotEmpty()) {
            Text("CHAÎNES · ${channels.size}", color = Color.White, fontWeight = FontWeight.Bold)
            OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Rechercher une chaîne") })
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                groups.take(5).forEach { group ->
                    TextButton(onClick = { selectedGroup = group }) {
                        Text(if (selectedGroup == group) "• $group" else group, color = if (selectedGroup == group) Color(0xFF19D4C5) else Color.White, fontSize = 11.sp)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                visibleChannels.forEach { channel ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { play(channel) },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2A47))
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(channel.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text(channel.group, color = Color(0xFF9AA8BB), fontSize = 11.sp)
                            }
                            Text("▶", color = Color(0xFF19D4C5))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
