package com.aptv.app.ui

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.MimeTypes
import androidx.media3.session.MediaController
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import com.aptv.app.i18n.AppLanguage
import com.aptv.app.i18n.tr
import com.aptv.app.ui.AptvCastRouteButton
import com.aptv.app.ui.AptvDlnaCastControls

internal data class LiveChannel(
    val name: String,
    val url: String,
    val group: String = "Chaînes",
    val tvgId: String = "",
    val source: String = "Playlist",
    val countryCode: String = "",
    val countryName: String = "",
    val regionNames: List<String> = emptyList(),
    val categoryNames: List<String> = emptyList(),
    val languageCodes: List<String> = emptyList()
)
internal data class SavedTvPlaylist(val name: String, val url: String)

internal data class ChannelSearchEntry(
    val channel: LiveChannel,
    val normalizedText: String,
    val normalizedGroups: Set<String>
)

internal fun buildChannelSearchIndex(channels: List<LiveChannel>): List<ChannelSearchEntry> =
    channels.map { channel ->
        val searchable = buildList {
            add(channel.name)
            add(channel.group)
            add(channel.tvgId)
            add(channel.source)
            add(channel.countryName)
            add(channel.countryCode)
            addAll(channel.regionNames)
            addAll(channel.categoryNames)
            addAll(channel.languageCodes)
        }.joinToString(" ").lowercase(Locale.ROOT)
        ChannelSearchEntry(
            channel = channel,
            normalizedText = searchable,
            normalizedGroups = (channel.categoryNames.ifEmpty { listOf(channel.group) })
                .map { it.lowercase(Locale.ROOT) }.toSet()
        )
    }

internal fun searchChannelIndex(
    index: List<ChannelSearchEntry>,
    query: String,
    selectedGroup: String = "Toutes"
): List<LiveChannel> {
    val normalizedQuery = query.trim().lowercase(Locale.ROOT)
    val group = selectedGroup.lowercase(Locale.ROOT)
    return index.asSequence().filter { entry ->
        (selectedGroup == "Toutes" || group in entry.normalizedGroups) &&
            (normalizedQuery.isBlank() || entry.normalizedText.contains(normalizedQuery))
    }.map { it.channel }.toList()
}


internal fun mergeLiveChannels(existingChannels: List<LiveChannel>, incoming: List<LiveChannel>): List<LiveChannel> {
    val existing = existingChannels.associateBy { it.url }
    return (existingChannels + incoming).groupBy { it.url }.map { (_, versions) ->
        val prior = existing[versions.first().url] ?: versions.first()
        val latest = versions.last()
        latest.copy(
            name = latest.name.ifBlank { prior.name },
            group = latest.group.takeIf { it.isNotBlank() && it != "Chaînes" } ?: prior.group,
            tvgId = latest.tvgId.ifBlank { prior.tvgId },
            source = latest.source.ifBlank { prior.source },
            countryCode = latest.countryCode.ifBlank { prior.countryCode },
            countryName = latest.countryName.ifBlank { prior.countryName },
            regionNames = latest.regionNames.ifEmpty { prior.regionNames },
            categoryNames = latest.categoryNames.ifEmpty { prior.categoryNames },
            languageCodes = latest.languageCodes.ifEmpty { prior.languageCodes }
        )
    }
}

internal object LiveTvStore {
    private const val PREFS = "aptv_live_tv"
    private val revisions = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicLong>()
    private val acceptedRevisions = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val writeLock = Any()
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun get(context: Context, key: String, fallback: String = ""): String = prefs(context).getString(key, fallback) ?: fallback
    fun save(context: Context, values: Map<String, String>) { prefs(context).edit().apply { values.forEach { (key, value) -> putString(key, value) } }.apply() }
    fun nextRevision(key: String): Long = revisions.getOrPut(key) { java.util.concurrent.atomic.AtomicLong(0) }.incrementAndGet()
    fun readChannels(context: Context, key: String): List<LiveChannel> = com.aptv.app.data.TvCatalogueRepository.read(context, key)
    fun writeChannels(context: Context, key: String, channels: List<LiveChannel>) = writeChannels(context, key, nextRevision(key), channels)
    fun writeChannels(context: Context, key: String, revision: Long, channels: List<LiveChannel>) {
        synchronized(writeLock) {
            if (revision < (acceptedRevisions[key] ?: 0L)) return
            com.aptv.app.data.TvCatalogueRepository.write(context, key, channels)
            acceptedRevisions[key] = revision
        }
    }
    fun exportBackup(context: Context): String = com.aptv.app.data.TvCatalogueRepository.exportBackup(context)
    fun restoreBackup(context: Context, json: String): Int = synchronized(writeLock) {
        val restored = com.aptv.app.data.TvCatalogueRepository.restoreBackup(context, json)
        listOf("library_channels", "library_favorites", "library_recent").forEach { key ->
            val barrier = revisions.getOrPut(key) { java.util.concurrent.atomic.AtomicLong(0) }.incrementAndGet()
            acceptedRevisions[key] = barrier
        }
        restored
    }
    fun readPlaylists(context: Context): List<SavedTvPlaylist> =
        com.aptv.app.data.TvCatalogueRepository.readPlaylists(context)

    fun writePlaylists(context: Context, playlists: List<SavedTvPlaylist>) =
        com.aptv.app.data.TvCatalogueRepository.writePlaylists(context, playlists)
}

internal fun parseM3u(content: String): List<LiveChannel> {
    val channels = mutableListOf<LiveChannel>()
    var pendingName = ""
    var pendingGroup = "Chaînes"
    var pendingTvgId = ""
    content.lineSequence().take(100_000).forEach { raw ->
        val line = raw.trim()
        if (line.startsWith("#EXTINF", ignoreCase = true)) {
            val metadata = line.substringAfter("#EXTINF:", "")
            pendingName = metadata.substringAfterLast(",", "").trim()
                .ifBlank { metadata.substringAfter("tvg-name=\"", "").substringBefore("\"") }
                .ifBlank { "Chaîne ${channels.size + 1}" }
            pendingGroup = Regex("group-title=\"([^\"]*)\"")
                .find(metadata)?.groupValues?.getOrNull(1)?.ifBlank { "Chaînes" } ?: "Chaînes"
            pendingTvgId = Regex("tvg-id=\"([^\"]*)\"").find(metadata)?.groupValues?.getOrNull(1).orEmpty()
        } else if (line.isNotBlank() && !line.startsWith("#") &&
            (line.startsWith("http://", true) || line.startsWith("https://", true))) {
            if (channels.size < 10_000) {
                channels += LiveChannel(
                    name = pendingName.ifBlank { "Chaîne ${channels.size + 1}" },
                    url = line,
                    group = pendingGroup,
                    tvgId = pendingTvgId
                )
            }
            pendingName = ""
            pendingGroup = "Chaînes"
            pendingTvgId = ""
        }
    }
    return channels.distinctBy { it.url }
}

