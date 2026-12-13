package com.aptv.tv

import android.content.Context
import android.net.Uri
import android.util.Xml
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream

private data class TvProgramme(
    val channelId: String,
    val title: String,
    val description: String,
    val start: Long,
    val stop: Long
)

private data class TvEpgData(
    val programmes: List<TvProgramme>,
    val channelNames: Map<String, List<String>>
)

private const val DEFAULT_EPG_URL = "https://broadcastatlas.com/guide.xml"

private fun parseXmltvDate(raw: String): Long? {
    val value = raw.trim()
    val formats = listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmmss")
    for (pattern in formats) {
        try {
            val parser = SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
                if (pattern == "yyyyMMddHHmmss") timeZone = TimeZone.getDefault()
            }
            return parser.parse(value)?.time
        } catch (_: Exception) { }
    }
    return null
}

private suspend fun downloadXmltv(address: String): TvEpgData =
    withContext(Dispatchers.IO) {
        require(address.startsWith("https://") || address.startsWith("http://")) {
            "Saisissez une adresse XMLTV HTTP ou HTTPS valide."
        }
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 45000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "APTV-Ultimate-TV/1.0")
            connection.setRequestProperty("Accept", "application/xml,text/xml,*/*")
            val code = connection.responseCode
            if (code !in 200..299) error("Le serveur EPG répond HTTP $code.")
            val source = BufferedInputStream(connection.inputStream)
            val signature = ByteArray(2)
            source.mark(2)
            val count = source.read(signature)
            source.reset()
            val compressed = address.substringBefore("?").endsWith(".gz", true) ||
                (count == 2 && signature[0] == 0x1f.toByte() && signature[1] == 0x8b.toByte())
            val input = if (compressed) GZIPInputStream(source) else source
            val output = ByteArrayOutputStream()
            input.use { stream ->
                val buffer = ByteArray(16384)
                var total = 0
                while (true) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > 60 * 1024 * 1024) error("Guide trop volumineux : limite de 60 Mo décompressés.")
                    output.write(buffer, 0, n)
                }
            }

            val parser = Xml.newPullParser()
            parser.setInput(ByteArrayInputStream(output.toByteArray()), "UTF-8")
            val channelNames = linkedMapOf<String, MutableList<String>>()
            val programmes = mutableListOf<TvProgramme>()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name.lowercase(Locale.ROOT)) {
                        "channel" -> {
                            val id = parser.getAttributeValue(null, "id").orEmpty()
                            if (id.isNotBlank()) {
                                val names = mutableListOf<String>()
                                var depth = 1
                                while (depth > 0) {
                                    val e = parser.next()
                                    if (e == XmlPullParser.START_TAG) {
                                        depth++
                                        if (parser.name.equals("display-name", true)) {
                                            val name = parser.nextText().trim()
                                            if (name.isNotBlank()) names.add(name)
                                            depth--
                                        }
                                    } else if (e == XmlPullParser.END_TAG) depth--
                                    else if (e == XmlPullParser.END_DOCUMENT) break
                                }
                                channelNames[id] = names
                            }
                        }
                        "programme" -> {
                            val id = parser.getAttributeValue(null, "channel").orEmpty()
                            val start = parseXmltvDate(parser.getAttributeValue(null, "start").orEmpty())
                            val stop = parseXmltvDate(parser.getAttributeValue(null, "stop").orEmpty())
                            var title = ""
                            var description = ""
                            var depth = 1
                            while (depth > 0) {
                                val e = parser.next()
                                if (e == XmlPullParser.START_TAG) {
                                    depth++
                                    when (parser.name.lowercase(Locale.ROOT)) {
                                        "title" -> {
                                            if (title.isBlank()) title = parser.nextText().trim()
                                            depth--
                                        }
                                        "desc", "description" -> {
                                            if (description.isBlank()) description = parser.nextText().trim()
                                            depth--
                                        }
                                    }
                                } else if (e == XmlPullParser.END_TAG) depth--
                                else if (e == XmlPullParser.END_DOCUMENT) break
                            }
                            if (id.isNotBlank() && start != null && stop != null && stop > start &&
                                title.isNotBlank() && programmes.size < 120000) {
                                programmes.add(TvProgramme(id, title, description, start, stop))
                            }
                        }
                    }
                }
                event = parser.next()
            }
            if (programmes.isEmpty()) error("Le fichier a été lu, mais aucun programme XMLTV exploitable n'a été trouvé.")
            TvEpgData(programmes, channelNames.mapValues { it.value.toList() })
        } finally {
            connection.disconnect()
        }
    }

private fun normalizeEpgName(value: String): String =
    value.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")

private fun formatEpgTime(time: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))

