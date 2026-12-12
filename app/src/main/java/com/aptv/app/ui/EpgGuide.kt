package com.aptv.app.ui

import android.content.Context
import android.util.Xml
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream

internal data class TvGuideChannel(val name: String, val url: String, val tvgId: String)
private data class TvProgram(val channelId: String, val title: String, val description: String, val start: Long, val stop: Long)

private object EpgStore {
    private const val PREFS = "aptv_live_tv"
    fun url(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("epg_url", "") ?: ""
    fun save(context: Context, url: String) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("epg_url", url).apply()
}

private fun parseXmlTvDate(value: String): Long? {
    val formats = listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmmss")
    for (pattern in formats) {
        try {
            val format = SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }
            return format.parse(value.trim())?.time
        } catch (_: Exception) { }
    }
    return null
}

private suspend fun downloadXmlTv(address: String): List<TvProgram> = withContext(Dispatchers.IO) {
    val connection = URL(address).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "APTV/2.5 Android")
        if (connection.responseCode !in 200..299) error("Le serveur EPG a répondu HTTP ${connection.responseCode}.")
        val maxBytes = 20 * 1024 * 1024
        if (connection.contentLengthLong > maxBytes) error("Le guide dépasse la limite de 20 Mo.")
        val raw = connection.inputStream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > maxBytes) error("Le guide dépasse la limite de 20 Mo.")
                out.write(buffer, 0, count)
            }
            out.toByteArray()
        }
        val xml = if (address.substringBefore("?").endsWith(".gz", true) ||
            (raw.size > 2 && raw[0] == 0x1f.toByte() && raw[1] == 0x8b.toByte())) {
            GZIPInputStream(raw.inputStream()).use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > 80 * 1024 * 1024) error("Le guide décompressé dépasse 80 Mo.")
                    out.write(buffer, 0, count)
                }
                out.toByteArray()
            }
        } else raw
        val parser = Xml.newPullParser()
        parser.setInput(xml.inputStream(), "UTF-8")
        val programs = ArrayList<TvProgram>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && programs.size < 150_000) {
            if (event == XmlPullParser.START_TAG && parser.name == "programme") {
                val channel = parser.getAttributeValue(null, "channel").orEmpty()
                val start = parseXmlTvDate(parser.getAttributeValue(null, "start").orEmpty())
                val stop = parseXmlTvDate(parser.getAttributeValue(null, "stop").orEmpty())
                var title = ""
                var desc = ""
                var depth = 1
                while (depth > 0) {
                    when (parser.next()) {
                        XmlPullParser.START_TAG -> {
                            depth++
                            if (depth == 2 && parser.name == "title" && title.isBlank()) title = parser.nextText().also { depth-- }
                            else if (depth == 2 && parser.name == "desc" && desc.isBlank()) desc = parser.nextText().also { depth-- }
                        }
                        XmlPullParser.END_TAG -> depth--
                        XmlPullParser.END_DOCUMENT -> break
                    }
                }
                if (channel.isNotBlank() && !title.isBlank() && start != null && stop != null && stop > start) {
                    programs += TvProgram(channel, title.trim(), desc.trim(), start, stop)
                }
            }
            event = parser.next()
        }
        if (programs.isEmpty()) error("Aucun programme XMLTV exploitable trouvé.")
        programs
    } finally { connection.disconnect() }
}

@Composable
internal fun EpgGuideSection(channels: List<TvGuideChannel>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(EpgStore.url(context)) }
    var programs by remember { mutableStateOf(emptyList<TvProgram>()) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Ajoutez l’adresse de votre guide XMLTV pour afficher les émissions en cours et suivantes.") }
    var selectedChannel by remember { mutableStateOf("Toutes") }
    var showAll by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = System.currentTimeMillis()
        }
    }
    val matching = remember(programs, channels, now) {
        val byId = channels.filter { it.tvgId.isNotBlank() }.associateBy { it.tvgId.lowercase() }
        val byName = channels.associateBy { it.name.normalizedEpgName() }
        programs.mapNotNull { p ->
            val channel = byId[p.channelId.lowercase()] ?: byName[p.channelId.normalizedEpgName()]
            if (channel == null) null else channel to p
        }.sortedBy { it.second.start }
    }
    val current = matching.filter { it.second.start <= now && it.second.stop > now }
    val upcoming = matching.filter { it.second.start > now }
    val visible = if (showAll) matching.filter { selectedChannel == "Toutes" || it.first.name.contains(selectedChannel, ignoreCase = true) }
        else current + upcoming.take(80)

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121D32))) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("3 · GUIDE TV INTELLIGENT (EPG)", color = Color.White, fontWeight = FontWeight.Bold)
            Text("Programmes en cours, prochaines émissions et descriptions depuis un guide XMLTV (XML ou XML.GZ). Le guide est fourni par votre opérateur ou votre source IPTV.", color = Color(0xFF9AA8BB), fontSize = 12.sp)
            OutlinedTextField(
                value = url, onValueChange = { url = it }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, label = { Text("URL du guide XMLTV") },
                placeholder = { Text("https://serveur.exemple/epg.xml.gz") }
            )
            Button(onClick = {
                if (!url.startsWith("https://") && !url.startsWith("http://")) {
                    message = "Saisissez une URL HTTP ou HTTPS valide."
                } else {
                    loading = true
                    message = "Téléchargement et analyse du guide…"
                    scope.launch {
                        runCatching { downloadXmlTv(url.trim()) }
                            .onSuccess {
                                programs = it
                                EpgStore.save(context, url.trim())
                                message = "${it.size} programmes chargés. Les chaînes sont associées par tvg-id, puis par nom."
                            }
                            .onFailure { message = it.message ?: "Impossible de charger le guide." }
                        loading = false
                    }
                }
            }, enabled = !loading && url.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                if (loading) CircularProgressIndicator() else Text("Charger / actualiser le guide")
            }
            Text(message, color = Color(0xFF19D4C5), fontSize = 11.sp)
            if (programs.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { showAll = false; selectedChannel = "Toutes" }) { Text("En cours + suivant") }
                    TextButton(onClick = { showAll = true; selectedChannel = "Toutes" }) { Text("Tout le guide") }
                }
                if (showAll) {
                    OutlinedTextField(
                        value = selectedChannel,
                        onValueChange = { selectedChannel = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Filtrer par chaîne (Toutes par défaut)") }
                    )
                }
                if (visible.isEmpty()) Text("Aucun programme correspondant aux chaînes actuellement chargées. Vérifiez les identifiants tvg-id de la playlist et du guide.", color = Color(0xFFFFCC80), fontSize = 12.sp)
                Column(modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    visible.take(100).forEach { (channel, program) ->
                        val isLive = program.start <= now && program.stop > now
                        Column(Modifier.fillMaxWidth().background(Color(0xFF1B2A47), RoundedCornerShape(9.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row {
                                Text(channel.name, color = Color(0xFF19D4C5), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text(if (isLive) "EN COURS" else "${timeLabel(program.start)} – ${timeLabel(program.stop)}", color = if (isLive) Color(0xFF81C784) else Color(0xFF9AA8BB), fontSize = 10.sp)
                            }
                            Text(program.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            if (program.description.isNotBlank()) Text(program.description, color = Color(0xFF9AA8BB), fontSize = 11.sp, maxLines = 3)
                            if (isLive) {
                                val progress = (((now - program.start).toFloat() / (program.stop - program.start)).coerceIn(0f, 1f) * 100).toInt()
                                Text("Progression : $progress %", color = Color(0xFF81C784), fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun String.normalizedEpgName(): String = lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")
private fun timeLabel(timestamp: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