private data class IptvGeography(
    val countries: Map<String, String>,
    val regionsByCountry: Map<String, List<String>>
)

@Volatile private var cachedIptvGeography: IptvGeography? = null

private suspend fun getIptvGeography(): IptvGeography {
    cachedIptvGeography?.let { return it }
    val countryArray = downloadMetadataArray("countries")
    val regionArray = downloadMetadataArray("regions")
    val countryMap = buildMap {
        for (i in 0 until countryArray.length()) {
            val item = countryArray.optJSONObject(i) ?: continue
            val code = item.optString("code").uppercase(Locale.ROOT)
            if (code.isNotBlank()) put(code, item.optString("name", code))
        }
    }
    val regionMap = mutableMapOf<String, MutableList<String>>()
    for (i in 0 until regionArray.length()) {
        val item = regionArray.optJSONObject(i) ?: continue
        val name = item.optString("name").ifBlank { item.optString("code") }
        val codes = item.optJSONArray("countries") ?: continue
        for (j in 0 until codes.length()) {
            val code = codes.optString(j).uppercase(Locale.ROOT)
            if (code.isNotBlank()) regionMap.getOrPut(code) { mutableListOf() }.add(name)
        }
    }
    return IptvGeography(countryMap, regionMap.mapValues { it.value.distinct().sorted() })
        .also { cachedIptvGeography = it }
}

private suspend fun enrichCountryAndRegion(channels: List<LiveChannel>): List<LiveChannel> {
    val geography = getIptvGeography()
    return channels.map { channel ->
        val code = channel.countryCode.uppercase(Locale.ROOT)
        channel.copy(
            countryName = geography.countries[code].orEmpty(),
            regionNames = geography.regionsByCountry[code].orEmpty()
        )
    }
}

private data class IptvOrgMetadata(
    val channels: Map<String, JSONObject>,
    val countries: Map<String, String>,
    val categories: Map<String, String>,
    val regionsByCountry: Map<String, List<String>>
)

@Volatile private var cachedIptvOrgMetadata: IptvOrgMetadata? = null

private suspend fun downloadMetadataArray(fileName: String): JSONArray = withContext(Dispatchers.IO) {
    val connection = URL("https://iptv-org.github.io/api/$fileName.json").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "APTV/3.0 Android")
        val code = connection.responseCode
        if (code !in 200..299) error("Métadonnées IPTV-ORG indisponibles ($fileName, HTTP $code).")
        val maxBytes = 12 * 1024 * 1024
        if (connection.contentLengthLong > maxBytes) error("Métadonnées IPTV-ORG trop volumineuses.")
        val bytes = connection.inputStream.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > maxBytes) error("Métadonnées IPTV-ORG trop volumineuses.")
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        JSONArray(bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF"))
    } finally {
        connection.disconnect()
    }
}

private suspend fun getIptvOrgMetadata(): IptvOrgMetadata {
    cachedIptvOrgMetadata?.let { return it }
    val channelArray = downloadMetadataArray("channels")
    val countryArray = downloadMetadataArray("countries")
    val categoryArray = downloadMetadataArray("categories")
    val regionArray = downloadMetadataArray("regions")
    val channelMap = buildMap {
        for (i in 0 until channelArray.length()) {
            val item = channelArray.optJSONObject(i) ?: continue
            val id = item.optString("id")
            if (id.isNotBlank()) put(id, item)
        }
    }
    val countryMap = buildMap {
        for (i in 0 until countryArray.length()) {
            val item = countryArray.optJSONObject(i) ?: continue
            val code = item.optString("code").uppercase(Locale.ROOT)
            if (code.isNotBlank()) put(code, item.optString("name", code))
        }
    }
    val categoryMap = buildMap {
        for (i in 0 until categoryArray.length()) {
            val item = categoryArray.optJSONObject(i) ?: continue
            val id = item.optString("id")
            if (id.isNotBlank()) put(id, item.optString("name", id))
        }
    }
    val regionMap = mutableMapOf<String, MutableList<String>>()
    for (i in 0 until regionArray.length()) {
        val item = regionArray.optJSONObject(i) ?: continue
        val regionName = item.optString("name").ifBlank { item.optString("code") }
        val countryCodes = item.optJSONArray("countries") ?: continue
        for (j in 0 until countryCodes.length()) {
            val code = countryCodes.optString(j).uppercase(Locale.ROOT)
            if (code.isNotBlank()) regionMap.getOrPut(code) { mutableListOf() }.add(regionName)
        }
    }
    return IptvOrgMetadata(
        channels = channelMap,
        countries = countryMap,
        categories = categoryMap,
        regionsByCountry = regionMap.mapValues { it.value.distinct().sorted() }
    ).also { cachedIptvOrgMetadata = it }
}

private suspend fun enrichIptvOrgChannels(channels: List<LiveChannel>): List<LiveChannel> {
    val metadata = getIptvOrgMetadata()
    return channels.map { channel ->
        val item = metadata.channels[channel.tvgId] ?: return@map channel.copy(source = "IPTV-ORG")
        val countryCode = item.optString("country").uppercase(Locale.ROOT)
        val categoryIds = item.optJSONArray("categories")
        val categoryNames = if (categoryIds == null) emptyList() else
            (0 until categoryIds.length()).mapNotNull { metadata.categories[categoryIds.optString(it)] }.distinct()
        channel.copy(
            source = "IPTV-ORG",
            countryCode = countryCode,
            countryName = metadata.countries[countryCode].orEmpty(),
            regionNames = metadata.regionsByCountry[countryCode].orEmpty(),
            categoryNames = categoryNames
        )
    }
}

