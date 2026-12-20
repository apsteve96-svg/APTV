package com.aptv.app.ui

import android.content.Context
import android.util.Xml
import androidx.compose.foundation.background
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
import com.aptv.app.data.TvEpgRepository
import com.aptv.app.i18n.AppLanguage
import com.aptv.app.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.zip.GZIPInputStream

internal data class TvGuideChannel(val name: String, val url: String, val tvgId: String)
private data class TvProgram(
    val channelId: String, val title: String, val description: String,
    val start: Long, val stop: Long, val sourceUrl: String, val importId: String
)
private data class TvEpgSource(val url: String, val name: String, val updatedAt: Long, val count: Int)

private fun parseXmlTvDate(value: String): Long? {
    val patterns = listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmmss")
    for (pattern in patterns) {
        val parser = SimpleDateFormat(pattern, Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }
        runCatching { parser.parse(value.trim())?.time }.getOrNull()?.let { return it }
    }
    return null
}

private class BoundedInputStream(input: java.io.InputStream, private val maxBytes: Long) : FilterInputStream(input) {
    private var total = 0L
    override fun read(): Int {
        val value = super.read()
        if (value >= 0 && ++total > maxBytes) error("Le guide XMLTV décompressé dépasse 500 Mo.")
        return value
    }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val count = super.read(buffer, offset, length)
        if (count > 0) {
            total += count
            if (total > maxBytes) error("Le guide XMLTV décompressé dépasse 500 Mo.")
        }
        return count
    }
}

private fun readXmlText(parser: XmlPullParser): String {
    val tagDepth = parser.depth
    val text = StringBuilder()
    while (true) {
        when (parser.next()) {
            XmlPullParser.TEXT, XmlPullParser.CDSECT -> text.append(parser.text)
            XmlPullParser.END_TAG -> if (parser.depth == tagDepth) return text.toString()
            XmlPullParser.END_DOCUMENT -> return text.toString()
        }
    }
}

private suspend fun importXmlTv(
    context: Context, address: String, displayName: String, libraryChannels: List<TvGuideChannel>
): Int = withContext(Dispatchers.IO) {
    require(address.startsWith("https://", true) || address.startsWith("http://", true)) {
        "L'adresse XMLTV doit commencer par HTTP ou HTTPS."
    }
    val importId = UUID.randomUUID().toString()
    val connection = URL(address).openConnection() as HttpURLConnection
    var inserted = 0
    try {
        connection.connectTimeout = 15_000
        connection.readTimeout = 45_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "APTV/2.9 Android")
        if (connection.responseCode !in 200..299) error("Le serveur XMLTV a répondu HTTP ${connection.responseCode}.")
        val buffered = BufferedInputStream(connection.inputStream, 64 * 1024)
        buffered.mark(2)
        val first = buffered.read()
        val second = buffered.read()
        buffered.reset()
        val gzip = address.substringBefore("?").endsWith(".gz", true) ||
            connection.contentEncoding.equals("gzip", true) || (first == 0x1f && second == 0x8b)
        val maxWireBytes = if (gzip) 100L * 1024 * 1024 else 500L * 1024 * 1024
        if (connection.contentLengthLong > maxWireBytes) error("Le fichier XMLTV dépasse la limite autorisée.")
        val boundedWire = BoundedInputStream(buffered, maxWireBytes)
        val decoded = if (gzip) GZIPInputStream(boundedWire, 64 * 1024) else boundedWire
        val bounded = if (gzip) BoundedInputStream(decoded, 500L * 1024 * 1024) else decoded
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(bounded, null)
        }
        val batch = ArrayList<TvEpgRepository.ProgramRow>(500)
        val channelsByName = libraryChannels.associateBy { it.name.normalizedEpgName() }
        val channelAliases = HashMap<String, String>()
        var event = parser.eventType
        var processed = 0
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "channel") {
                val xmlId = parser.getAttributeValue(null, "id").orEmpty().trim()
                var guideDisplayName = ""
                var nested = parser.next()
                while (nested != XmlPullParser.END_DOCUMENT &&
                    !(nested == XmlPullParser.END_TAG && parser.name == "channel")) {
                    if (nested == XmlPullParser.START_TAG && parser.name == "display-name" && guideDisplayName.isBlank()) {
                        guideDisplayName = readXmlText(parser).trim()
                    }
                    nested = parser.next()
                }
                val matched = channelsByName[guideDisplayName.normalizedEpgName()]
                if (xmlId.isNotBlank() && matched != null) {
                    channelAliases[xmlId] = matched.tvgId.lowercase(Locale.ROOT).ifBlank { matched.name.normalizedEpgName() }
                }
            } else if (event == XmlPullParser.START_TAG && parser.name == "programme") {
                val channel = parser.getAttributeValue(null, "channel").orEmpty().trim()
                val start = parseXmlTvDate(parser.getAttributeValue(null, "start").orEmpty())
                val stop = parseXmlTvDate(parser.getAttributeValue(null, "stop").orEmpty())
                var title = ""
                var description = ""
                var nested = parser.next()
                while (nested != XmlPullParser.END_DOCUMENT &&
                    !(nested == XmlPullParser.END_TAG && parser.name == "programme")) {
                    if (nested == XmlPullParser.START_TAG) {
                        when (parser.name) {
                            "title" -> if (title.isBlank()) title = readXmlText(parser).trim()
                            "desc" -> if (description.isBlank()) description = readXmlText(parser).trim()
                        }
                    }
                    nested = parser.next()
                }
                if (channel.isNotBlank() && title.isNotBlank() && start != null && stop != null && stop > start) {
                    batch += TvEpgRepository.ProgramRow(
                        address, importId, channelAliases[channel] ?: channel.lowercase(Locale.ROOT),
                        title.take(500), description.take(3000), start, stop
                    )
                    processed++
                    if (batch.size >= 500) {
                        TvEpgRepository.insertPrograms(context, batch.toList())
                        inserted += batch.size
                        batch.clear()
                    }
                    if (processed > 500_000) error("Le guide dépasse la limite de 500 000 programmes.")
                }
            }
            event = parser.next()
        }
        if (batch.isNotEmpty()) {
            TvEpgRepository.insertPrograms(context, batch.toList())
            inserted += batch.size
            batch.clear()
        }
        if (inserted == 0) error("Aucun programme XMLTV exploitable trouvé.")
        TvEpgRepository.activateImport(context, address, displayName, importId, inserted)
        inserted
    } catch (error: Throwable) {
        TvEpgRepository.discardImport(context, address, importId)
        throw error
    } finally {
        connection.disconnect()
    }
}