@Composable
fun TvEpgScreen(onPlay: (Uri) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("aptv_tv_epg", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val channels = remember { TvChannelStore.read(context, "all_channels") }
    var guideUrl by remember { mutableStateOf(prefs.getString("url", DEFAULT_EPG_URL) ?: DEFAULT_EPG_URL) }
    var programmes by remember { mutableStateOf(emptyList<TvProgramme>()) }
    var xmltvNames by remember { mutableStateOf(emptyMap<String, List<String>>()) }
    var selectedChannel by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Chargez un guide XMLTV pour afficher les horaires.") }
    var loadedAt by remember { mutableStateOf("") }

    fun refreshGuide() {
        if (loading) return
        loading = true
        status = "Téléchargement et lecture du guide XMLTV…"
        scope.launch {
            runCatching { downloadXmltv(guideUrl.trim()) }
                .onSuccess { data ->
                    programmes = data.programmes
                    xmltvNames = data.channelNames
                    prefs.edit().putString("url", guideUrl.trim()).apply()
                    loadedAt = formatEpgTime(System.currentTimeMillis())
                    status = "${data.programmes.size} programmes chargés · ${data.channelNames.size} chaînes référencées."
                }
                .onFailure { status = it.message ?: "Impossible de charger le guide." }
            loading = false
        }
    }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = System.currentTimeMillis()
        }
    }
    val programmesByChannel = remember(programmes) { programmes.groupBy { it.channelId } }
    val visibleChannels = channels.filter { channel ->
        channel.name.contains(search, true) || channel.group.contains(search, true)
    }

    fun programmesFor(channel: TvChannel): List<TvProgramme> {
        val ids = buildSet {
            if (channel.tvgId.isNotBlank()) add(channel.tvgId)
            val target = normalizeEpgName(channel.name)
            xmltvNames.forEach { (id, names) ->
                if (names.any { normalizeEpgName(it) == target }) add(id)
            }
        }
        return ids.flatMap { programmesByChannel[it].orEmpty() }.asSequence()
            .filter { it.stop > now }.distinctBy { it.channelId + "|" + it.start + "|" + it.title }
            .sortedBy { it.start }.take(30).toList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("GUIDE DES PROGRAMMES", color = Color(0xFF42D6A4), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Programme en cours · ensuite · horaires locaux", color = Color.LightGray, fontSize = 14.sp)
                }
                if (loading) CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                else TextButton(onClick = { refreshGuide() }, modifier = Modifier.tvFocusIntoView().focusable()) { Text("↻ ACTUALISER") }
            }
        }
        item {
            OutlinedTextField(
                value = guideUrl, onValueChange = { guideUrl = it },
                modifier = Modifier.fillMaxWidth().tvFocusIntoView(), singleLine = true,
                label = { Text("Adresse du guide XMLTV (XML ou XML.GZ)") }
            )
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { guideUrl = DEFAULT_EPG_URL }, label = { Text("Guide communautaire") }, modifier = Modifier.tvFocusIntoView().focusable())
                AssistChip(onClick = { guideUrl = "https://epg.kanya.io/ke/guide.xml" }, label = { Text("Kenya") }, modifier = Modifier.tvFocusIntoView().focusable())
                AssistChip(onClick = { guideUrl = "https://epg.kanya.io/us/guide.xml" }, label = { Text("États-Unis") }, modifier = Modifier.tvFocusIntoView().focusable())
                Button(onClick = { refreshGuide() }, enabled = !loading && guideUrl.startsWith("http"), modifier = Modifier.tvFocusIntoView().focusable()) { Text("CHARGER LE GUIDE") }
            }
        }
        item {
            Text(status + if (loadedAt.isNotBlank()) " · Actualisé à $loadedAt" else "", color = Color(0xFF42D6A4), fontSize = 12.sp)
        }
        if (channels.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
                    Text("Aucune chaîne enregistrée. Ouvrez d'abord BIBLIOTHÈQUE TV et chargez une playlist.", color = Color.LightGray, fontSize = 18.sp)
                }
            }
        } else {
            item {
                OutlinedTextField(
                    value = search, onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth().tvFocusIntoView().focusable(), singleLine = true,
                    label = { Text("Rechercher une chaîne") }
                )
            }
            if (visibleChannels.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                        Text("Aucune chaîne ne correspond à cette recherche.", color = Color.LightGray, fontSize = 16.sp)
                    }
                }
            } else {
                items(visibleChannels, key = { it.url }) { channel ->
                    val schedule = programmesFor(channel)
                    val current = schedule.firstOrNull { it.start <= now && it.stop > now }
                    val next = schedule.firstOrNull { it.start > now }
                    val isSelected = selectedChannel == channel.url
                    Card(
                        modifier = Modifier.fillMaxWidth().tvFocusIntoView().focusable(),
                        colors = CardDefaults.cardColors(containerColor = if (isSelected) Color(0xFF203A3A) else Color(0xFF151E2D)),
                        shape = RoundedCornerShape(12.dp),
                        onClick = { selectedChannel = if (isSelected) "" else channel.url }
                    ) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(channel.name, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                                    Text(channel.group, color = Color.LightGray, fontSize = 11.sp)
                                }
                                TextButton(onClick = {
                                    val recent = TvChannelStore.read(context, "recent")
                                    TvChannelStore.write(context, "recent", listOf(channel) + recent.filterNot { it.url == channel.url })
                                    onPlay(Uri.parse(channel.url))
                                }, modifier = Modifier.tvFocusIntoView().focusable()) { Text("REGARDER") }
                            }
                            if (current != null) {
                                Text("EN COURS · ${formatEpgTime(current.start)}–${formatEpgTime(current.stop)}", color = Color(0xFF42D6A4), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(current.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                if (current.description.isNotBlank()) Text(current.description, color = Color.LightGray, fontSize = 12.sp, maxLines = 2)
                            } else if (programmes.isNotEmpty()) {
                                Text("Aucun programme en cours renseigné", color = Color.LightGray, fontSize = 12.sp)
                            }
                            if (next != null) {
                                Text("ENSUITE · ${formatEpgTime(next.start)}", color = Color(0xFF8DA8C8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(next.title, color = Color.White, fontSize = 13.sp)
                            }
                            if (isSelected && schedule.isNotEmpty()) {
                                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                                Text("PROGRAMMES À VENIR", color = Color(0xFF42D6A4), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                schedule.forEach { item ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                                        Text("${formatEpgTime(item.start)} – ${formatEpgTime(item.stop)}", color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.width(112.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(item.title, color = Color.White, fontSize = 13.sp)
                                            if (item.description.isNotBlank()) Text(item.description, color = Color.LightGray, fontSize = 11.sp, maxLines = 2)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(18.dp)) }
    }
}