private fun isDirectFamelackStream(address: String): Boolean {
    val parsed = runCatching { URL(address) }.getOrNull() ?: return false
    if (!parsed.protocol.equals("https", true) && !parsed.protocol.equals("http", true)) return false
    val host = parsed.host.lowercase(Locale.ROOT)
    val webPlayerHosts = listOf("youtube.com", "youtube-nocookie.com", "youtu.be", "vimeo.com", "twitch.tv")
    return webPlayerHosts.none { host == it || host.endsWith(".$it") }
}

private fun parseFamelackJson(content: String, countryCode: String): List<LiveChannel> {
    val channels = mutableListOf<LiveChannel>()
    val array = JSONArray(content)
    for (index in 0 until array.length()) {
        val item = array.optJSONObject(index) ?: continue
        val name = item.optString("name").ifBlank { "Chaîne Famelack ${index + 1}" }
        val streams = item.optJSONObject("sources")?.optJSONArray("streams") ?: continue
        for (streamIndex in 0 until streams.length()) {
            val streamUrl = streams.optString(streamIndex).trim()
            if (!isDirectFamelackStream(streamUrl)) continue
            channels += LiveChannel(
                name = name,
                url = streamUrl,
                group = "Télévision",
                tvgId = item.optString("nanoid"),
                source = "Famelack",
                countryCode = item.optString("country", if (countryCode == "ww") "" else countryCode).uppercase(Locale.ROOT),
                languageCodes = item.optJSONArray("languages")?.let { values -> (0 until values.length()).map { values.optString(it) } } ?: emptyList()
            )
            if (channels.size >= 10_000) return channels.distinctBy { it.url }
        }
    }
    return channels.distinctBy { it.url }
}

private suspend fun downloadFamelackCountry(countryCode: String): List<LiveChannel> =
    withContext(Dispatchers.IO) {
        require(countryCode.matches(Regex("[a-z]{2}"))) { "Code pays invalide." }
        val catalogPath = if (countryCode == "ww") "tv/categories/all.json" else "tv/countries/$countryCode.json"
        val address = "https://raw.githubusercontent.com/famelack/famelack-data/main/$catalogPath"
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 12_000
            connection.readTimeout = 20_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "APTV/2.9 Android")
            val code = connection.responseCode
            if (code !in 200..299) error("Famelack a répondu HTTP $code.")
            val maxBytes = 12 * 1024 * 1024
            if (connection.contentLengthLong > maxBytes) error("Le catalogue dépasse la limite de 12 Mo.")
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > maxBytes) error("Le catalogue dépasse la limite de 12 Mo.")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            val parsed = parseFamelackJson(bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF"), countryCode)
            if (parsed.isEmpty()) error("Aucun flux TV exploitable trouvé pour ce pays.")
            parsed
        } finally {
            connection.disconnect()
        }
    }


/** Resumable app-private download using HTTP Range/If-Range when supported. */
private suspend fun downloadPlaylistToCache(
    context: Context, address: String, onProgress: suspend (Long, Long) -> Unit
): java.io.File = withContext(Dispatchers.IO) {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
        .digest(address.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
    val importDirectory = java.io.File(context.filesDir, "playlist_imports").apply { mkdirs() }
    val part = java.io.File(importDirectory, "aptv_playlist_$digest.part")
    val metadata = java.io.File(importDirectory, "aptv_playlist_$digest.meta")
    val maxBytes = 12L * 1024 * 1024
    var offset = if (part.isFile) part.length() else 0L
    if (offset > maxBytes) { part.delete(); offset = 0L }
    val validators = runCatching { metadata.readLines() }.getOrDefault(emptyList())
    if (part.isFile && validators.getOrNull(2) == "COMPLETE:${part.length()}" && part.length() > 0L) return@withContext part
    val validator = validators.firstOrNull().orEmpty().ifBlank { validators.getOrNull(1).orEmpty() }
    // Without an entity validator, resuming could concatenate two different playlist versions.
    if (offset > 0L && validator.isBlank()) { part.delete(); offset = 0L }
    val connection = URL(address).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 12_000
        connection.readTimeout = 25_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "APTV/3.0 Android")
        if (offset > 0L) {
            connection.setRequestProperty("Range", "bytes=$offset-")
            connection.setRequestProperty("If-Range", validator)
        }
        val code = connection.responseCode
        if (code == 416) {
            part.delete(); metadata.delete()
            error("La reprise du téléchargement a expiré. Relancez le chargement.")
        }
        if (code !in 200..299) error("Le serveur a répondu HTTP $code.")
        val append = offset > 0L && code == HttpURLConnection.HTTP_PARTIAL
        if (append) {
            val range = connection.getHeaderField("Content-Range").orEmpty()
            val rangeStart = Regex("^bytes (\\d+)-", RegexOption.IGNORE_CASE)
                .find(range)?.groupValues?.getOrNull(1)?.toLongOrNull()
            if (rangeStart != offset) {
                part.delete()
                error("La plage de reprise renvoyée par le serveur est incohérente. Relancez le chargement.")
            }
        } else {
            offset = 0L
            part.delete()
        }
        metadata.writeText(connection.getHeaderField("ETag").orEmpty() + "\n" + connection.getHeaderField("Last-Modified").orEmpty())
        val declared = connection.contentLengthLong
        if (declared > maxBytes || offset + declared > maxBytes) {
            part.delete()
            error("La playlist dépasse la limite de 12 Mo.")
        }
        var total = offset
        connection.inputStream.use { input ->
            java.io.FileOutputStream(part, append).use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) error("La playlist dépasse la limite de 12 Mo.")
                    output.write(buffer, 0, n)
                    if (total % (128 * 1024) < n) {
                        output.flush()
                        output.fd.sync()
                        withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { onProgress(total, if (declared > 0) offset + declared else -1L) }
                    }
                }
                output.fd.sync()
            }
        }
        if (part.length() == 0L) error("La playlist téléchargée est vide.")
        metadata.appendText("COMPLETE:${part.length()}\n")
        val firstLine = part.bufferedReader(Charsets.UTF_8).use { it.readLine().orEmpty() }.trimStart()
        if (firstLine.startsWith("<!doctype html", true) || firstLine.startsWith("<html", true)) {
            part.delete()
            error("Le serveur a renvoyé une page Web au lieu d'une playlist M3U.")
        }
        part
    } finally { connection.disconnect() }
}