@Composable
internal fun EpgGuideSection(channels: List<TvGuideChannel>, language: AppLanguage = AppLanguage.FRENCH) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var selectedChannel by remember { mutableStateOf("Toutes") }
    var sources by remember { mutableStateOf(emptyList<TvEpgSource>()) }
    var programs by remember { mutableStateOf(emptyList<TvProgram>()) }
    var loading by remember { mutableStateOf(false) }
    var loadingMessage by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showAll by remember { mutableStateOf(false) }
    var displayProgramLimit by remember { mutableIntStateOf(100) }
    var searchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun reloadSources() {
        scope.launch {
            sources = withContext(Dispatchers.IO) {
                TvEpgRepository.getSources(context).map { TvEpgSource(it.sourceUrl, it.name, it.updatedAt, it.programCount) }
            }
        }
    }
    fun reloadPrograms() {
        searchJob?.cancel()
        searchJob = scope.launch {
            val ids = channels.flatMap { channel ->
                listOf(channel.tvgId, channel.tvgId.lowercase(Locale.ROOT), channel.name, channel.name.normalizedEpgName())
            }.filter { it.isNotBlank() }.distinct()
            val lowerBound = if (showAll) 0L else now - 6 * 60 * 60 * 1000L
            val upperBound = if (showAll) Long.MAX_VALUE else now + 7L * 24 * 60 * 60 * 1000
            val rows = withContext(Dispatchers.IO) {
                TvEpgRepository.search(context, ids, lowerBound, upperBound, query.trim(), 3000)
            }
            val byId = channels.filter { it.tvgId.isNotBlank() }.associateBy { it.tvgId.lowercase(Locale.ROOT) }
            val byName = channels.associateBy { it.name.normalizedEpgName() }
            programs = rows.mapNotNull { row ->
                val channel = byId[row.channelId.lowercase(Locale.ROOT)] ?: byName[row.channelId.normalizedEpgName()]
                if (channel == null || (selectedChannel != "Toutes" && !channel.name.contains(selectedChannel, ignoreCase = true))) null
                else TvProgram(row.channelId, row.title, row.description, row.start, row.stop, row.sourceUrl, row.importId)
                    .let { it.copy(channelId = channel.name) }
            }.distinctBy { "${it.channelId}|${it.start}|${it.title}" }.sortedBy { it.start }
        }
    }

    LaunchedEffect(Unit) {
        reloadSources()
        while (true) {
            delay(60_000)
            now = System.currentTimeMillis()
        }
    }
    LaunchedEffect(channels, query, selectedChannel, showAll, sources, now) {
        displayProgramLimit = 100
        if (sources.isNotEmpty() && channels.isNotEmpty()) {
            delay(250)
            reloadPrograms()
        } else programs = emptyList()
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121D32))) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(tr(language, "epg_title"), color = Color.White, fontWeight = FontWeight.Bold)
            Text(tr(language, "epg_intro"), color = Color(0xFF9AA8BB), fontSize = 12.sp)
            OutlinedTextField(value = name, onValueChange = { name = it }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, label = { Text(tr(language, "epg_source_name")) })
            OutlinedTextField(value = url, onValueChange = { url = it }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, label = { Text(tr(language, "epg_url")) },
                placeholder = { Text("https://serveur.exemple/epg.xml.gz") })
            Button(onClick = {
                val address = url.trim()
                if (!address.startsWith("https://") && !address.startsWith("http://")) {
                    message = tr(language, "epg_invalid_url")
                } else {
                    loading = true
                    loadingMessage = tr(language, "epg_download")
                    message = tr(language, "epg_importing")
                    scope.launch {
                        runCatching {
                            importXmlTv(context, address, name.trim().ifBlank { runCatching { URL(address).host }.getOrDefault("Guide XMLTV") }, channels)
                        }.onSuccess { count ->
                            message = "$count ${tr(language, "epg_import_success")}"
                            url = ""; name = ""
                            reloadSources()
                            reloadPrograms()
                        }.onFailure { message = it.message ?: "Impossible d’importer ce guide." }
                        loading = false
                        loadingMessage = ""
                    }
                }
            }, enabled = !loading && url.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                if (loading) CircularProgressIndicator() else Text(tr(language, "epg_add_refresh"))
            }
            if (loading) Text(loadingMessage, color = Color(0xFFFFD166), fontSize = 11.sp)
            Text(message, color = Color(0xFF19D4C5), fontSize = 11.sp)

            if (sources.isNotEmpty()) {
                Text("${tr(language, "epg_sources_saved")} · ${sources.size}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                sources.forEach { source ->
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(source.name, color = Color(0xFF19D4C5), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, softWrap = true)
                        Text("${source.count} programmes · ${source.url}", color = Color(0xFF9AA8BB), fontSize = 10.sp, softWrap = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = {
                                url = source.url
                                name = source.name
                            }) { Text(tr(language, "edit")) }
                            TextButton(onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { TvEpgRepository.removeSource(context, source.url) }
                                    reloadSources()
                                    message = tr(language, "epg_source_removed")
                                }
                            }) { Text(tr(language, "delete")) }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { showAll = false; selectedChannel = "Toutes" }) { Text(tr(language, "epg_current_7days")) }
                TextButton(onClick = { showAll = true; selectedChannel = "Toutes" }) { Text(tr(language, "epg_all_history")) }
            }
            OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, label = { Text(tr(language, "epg_search")) })
            OutlinedTextField(value = selectedChannel, onValueChange = { selectedChannel = it.ifBlank { "Toutes" } },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(tr(language, "epg_filter_channel")) })
            Text("${tr(language, "epg_results_count")} : ${programs.size} · ${tr(language, "epg_library_count")} : ${channels.size}", color = Color(0xFF9AA8BB), fontSize = 10.sp)
            if (programs.isEmpty() && sources.isNotEmpty()) Text(tr(language, "epg_no_match"), color = Color(0xFFFFCC80), fontSize = 12.sp)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                programs.take(displayProgramLimit).forEach { program ->
                    val live = program.start <= now && program.stop > now
                    Column(Modifier.fillMaxWidth().background(Color(0xFF1B2A47), RoundedCornerShape(9.dp)).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row {
                            Text(program.channelId, color = Color(0xFF19D4C5), fontWeight = FontWeight.Bold,
                                fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text(if (live) tr(language, "epg_live") else "${timeLabel(program.start, language)} – ${timeLabel(program.stop, language)}",
                                color = if (live) Color(0xFF81C784) else Color(0xFF9AA8BB), fontSize = 10.sp)
                        }
                        Text(program.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        if (program.description.isNotBlank()) Text(program.description, color = Color(0xFF9AA8BB), fontSize = 12.sp, softWrap = true)
                        if (live) {
                            val progress = (((now - program.start).toFloat() / (program.stop - program.start)).coerceIn(0f, 1f) * 100).toInt()
                            Text("${tr(language, "epg_progress")} : $progress %", color = Color(0xFF81C784), fontSize = 10.sp)
                        }
                    }
                }
                if (displayProgramLimit < programs.size) {
                    TextButton(onClick = { displayProgramLimit = (displayProgramLimit + 100).coerceAtMost(programs.size) }) {
                        Text("${tr(language, "show_more_programmes")} (${programs.size - displayProgramLimit})")
                    }
                }
            }
        }
    }
}

private fun String.normalizedEpgName(): String = lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")
private fun timeLabel(timestamp: Long, language: AppLanguage): String = SimpleDateFormat("HH:mm", Locale.forLanguageTag(language.code)).format(Date(timestamp))