/** Parses a completed M3U file and commits bounded batches progressively. */
internal suspend fun parsePlaylistFileInBatches(
    file: java.io.File,
    onBatch: suspend (List<LiveChannel>) -> Unit
): Int = withContext(Dispatchers.IO) {
    var pendingName = ""
    var pendingGroup = "Chaînes"
    var pendingTvgId = ""
    var count = 0
    var lineCount = 0
    val batch = ArrayList<LiveChannel>(250)
    val seen = HashSet<String>()
    file.bufferedReader(Charsets.UTF_8).use { reader ->
        while (true) {
            val raw = reader.readLine() ?: break
            lineCount++
            if (lineCount > 300_000) break
            val line = raw.trim()
            if (line.startsWith("#EXTINF", true)) {
                val metadata = line.substringAfter("#EXTINF:", "")
                pendingName = metadata.substringAfterLast(",", "").trim()
                    .ifBlank { metadata.substringAfter("tvg-name=\"", "").substringBefore("\"") }
                    .ifBlank { "Chaîne ${count + batch.size + 1}" }
                pendingGroup = Regex("group-title=\\\"([^\\\"]*)\\\"").find(metadata)
                    ?.groupValues?.getOrNull(1)?.ifBlank { "Chaînes" } ?: "Chaînes"
                pendingTvgId = Regex("tvg-id=\\\"([^\\\"]*)\\\"").find(metadata)
                    ?.groupValues?.getOrNull(1).orEmpty()
            } else if (line.isNotBlank() && !line.startsWith("#") &&
                (line.startsWith("http://", true) || line.startsWith("https://", true))) {
                if (count + batch.size < 10_000 && seen.add(line)) {
                    batch += LiveChannel(
                        pendingName.ifBlank { "Chaîne ${count + batch.size + 1}" },
                        line, pendingGroup, pendingTvgId
                    )
                }
                pendingName = ""
                pendingGroup = "Chaînes"
                pendingTvgId = ""
                if (batch.size >= 250) {
                    val ready = batch.toList()
                    count += ready.size
                    batch.clear()
                    onBatch(ready)
                }
            }
        }
    }
    if (batch.isNotEmpty()) {
        val ready = batch.toList()
        count += ready.size
        onBatch(ready)
    }
    if (count == 0) error("Aucune chaîne M3U valide trouvée dans cette liste.")
    count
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
            val maxBytes = 12 * 1024 * 1024
            val declaredLength = connection.contentLengthLong
            if (declaredLength > maxBytes) error("La playlist dépasse la limite de 12 Mo.")
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > maxBytes) error("La playlist dépasse la limite de 12 Mo.")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            val body = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
            val trimmedBody = body.trimStart()
            if (trimmedBody.startsWith("<!doctype html", true) || trimmedBody.startsWith("<html", true)) {
                error("Le serveur a renvoyé une page Web au lieu d'une playlist M3U.")
            }
            val parsed = parseM3u(body)
            if (parsed.isEmpty()) error("Aucune chaîne M3U valide trouvée dans cette liste.")
            parsed
        } finally {
            connection.disconnect()
        }
    }


/** Optional, conservative availability probe; protected endpoints are not called offline. */
internal suspend fun probeChannelAvailability(address: String): String = withContext(Dispatchers.IO) {
    val parsed = runCatching { URL(address) }.getOrNull()
        ?: return@withContext "Inconnu"
    if (parsed.protocol !in listOf("http", "https")) return@withContext "Inconnu"
    fun request(method: String): Int {
        val connection = parsed.openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 3_500
            connection.readTimeout = 3_500
            connection.instanceFollowRedirects = true
            connection.requestMethod = method
            connection.setRequestProperty("User-Agent", "APTV/3.0 Android")
            if (method == "GET") connection.setRequestProperty("Range", "bytes=0-0")
            connection.responseCode
        } finally { connection.disconnect() }
    }
    runCatching {
        var code = request("HEAD")
        if (code == 405 || code == 501) code = request("GET")
        when {
            code in 200..399 -> "Accessible"
            code == 404 || code == 410 -> "Hors ligne"
            code == 401 || code == 403 -> "Protégé / accès refusé"
            else -> "À vérifier"
        }
    }.getOrDefault("À vérifier")
}

@Composable
fun LiveTvScreen(controller: MediaController?, tvMode: Boolean = false, language: AppLanguage = AppLanguage.FRENCH) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val compactWidth = configuration.screenWidthDp < 360
    val largeText = configuration.fontScale >= 1.25f
    val scope = rememberCoroutineScope()
    val savedReceiver = remember { LiveTvStore.get(context, "receiver") }
    val savedPlaylist = remember { LiveTvStore.get(context, "playlist") }
    var receiver by remember { mutableStateOf(savedReceiver) }
    var playlistUrl by remember { mutableStateOf(savedPlaylist) }
    var channels by remember { mutableStateOf(emptyList<LiveChannel>()) }
    var libraryLoaded by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var currentChannel by remember { mutableStateOf<LiveChannel?>(null) }
    var playbackStatus by remember { mutableStateOf("idle") }
    var message by remember { mutableStateOf("Choisissez une liste de chaînes publiques ou ajoutez votre propre playlist M3U.") }
    var selectedGroup by remember { mutableStateOf("Toutes") }
    var libraryTab by remember { mutableStateOf("Toutes") }
    var favorites by remember { mutableStateOf(emptyList<LiveChannel>()) }
    var recent by remember { mutableStateOf(emptyList<LiveChannel>()) }
    var savedPlaylists by remember { mutableStateOf(emptyList<SavedTvPlaylist>()) }
    var playlistName by remember { mutableStateOf("") }
    var catalogCountryCode by remember { mutableStateOf("bj") }
    var displayLimit by remember { mutableStateOf(100) }
    var filteredChannels by remember { mutableStateOf(emptyList<LiveChannel>()) }
    var availability by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var checkingAvailability by remember { mutableStateOf(false) }
    var catalogSource by remember { mutableStateOf("IPTV-ORG") }

    val groups = remember(channels) {
        listOf("Toutes") + channels.flatMap { channel ->
            channel.categoryNames.ifEmpty { listOf(channel.group) }
        }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val libraryChannels = when (libraryTab) {
        "Favoris" -> favorites
        "Historique" -> recent
        else -> channels
    }
    // Normalize searchable fields once per library revision, not on every keystroke.
    val searchIndex = remember(channels, favorites, recent, libraryTab) {
        buildChannelSearchIndex(libraryChannels)
    }
    LaunchedEffect(searchIndex, search, selectedGroup, libraryTab) {
        delay(100)
        filteredChannels = withContext(Dispatchers.Default) {
            searchChannelIndex(
                searchIndex,
                search,
                if (libraryTab == "Toutes") selectedGroup else "Toutes"
            )
        }
        displayLimit = 100
    }
    fun toggleFavorite(channel: LiveChannel) {
        favorites = if (favorites.any { it.url == channel.url }) favorites.filterNot { it.url == channel.url }
            else (listOf(channel) + favorites).take(500)
        val savedFavorites = favorites
        val revision = LiveTvStore.nextRevision("library_favorites")
        scope.launch(Dispatchers.IO) {
            LiveTvStore.writeChannels(context, "library_favorites", revision, savedFavorites)
        }
    }
    fun recordRecent(channel: LiveChannel) {
        recent = (listOf(channel) + recent.filterNot { it.url == channel.url }).take(50)
        val savedRecent = recent
        val revision = LiveTvStore.nextRevision("library_recent")
        scope.launch(Dispatchers.IO) {
            LiveTvStore.writeChannels(context, "library_recent", revision, savedRecent)
        }
    }

    fun mergeChannels(incoming: List<LiveChannel>): Int {
        val merged = mergeLiveChannels(channels, incoming).take(10_000)
        channels = merged
        val revision = LiveTvStore.nextRevision("library_channels")
        scope.launch(Dispatchers.IO) { LiveTvStore.writeChannels(context, "library_channels", revision, merged) }
        return merged.size
    }

    fun load(url: String, sourceLabel: String = "Playlist", regionLabel: String = "Personnelle") {
        if (!libraryLoaded) {
            message = "Patientez pendant le chargement de votre bibliothèque TV."
            return
        }
        val clean = url.trim()
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
            message = "Saisissez une adresse HTTP ou HTTPS valide."
            return
        }
        loading = true
        playlistUrl = clean
        LiveTvStore.save(context, mapOf(
            "playlist_import_pending" to clean,
            "playlist_import_pending_source" to sourceLabel,
            "playlist_import_pending_region" to regionLabel
        ))
        message = "Connexion à la source TV…"
        scope.launch {
            try {
                val file = downloadPlaylistToCache(context, clean) { received, total ->
                    val receivedMb = received / (1024.0 * 1024.0)
                    message = if (total > 0L) {
                        "Téléchargement : %.1f / %.1f Mo…".format(Locale.ROOT, receivedMb, total / (1024.0 * 1024.0))
                    } else "Téléchargement : %.1f Mo…".format(Locale.ROOT, receivedMb)
                }
                var imported = 0
                val importedTotal = parsePlaylistFileInBatches(file) { batch ->
                    val attributed = if (sourceLabel == "IPTV-ORG") {
                        runCatching { enrichIptvOrgChannels(batch) }.getOrElse {
                            batch.map { it.copy(source = sourceLabel) }
                        }
                    } else {
                        batch.map { it.copy(source = sourceLabel, group = it.group.ifBlank { "Chaînes" }) }
                    }
                    val snapshot = withContext(Dispatchers.Main.immediate) {
                        mergeLiveChannels(channels, attributed).take(10_000).also { channels = it }
                    }
                    val revision = LiveTvStore.nextRevision("library_channels")
                    withContext(Dispatchers.IO) {
                        LiveTvStore.writeChannels(context, "library_channels", revision, snapshot)
                    }
                    imported += attributed.size
                    withContext(Dispatchers.Main.immediate) {
                        message = "Import progressif : $imported chaîne(s) traitée(s), ${snapshot.size} dans la bibliothèque…"
                    }
                }
                file.delete()
                java.io.File(file.parentFile, file.name.removeSuffix(".part") + ".meta").delete()
                playlistUrl = clean
                LiveTvStore.save(context, mapOf("playlist" to clean, "playlist_import_pending" to "", "playlist_import_pending_source" to "", "playlist_import_pending_region" to ""))
                message = "$importedTotal chaîne(s) importée(s) depuis $sourceLabel · ${channels.size} au total. Votre bibliothèque existante a été conservée."
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(clean.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
                val partialFile = java.io.File(java.io.File(context.filesDir, "playlist_imports"), "aptv_playlist_$digest.part")
                val partial = partialFile.isFile && partialFile.length() > 0L
                if (!partial) LiveTvStore.save(context, mapOf(
                    "playlist_import_pending" to "",
                    "playlist_import_pending_source" to "",
                    "playlist_import_pending_region" to ""
                ))
                message = (error.message ?: "Impossible de charger la playlist.") +
                    if (partial) " Les données partielles sont conservées ; APTV reprendra automatiquement cet import au prochain démarrage si le serveur accepte HTTP Range." else ""
            } finally {
                loading = false
            }
        }
    }

    fun loadFamelack(countryCode: String) {
        if (!libraryLoaded) {
            message = "Patientez pendant le chargement de votre bibliothèque TV."
            return
        }
        loading = true
        message = "Chargement du catalogue Famelack…"
        scope.launch {
            runCatching {
                val result = downloadFamelackCountry(countryCode)
                runCatching { enrichCountryAndRegion(result) }.getOrElse { result }
            }
                .onSuccess { result ->
                    val totalChannels = mergeChannels(result)
                    message = "${result.size} flux Famelack ajoutés ou déjà présents · $totalChannels flux cumulés."
                }
                .onFailure { error ->
                    message = error.message ?: "Impossible de charger le catalogue Famelack."
                }
            loading = false
        }
    }

    LaunchedEffect(search, selectedGroup, libraryTab, catalogSource) { displayLimit = 100 }

    // Read the local library off the UI thread. Large imported catalogues must
    // never be parsed synchronously during Compose screen creation.
    LaunchedEffect(Unit) {
        val stored = withContext(Dispatchers.IO) {
            Triple(
                LiveTvStore.readChannels(context, "library_channels"),
                LiveTvStore.readChannels(context, "library_favorites"),
                LiveTvStore.readChannels(context, "library_recent")
            ) to LiveTvStore.readPlaylists(context)
        }
        channels = stored.first.first
        favorites = stored.first.second
        recent = stored.first.third
        savedPlaylists = stored.second
        libraryLoaded = true
    }

    // Resume a pending import after process/app restart, even when the library already has channels.
    LaunchedEffect(libraryLoaded) {
        if (libraryLoaded) {
            val pending = LiveTvStore.get(context, "playlist_import_pending")
            val pendingSource = LiveTvStore.get(context, "playlist_import_pending_source", "Playlist")
            val pendingRegion = LiveTvStore.get(context, "playlist_import_pending_region", "Personnelle")
            if (pending.startsWith("http://") || pending.startsWith("https://")) {
                load(pending, pendingSource.ifBlank { "Playlist" }, pendingRegion)
            } else if (channels.isEmpty() &&
                (savedPlaylist.startsWith("http://") || savedPlaylist.startsWith("https://"))) {
                load(savedPlaylist)
            }
        }
    }

    fun play(channel: LiveChannel) {
        val player = controller
        if (player == null) {
            playbackStatus = "error"
            message = "Le lecteur n'est pas prêt. Réessayez dans quelques secondes."
            return
        }
        val parsed = runCatching { android.net.Uri.parse(channel.url) }.getOrNull()
        if (parsed == null || parsed.scheme !in listOf("http", "https") || parsed.host.isNullOrBlank()) {
            playbackStatus = "error"
            message = "Adresse du flux invalide : cette chaîne ne peut pas être ouverte."
            return
        }
        try {
            val itemBuilder = MediaItem.Builder()
                .setUri(parsed)
                .setMediaId(channel.url)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(channel.name).build())
            val path = parsed.path.orEmpty().lowercase(Locale.ROOT)
            when {
                path.endsWith(".m3u8") -> itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                path.endsWith(".mpd") -> itemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
            }
            currentChannel = channel
            playbackStatus = "buffering"
            recordRecent(channel)
            player.stop()
            player.setMediaItem(itemBuilder.build())
            player.prepare()
            player.play()
            message = "Connexion au flux : ${channel.name}…"
        } catch (error: Exception) {
            playbackStatus = "error"
            message = "Impossible de démarrer ${channel.name} : ${error.localizedMessage ?: "erreur du lecteur"}. Essayez un autre flux."
        }
    }

    DisposableEffect(controller, currentChannel) {
        val player = controller
        if (player == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    when (state) {
                        Player.STATE_BUFFERING -> {
                            playbackStatus = "buffering"
                            message = currentChannel?.let { "Mise en mémoire tampon : ${it.name}…" } ?: "Connexion au flux…"
                        }
                        Player.STATE_READY -> {
                            playbackStatus = "playing"
                            message = currentChannel?.let { "Lecture en cours : ${it.name}" } ?: "Lecture en cours."
                        }
                        Player.STATE_ENDED -> {
                            playbackStatus = "ended"
                            message = "Le flux est terminé. Vous pouvez relancer la chaîne."
                        }
                        Player.STATE_IDLE -> if (playbackStatus != "error") playbackStatus = "idle"
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    playbackStatus = "error"
                    val reason = when (error.errorCode) {
                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Connexion impossible ou délai dépassé."
                        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "Le serveur refuse la lecture ou le flux n'existe plus."
                        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> "Format de flux invalide ou playlist endommagée."
                        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> "Format vidéo ou audio non pris en charge."
                        PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> "Le direct a changé de position. Relancez la chaîne."
                        else -> "Flux indisponible, bloqué ou incompatible."
                    }
                    val name = currentChannel?.name ?: "Cette chaîne"
                    message = "$name : $reason Vous pouvez réessayer ou choisir une autre source."
                }
            }
            player.addListener(listener)
            onDispose { player.removeListener(listener) }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .background(Color(0xFF070B16))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = when { tvMode -> 32.dp; compactWidth -> 10.dp; else -> 16.dp }, vertical = if (tvMode) 28.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (tvMode) 18.dp else if (largeText) 18.dp else 12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF14233B)),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(if (tvMode) 24.dp else 18.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(tr(language, "live_tv_title").uppercase(Locale.ROOT), color = Color(0xFF19D4C5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(tr(language, "internet_tv"), color = Color.White, fontSize = if (tvMode) 27.sp else 23.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AptvCastRouteButton()
                        Text("Caster", color = Color(0xFF9AA8BB), fontSize = 10.sp)
                    }
                }
                Text(
                    "Retrouvez vos chaînes, vos favoris et vos sources au même endroit. La disponibilité dépend du diffuseur et du pays.",
                    color = Color(0xFFB4C1D3), fontSize = if (tvMode) 13.sp else 12.sp, softWrap = true
                )
                Text(
                    tr(language, if (tvMode) "tv_remote_hint" else "mobile_hint"),
                    color = Color(0xFF9AA8BB), fontSize = 11.sp, softWrap = true
                )
            }
        }

        TvBackupControls {
            scope.launch {
                val restored = withContext(Dispatchers.IO) {
                    Triple(
                        LiveTvStore.readChannels(context, "library_channels"),
                        LiveTvStore.readChannels(context, "library_favorites"),
                        LiveTvStore.readChannels(context, "library_recent")
                    )
                }
                channels = restored.first
                favorites = restored.second
                recent = restored.third
                savedPlaylists = LiveTvStore.readPlaylists(context)
                displayLimit = 100
                selectedGroup = "Toutes"
                libraryTab = "Toutes"
                search = ""
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111E32)),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(if (tvMode) 18.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Text(tr(language, "public_channels"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("Navigation unifiée : choisissez une source, indiquez un pays (code ISO à 2 lettres) ou chargez le catalogue mondial. Vos imports sont ajoutés à la bibliothèque sans effacer les chaînes existantes.", color = Color(0xFF9AA8BB), fontSize = 12.sp)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("IPTV-ORG", "Famelack", "Free-TV").forEach { source ->
                        TextButton(onClick = { catalogSource = source }) {
                            Text(
                                if (catalogSource == source) "• $source" else source,
                                color = if (catalogSource == source) Color(0xFF19D4C5) else Color.White
                            )
                        }
                    }
                }
                if (catalogSource == "Free-TV") {
                    Text("Free-TV propose ici son catalogue mondial. Le choix d’un pays n’est pas disponible pour cette source.", color = Color(0xFF9AA8BB), fontSize = 11.sp)
                } else {
                    OutlinedTextField(
                        value = catalogCountryCode,
                        onValueChange = { value ->
                            catalogCountryCode = value.filter { it.isLetter() }.take(2).lowercase(Locale.ROOT)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Code pays ISO-2 (ex. BJ, CI, SN, TG, NG)") },
                        placeholder = { Text("BJ") }
                    )
                    Button(
                        onClick = {
                            val code = catalogCountryCode.trim().lowercase(Locale.ROOT)
                            if (!code.matches(Regex("[a-z]{2}"))) {
                                message = "Saisissez un code pays ISO à deux lettres."
                            } else if (catalogSource == "IPTV-ORG") {
                                val address = "https://iptv-org.github.io/iptv/countries/$code.m3u"
                                playlistUrl = address
                                load(address, "IPTV-ORG", "Pays ${code.uppercase(Locale.ROOT)}")
                            } else {
                                loadFamelack(code)
                            }
                        },
                        enabled = !loading && catalogCountryCode.length == 2,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (loading) "Chargement…" else "Charger ce pays")
                    }
                }
                OutlinedButton(
                    onClick = {
                        when (catalogSource) {
                            "IPTV-ORG" -> {
                                val address = "https://iptv-org.github.io/iptv/index.m3u"
                                playlistUrl = address
                                load(address, "IPTV-ORG", "Monde")
                            }
                            "Famelack" -> loadFamelack("ww")
                            else -> {
                                val address = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8"
                                playlistUrl = address
                                load(address, "Free-TV", "Monde")
                            }
                        }
                    },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Charger le catalogue mondial")
                }
                Text("Ou ajoutez votre propre liste M3U / M3U8 :", color = Color.White, fontSize = 12.sp)
                OutlinedTextField(
                    value = playlistUrl, onValueChange = { playlistUrl = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("URL de playlist M3U / M3U8") },
                    placeholder = { Text("https://serveur.exemple/playlist.m3u") }
                )
                Button(onClick = { load(playlistUrl) }, enabled = !loading && playlistUrl.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                    if (loading) CircularProgressIndicator()
                    else Text(tr(language, "load_channels"))
                }
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Nom à donner à cette playlist") },
                    placeholder = { Text("Ex. Mes chaînes africaines") }
                )
                TextButton(
                    onClick = {
                        val address = playlistUrl.trim()
                        if (address.startsWith("http://") || address.startsWith("https://")) {
                            val title = playlistName.trim().ifBlank { runCatching { URL(address).host }.getOrDefault("Ma playlist") }
                            savedPlaylists = (listOf(SavedTvPlaylist(title, address)) + savedPlaylists.filterNot { it.url == address }).take(30)
                            LiveTvStore.writePlaylists(context, savedPlaylists)
                            playlistName = ""
                            message = "Playlist ajoutée à votre bibliothèque personnelle."
                        } else message = "Saisissez d’abord une URL de playlist valide."
                    },
                    enabled = playlistUrl.isNotBlank()
                ) { Text("＋ Enregistrer dans ma bibliothèque") }
                if (savedPlaylists.isNotEmpty()) {
                    Text("MES PLAYLISTS ENREGISTRÉES", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    savedPlaylists.forEach { saved ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable { playlistUrl = saved.url; load(saved.url) }) {
                                Text(saved.name, color = Color(0xFF19D4C5), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(saved.url, color = Color(0xFF9AA8BB), fontSize = 9.sp, maxLines = 1)
                            }
                            TextButton(onClick = {
                                savedPlaylists = savedPlaylists.filterNot { it.url == saved.url }
                                LiveTvStore.writePlaylists(context, savedPlaylists)
                            }) { Text(tr(language, "remove"), color = Color(0xFFFF8A80), fontSize = 10.sp) }
                        }
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111E32)),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(if (tvMode) 18.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Récepteur satellite réseau", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
                    }) { Text(tr(language, "save")) }
                }
            }
        }



        // Keep EPG composition bounded; the full catalogue can contain thousands
        // of entries and is browsed through the bounded channel list below.
        EpgGuideSection(channels.map { TvGuideChannel(it.name, it.url, it.tvgId) }, language)

        Card(
            colors = CardDefaults.cardColors(
                containerColor = when (playbackStatus) {
                    "error" -> Color(0xFF3A2028)
                    "playing" -> Color(0xFF12352F)
                    else -> Color(0xFF14233B)
                }
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (playbackStatus == "buffering") CircularProgressIndicator(modifier = Modifier.height(20.dp), strokeWidth = 2.dp)
                Text(
                    message.ifBlank { "Prêt à regarder." },
                    color = if (playbackStatus == "error") Color(0xFFFFB4AB) else Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (playbackStatus == "error" && currentChannel != null) {
            TextButton(onClick = { currentChannel?.let { play(it) } }) {
                Text("↻ Réessayer la lecture", color = Color(0xFFFFD166))
            }
        }
        AptvDlnaCastControls(
            mediaUrl = currentChannel?.url,
            mediaTitle = currentChannel?.name ?: "Chaîne APTV"
        )
        if (controller?.currentMediaItem != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF101A2B)),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(currentChannel?.name ?: "Lecture en cours", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp))
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().height(if (tvMode) 300.dp else 205.dp),
                        factory = { PlayerView(it).apply { player = controller; useController = true; keepScreenOn = true; resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT } },
                        update = { it.player = controller }
                    )
                }
            }
        }
        if (channels.isNotEmpty() || favorites.isNotEmpty() || recent.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF111E32)),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(if (tvMode) 18.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr(language, "my_tv_library"), color = Color(0xFF19D4C5), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Favoris et historique sont conservés sur cet appareil, même après fermeture de l’application.", color = Color(0xFF9AA8BB), fontSize = 11.sp)
                }
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "Toutes" to tr(language, "all"),
                    "Favoris" to tr(language, "favorites"),
                    "Historique" to tr(language, "history")
                ).forEach { (tab, label) ->
                    TextButton(onClick = { libraryTab = tab; selectedGroup = "Toutes" }) {
                        Text(if (libraryTab == tab) "• $label" else label, color = if (libraryTab == tab) Color(0xFF19D4C5) else Color.White)
                    }
                }
            }
            Text(
                when (libraryTab) {
                    "Favoris" -> "MES CHAÎNES FAVORITES · ${favorites.size}"
                    "Historique" -> "RÉCEMMENT REGARDÉES · ${recent.size}"
                    else -> "CHAÎNES DISPONIBLES · ${channels.size}"
                },
                color = Color.White, fontWeight = FontWeight.Bold
            )
            OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr(language, "search_channel")) })
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        checkingAvailability = true
                        scope.launch {
                            val candidates = filteredChannels.take(20)
                            val checked = coroutineScope {
                                val semaphore = Semaphore(4)
                                candidates.map { channel ->
                                    async(Dispatchers.IO) {
                                        semaphore.withPermit { channel.url to probeChannelAvailability(channel.url) }
                                    }
                                }.awaitAll().toMap()
                            }
                            availability = availability + checked
                            checkingAvailability = false
                        }
                    },
                    enabled = !checkingAvailability && filteredChannels.isNotEmpty()
                ) {
                    Text(if (checkingAvailability) "Vérification…" else "Vérifier disponibilité (20 premières)")
                }
                if (availability.isNotEmpty()) {
                    Text("${availability.values.count { it == "Accessible" }} accessibles · ${availability.values.count { it == "Hors ligne" }} hors ligne",
                        color = Color(0xFF9AA8BB), fontSize = 10.sp)
                }
            }
            if (libraryTab == "Toutes") Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                groups.forEach { group ->
                    TextButton(onClick = { selectedGroup = group }) {
                        Text(if (selectedGroup == group) "• ${if (group == "Toutes") tr(language, "all") else group}" else if (group == "Toutes") tr(language, "all") else group, color = if (selectedGroup == group) Color(0xFF19D4C5) else Color.White, fontSize = 11.sp)
                    }
                }
            }
            if (filteredChannels.isEmpty()) {
                Text(
                    when (libraryTab) {
                        "Favoris" -> "Aucun favori pour le moment. Ouvrez Toutes et appuyez sur ☆ sur une chaîne."
                        "Historique" -> "Votre historique apparaîtra ici après votre première lecture."
                        else -> tr(language, "no_channels")
                    },
                    color = Color(0xFF9AA8BB), fontSize = 12.sp
                )
            }
            Text(
                "Affichage de ${minOf(filteredChannels.size, displayLimit)} chaîne(s) sur ${filteredChannels.size}.",
                color = Color(0xFF9AA8BB), fontSize = 11.sp
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                filteredChannels.take(displayLimit).forEach { channel ->
                    val isFavorite = favorites.any { it.url == channel.url }
                    var channelFocused by remember(channel.url) { mutableStateOf(false) }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF172740)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(if (tvMode) 18.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(
                                Modifier.weight(1f)
                                    .border(if (channelFocused) 2.dp else 0.dp, if (channelFocused) Color(0xFF19D4C5) else Color.Transparent, RoundedCornerShape(8.dp))
                                    .onFocusChanged { channelFocused = it.isFocused }
                                    .semantics { contentDescription = "Lire ${channel.name}"; role = Role.Button }
                                    .clickable { play(channel) }
                                    .padding(6.dp)
                            ) {
                                Text(channel.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = if (tvMode) 17.sp else 14.sp)
                                Text(
                                    listOf(
                                        channel.countryName.ifBlank { channel.countryCode },
                                        channel.regionNames.take(2).joinToString(" / "),
                                        channel.categoryNames.take(2).joinToString(" / "),
                                        channel.languageCodes.take(3).joinToString(", "),
                                        channel.source
                                    ).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { channel.group },
                                    color = Color(0xFF9AA8BB), fontSize = if (tvMode) 13.sp else 11.sp
                                )
                                availability[channel.url]?.let { status ->
                                    Text("Disponibilité : $status", color = when (status) {
                                        "Accessible" -> Color(0xFF80CBC4)
                                        "Hors ligne" -> Color(0xFFFF8A80)
                                        else -> Color(0xFFFFD166)
                                    }, fontSize = 10.sp)
                                }
                            }
                            TextButton(
                                onClick = { toggleFavorite(channel) },
                                modifier = Modifier.semantics {
                                    contentDescription = if (isFavorite) "Retirer ${channel.name} des favoris" else "Ajouter ${channel.name} aux favoris"
                                    role = Role.Button
                                }
                            ) {
                                Text(if (isFavorite) "★" else "☆", color = Color(0xFFFFD166), fontSize = 20.sp)
                            }
                            TextButton(
                                onClick = { play(channel) },
                                modifier = Modifier.semantics { contentDescription = "Lire ${channel.name}"; role = Role.Button }
                            ) {
                                Text("▶", color = Color(0xFF19D4C5))
                            }
                        }
                    }
                }
            }
            if (displayLimit < filteredChannels.size) {
                TextButton(
                    onClick = { displayLimit = (displayLimit + 100).coerceAtMost(filteredChannels.size) },
                    modifier = Modifier.semantics { contentDescription = tr(language, "show_more_channels"); role = Role.Button }
                ) {
                    Text("${tr(language, "show_more_channels")} (${filteredChannels.size - displayLimit})", color = Color(0xFF19D4C5))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
