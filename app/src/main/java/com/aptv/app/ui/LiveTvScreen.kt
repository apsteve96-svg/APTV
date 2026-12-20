package com.aptv.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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

private data class LiveChannel(
    val name: String,
    val url: String,
    val group: String = "Chaînes",
    val tvgId: String = "",
    val browserOnly: Boolean = false
)
private data class SavedTvPlaylist(val name: String, val url: String)

private data class TvCountry(val code: String, val name: String, val channelCount: Int = 0)

private fun frenchCountryName(country: TvCountry): String {
    val code = country.code.trim().uppercase(Locale.ROOT)
    if (code.matches(Regex("^[A-Z]{2}$"))) {
        val localized = Locale("", code).getDisplayCountry(Locale.FRENCH).trim()
        if (localized.isNotBlank() && !localized.equals(code, ignoreCase = true)) return localized
    }
    return country.name.trim().replace("_", " ").split(Regex("\\s+")).joinToString(" ") { word ->
        word.lowercase(Locale.FRENCH).replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.FRENCH) else it.toString() }
    }
}

private suspend fun fetchCatalogText(address: String, maxBytes: Int = 24 * 1024 * 1024): String = withContext(Dispatchers.IO) {
    val connection = URL(address).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 15_000
        connection.readTimeout = 35_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "APTV/3.1 Android")
        val code = connection.responseCode
        if (code !in 200..299) error("Catalogue indisponible (HTTP $code).")
        if (connection.contentLengthLong > maxBytes) error("Le catalogue dépasse la taille autorisée.")
        val bytes = connection.inputStream.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > maxBytes) error("Le catalogue dépasse la taille autorisée.")
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
    } finally { connection.disconnect() }
}

private suspend fun downloadCountryCatalog(source: String): List<TvCountry> {
    val result = when (source) {
        "Famelack" -> {
            val root = JSONObject(fetchCatalogText("https://raw.githubusercontent.com/famelack/famelack-data/main/tv/countries_metadata.json"))
            buildList {
                val keys = root.keys()
                while (keys.hasNext()) {
                    val code = keys.next()
                    val item = root.optJSONObject(code) ?: continue
                    val count = item.optInt("channelCount", 0)
                    if (item.optBoolean("hasChannels", false) && count > 0) {
                        add(TvCountry(code.lowercase(Locale.ROOT), item.optString("country", code), count))
                    }
                }
            }
        }
        "IPTV-ORG" -> {
            val countries = JSONArray(fetchCatalogText("https://iptv-org.github.io/api/countries.json"))
            val channels = JSONArray(fetchCatalogText("https://iptv-org.github.io/api/channels.json"))
            val counts = HashMap<String, Int>()
            for (i in 0 until channels.length()) {
                val channel = channels.optJSONObject(i) ?: continue
                val code = channel.optString("country").trim().uppercase(Locale.ROOT)
                if (code.matches(Regex("^[A-Z]{2}$"))) counts[code] = (counts[code] ?: 0) + 1
            }
            buildList {
                for (i in 0 until countries.length()) {
                    val item = countries.optJSONObject(i) ?: continue
                    val code = item.optString("code").uppercase(Locale.ROOT)
                    val count = counts[code] ?: 0
                    if (count > 0) add(TvCountry(code.lowercase(Locale.ROOT), item.optString("name", code), count))
                }
            }
        }
        "Free-TV" -> {
            val files = JSONArray(fetchCatalogText("https://api.github.com/repos/Free-TV/IPTV/contents/playlists"))
            buildList {
                for (i in 0 until files.length()) {
                    val item = files.optJSONObject(i) ?: continue
                    val file = item.optString("name")
                    if (!file.startsWith("playlist_") || !file.endsWith(".m3u8")) continue
                    val slug = file.removePrefix("playlist_").removeSuffix(".m3u8")
                    if (slug.startsWith("zz_") || slug.endsWith("_vod") || slug.isBlank()) continue
                    val name = slug.split("_").joinToString(" ") { part ->
                        part.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
                    }
                    add(TvCountry(slug, name))
                }
            }
        }
        else -> emptyList()
    }
    return result.distinctBy { it.code.lowercase(Locale.ROOT) }
        .sortedBy { it.name.lowercase(Locale.ROOT) }
}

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

    fun readChannels(context: Context, key: String): List<LiveChannel> {
        val raw = get(context, key)
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val url = item.optString("url")
                if (!url.startsWith("http://") && !url.startsWith("https://")) return@mapNotNull null
                LiveChannel(item.optString("name", "Chaîne"), url, item.optString("group", "Chaînes"), item.optString("tvgId"), item.optBoolean("browserOnly", false))
            }
        }.getOrDefault(emptyList())
    }

    fun writeChannels(context: Context, key: String, channels: List<LiveChannel>) {
        val array = JSONArray()
        channels.forEach { channel ->
            array.put(JSONObject().put("name", channel.name).put("url", channel.url).put("group", channel.group).put("tvgId", channel.tvgId).put("browserOnly", channel.browserOnly))
        }
        save(context, mapOf(key to array.toString()))
    }

    fun readPlaylists(context: Context): List<SavedTvPlaylist> {
        val raw = get(context, "library_playlists")
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val url = item.optString("url")
                if (!url.startsWith("http://") && !url.startsWith("https://")) return@mapNotNull null
                SavedTvPlaylist(item.optString("name", "Ma playlist"), url)
            }
        }.getOrDefault(emptyList())
    }

    fun writePlaylists(context: Context, playlists: List<SavedTvPlaylist>) {
        val array = JSONArray()
        playlists.forEach { playlist ->
            array.put(JSONObject().put("name", playlist.name).put("url", playlist.url))
        }
        save(context, mapOf("library_playlists" to array.toString()))
    }
}

private fun canonicalStreamUrl(raw: String): String {
    val value = raw.trim()
    return runCatching {
        val uri = Uri.parse(value)
        val scheme = uri.scheme.orEmpty().lowercase(Locale.ROOT)
        val host = uri.host.orEmpty().lowercase(Locale.ROOT)
        val port = when {
            scheme == "http" && uri.port == 80 -> -1
            scheme == "https" && uri.port == 443 -> -1
            else -> uri.port
        }
        Uri.Builder().scheme(scheme).encodedAuthority(host + if (port >= 0) ":$port" else "")
            .encodedPath(uri.encodedPath ?: "").encodedQuery(uri.encodedQuery).build().toString()
    }.getOrDefault(value.substringBefore("#"))
}

private fun channelNameKey(name: String): String =
    java.text.Normalizer.normalize(name.trim(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()

/** Identical stream URLs collapse into one entry; same-name channels with different URLs remain selectable. */
private fun smartDeduplicateChannels(input: List<LiveChannel>): List<LiveChannel> {
    val byUrl = LinkedHashMap<String, LiveChannel>()
    input.forEach { channel ->
        val key = canonicalStreamUrl(channel.url)
        val previous = byUrl[key]
        byUrl[key] = if (previous == null) channel.copy(url = channel.url.trim()) else previous.copy(
            name = previous.name.ifBlank { channel.name },
            group = previous.group.ifBlank { channel.group },
            tvgId = previous.tvgId.ifBlank { channel.tvgId },
            browserOnly = previous.browserOnly || channel.browserOnly
        )
    }
    val unique = byUrl.values.toList()
    val counts = unique.groupingBy { channelNameKey(it.name) }.eachCount()
    val usedLabels = HashSet<String>()
    return unique.map { channel ->
        val key = channelNameKey(channel.name)
        if (key.isBlank() || (counts[key] ?: 0) < 2) {
            usedLabels.add(key)
            channel
        } else {
            val qualifier = channel.group.trim().takeIf { it.isNotBlank() && !it.equals("Chaînes", true) }
                ?: Uri.parse(channel.url).host.orEmpty().ifBlank { "Autre flux" }
            val base = "${channel.name} · ${qualifier}"
            var label = base
            var variant = 2
            while (!usedLabels.add(channelNameKey(label))) {
                label = "${base} · Flux ${variant++}"
            }
            channel.copy(name = label)
        }
    }
}

private fun parseM3u(content: String): List<LiveChannel> {
    val channels = mutableListOf<LiveChannel>()
    var pendingName = ""
    var pendingGroup = "Chaînes"
    var pendingTvgId = ""
    content.lineSequence().forEach { raw ->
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
            channels += LiveChannel(
                name = pendingName.ifBlank { "Chaîne ${channels.size + 1}" },
                url = line,
                group = pendingGroup,
                tvgId = pendingTvgId
            )
            pendingName = ""
            pendingGroup = "Chaînes"
            pendingTvgId = ""
        }
    }
    return smartDeduplicateChannels(channels)
}

private fun isBrowserOnlyStream(address: String): Boolean {
    val uri = runCatching { Uri.parse(address) }.getOrNull() ?: return true
    val host = uri.host.orEmpty().lowercase(Locale.ROOT)
    val path = uri.path.orEmpty().lowercase(Locale.ROOT)
    return host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com") ||
        host == "youtube-nocookie.com" || host.endsWith(".youtube-nocookie.com") ||
        host == "twitch.tv" || host.endsWith(".twitch.tv") ||
        host == "dailymotion.com" || host.endsWith(".dailymotion.com") ||
        host == "facebook.com" || host.endsWith(".facebook.com") ||
        path.endsWith(".html") || path.endsWith(".htm")
}

private fun parseFamelackJson(content: String, countryCode: String): List<LiveChannel> {
    val array = JSONArray(content)
    val channels = ArrayList<LiveChannel>()
    for (index in 0 until array.length()) {
        val item = array.optJSONObject(index) ?: continue
        val name = item.optString("name").trim().ifBlank { "Chaîne ${index + 1}" }
        val sources = item.optJSONObject("sources")?.optJSONArray("streams") ?: continue
        val streams = (0 until sources.length()).mapNotNull { streamIndex ->
            sources.optString(streamIndex).trim()
                .takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
                ?.let { streamUrl -> streamIndex to streamUrl }
        }
        // Keep every distinct stream variant published for this channel, not only the first one.
        streams.forEachIndexed { variantIndex, (_, streamUrl) ->
            channels += LiveChannel(
                name = name,
                url = streamUrl,
                group = "Famelack · ${countryCode.uppercase(Locale.ROOT)} · Flux ${variantIndex + 1}",
                tvgId = item.optString("nanoid"),
                browserOnly = isBrowserOnlyStream(streamUrl)
            )
        }
    }
    return smartDeduplicateChannels(channels)
}

private suspend fun downloadFamelackCountry(countryCode: String): List<LiveChannel> = withContext(Dispatchers.IO) {
    require(countryCode.matches(Regex("^[a-z]{2}$"))) { "Code pays invalide : utilisez deux lettres (ex. bj, ci, fr)." }
    val address = "https://raw.githubusercontent.com/famelack/famelack-data/main/tv/countries/$countryCode.json"
    val connection = URL(address).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 12_000
        connection.readTimeout = 25_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "APTV/3.0 Android")
        val code = connection.responseCode
        if (code == 404) error("Famelack ne propose pas de fichier pour ce pays.")
        if (code !in 200..299) error("Famelack a répondu HTTP $code.")
        val maxBytes = 12 * 1024 * 1024
        if (connection.contentLengthLong > maxBytes) error("Le catalogue Famelack dépasse 12 Mo.")
        val bytes = connection.inputStream.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > maxBytes) error("Le catalogue Famelack dépasse 12 Mo.")
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        val body = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        val parsed = parseFamelackJson(body, countryCode)
        if (parsed.isEmpty()) error("Aucun flux HTTP(S) exploitable dans ce catalogue Famelack.")
        parsed
    } finally { connection.disconnect() }
}

private suspend fun countReachableDirectStreams(channels: List<LiveChannel>): Int = coroutineScope {
    val candidates = channels.filterNot { it.browserOnly }.distinctBy { canonicalStreamUrl(it.url) }
    val semaphore = Semaphore(8)
    candidates.chunked(64).sumOf { batch ->
        batch.map { channel ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    try {
                        val connection = URL(channel.url).openConnection() as HttpURLConnection
                        try {
                            connection.connectTimeout = 3_500
                            connection.readTimeout = 3_500
                            connection.instanceFollowRedirects = true
                            connection.requestMethod = "GET"
                            connection.setRequestProperty("Range", "bytes=0-0")
                            connection.setRequestProperty("User-Agent", "APTV/3.1 Android")
                            val status = connection.responseCode
                            val type = connection.contentType.orEmpty().lowercase(Locale.ROOT)
                            if (status !in 200..299 || type.contains("text/html")) false
                            else connection.inputStream.use { it.read() >= 0 }
                        } finally { connection.disconnect() }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        false
                    }
                }
            }
        }.awaitAll().count { it }
    }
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

@Composable
fun LiveTvScreen(controller: MediaController?, tvMode: Boolean = false, language: AppLanguage = AppLanguage.FRENCH) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedReceiver = remember { LiveTvStore.get(context, "receiver") }
    val savedPlaylist = remember { LiveTvStore.get(context, "playlist") }
    var receiver by remember { mutableStateOf(savedReceiver) }
    var playlistUrl by remember { mutableStateOf(savedPlaylist) }
    var channels by remember { mutableStateOf(LiveTvStore.readChannels(context, "library_current_channels")) }
    var reachableDirectStreams by remember { mutableStateOf<Int?>(null) }
    var checkingStreams by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Choisissez une liste de chaînes publiques ou ajoutez votre propre playlist M3U.") }
    var selectedGroup by remember { mutableStateOf("Toutes") }
    var libraryTab by remember { mutableStateOf("Toutes") }
    var favorites by remember { mutableStateOf(LiveTvStore.readChannels(context, "library_favorites")) }
    var recent by remember { mutableStateOf(LiveTvStore.readChannels(context, "library_recent")) }
    var lastWatched by remember { mutableStateOf(LiveTvStore.readChannels(context, "library_last_watched").firstOrNull()) }
    var savedPlaylists by remember { mutableStateOf(LiveTvStore.readPlaylists(context)) }
    var playlistName by remember { mutableStateOf("") }
    var sourceMode by remember { mutableStateOf(LiveTvStore.get(context, "source_mode", "IPTV-ORG").takeIf { it in listOf("IPTV-ORG", "Famelack", "Free-TV", "Personnel") } ?: "IPTV-ORG") }
    var famelackCountry by remember { mutableStateOf(LiveTvStore.get(context, "famelack_country", "bj")) }
    var countryCatalog by remember { mutableStateOf(emptyList<TvCountry>()) }
    var countrySearch by remember { mutableStateOf("") }
    var countryCatalogLoading by remember { mutableStateOf(false) }
    var loadToken by remember { mutableStateOf(0) }

    val groups = remember(channels) { listOf("Toutes") + channels.map { it.group }.distinct().sorted() }
    val libraryChannels = when (libraryTab) {
        "Favoris" -> favorites
        "Historique" -> recent
        else -> channels
    }
    val visibleChannels = remember(channels, favorites, recent, libraryTab, search, selectedGroup) {
        libraryChannels.filter {
            (libraryTab != "Toutes" || selectedGroup == "Toutes" || it.group == selectedGroup) &&
                it.name.contains(search, ignoreCase = true)
        }
    }
    fun toggleFavorite(channel: LiveChannel) {
        favorites = if (favorites.any { it.url == channel.url }) favorites.filterNot { it.url == channel.url }
            else (listOf(channel) + favorites).take(500)
        LiveTvStore.writeChannels(context, "library_favorites", favorites)
    }
    fun recordRecent(channel: LiveChannel) {
        recent = (listOf(channel) + recent.filterNot { it.url == channel.url }).take(50)
        lastWatched = channel
        LiveTvStore.writeChannels(context, "library_recent", recent)
        LiveTvStore.writeChannels(context, "library_last_watched", listOf(channel))
    }

    fun load(url: String) {
        val clean = url.trim()
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
            message = "Saisissez une adresse HTTP ou HTTPS valide."
            return
        }
        loadToken += 1
        val requestToken = loadToken
        loading = true
        message = "Connexion à la source TV…"
        scope.launch {
            runCatching { downloadPlaylist(clean) }
                .onSuccess { result ->
                    if (requestToken == loadToken) {
                        channels = result
                        LiveTvStore.writeChannels(context, "library_current_channels", result)
                        reachableDirectStreams = null
                        checkingStreams = true
                        scope.launch {
                            val checked = runCatching { countReachableDirectStreams(result) }.getOrDefault(0)
                            if (requestToken == loadToken) {
                                reachableDirectStreams = checked
                                checkingStreams = false
                            }
                        }
                        selectedGroup = "Toutes"
                        libraryTab = "Toutes"
                        playlistUrl = clean
                        LiveTvStore.save(context, mapOf("playlist" to clean))
                        message = "${result.size} chaîne(s) chargée(s)."
                    }
                }
                .onFailure { error ->
                    if (requestToken == loadToken) message = error.message ?: "Impossible de charger la playlist."
                }
            if (requestToken == loadToken) loading = false
        }
    }

    fun loadCountryCatalog(source: String) {
        countryCatalog = emptyList()
        countrySearch = ""
        countryCatalogLoading = true
        scope.launch {
            runCatching { downloadCountryCatalog(source) }
                .onSuccess { result ->
                    if (sourceMode == source) {
                        countryCatalog = result
                        if (result.isEmpty()) message = "Aucun pays avec des chaînes n’a été trouvé pour $source."
                    }
                }
                .onFailure { error ->
                    if (sourceMode == source) message = "Impossible de récupérer les pays de $source : ${error.message ?: "erreur réseau"}"
                }
            countryCatalogLoading = false
        }
    }

    fun loadFamelack(country: String) {
        val code = country.trim().lowercase(Locale.ROOT)
        if (!code.matches(Regex("^[a-z]{2}$"))) {
            message = "Code pays invalide. Saisissez deux lettres, par exemple bj, ci ou fr."
            return
        }
        loadToken += 1
        val requestToken = loadToken
        loading = true
        sourceMode = "Famelack"
        LiveTvStore.save(context, mapOf("source_mode" to "Famelack"))
        message = "Chargement du catalogue Famelack pour ${code.uppercase(Locale.ROOT)}…"
        scope.launch {
            runCatching { downloadFamelackCountry(code) }
                .onSuccess { result ->
                    if (requestToken == loadToken) {
                        channels = result
                        LiveTvStore.writeChannels(context, "library_current_channels", result)
                        reachableDirectStreams = null
                        checkingStreams = true
                        scope.launch {
                            val checked = runCatching { countReachableDirectStreams(result) }.getOrDefault(0)
                            if (requestToken == loadToken) {
                                reachableDirectStreams = checked
                                checkingStreams = false
                            }
                        }
                        selectedGroup = "Toutes"
                        libraryTab = "Toutes"
                        famelackCountry = code
                        LiveTvStore.save(context, mapOf("famelack_country" to code))
                        message = "Famelack : ${result.size} chaîne(s) trouvée(s). Les liens YouTube et Web s’ouvrent dans le navigateur."
                    }
                }
                .onFailure { error ->
                    if (requestToken == loadToken) message = error.message ?: "Impossible de charger Famelack."
                }
            if (requestToken == loadToken) loading = false
        }
    }

    fun loadSelectedCountry(country: TvCountry) {
        when (sourceMode) {
            "Famelack" -> loadFamelack(country.code)
            "IPTV-ORG" -> {
                val url = "https://iptv-org.github.io/iptv/countries/${country.code}.m3u"
                playlistUrl = url
                load(url)
            }
            "Free-TV" -> {
                val url = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_${country.code}.m3u8"
                playlistUrl = url
                load(url)
            }
        }
    }

    val playlistPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            loadToken += 1
            val requestToken = loadToken
            loading = true
            message = "Importation de la playlist locale…"
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                            val output = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            var total = 0
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                if (total > 12 * 1024 * 1024) error("Le fichier dépasse la limite de 12 Mo.")
                                output.write(buffer, 0, count)
                            }
                            output.toByteArray()
                        } ?: error("Impossible de lire ce fichier.")
                        val parsed = parseM3u(bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF"))
                        if (parsed.isEmpty()) error("Aucune chaîne M3U valide trouvée dans ce fichier.")
                        parsed
                    }
                }.onSuccess { result ->
                    if (requestToken == loadToken) {
                        channels = result
                        LiveTvStore.writeChannels(context, "library_current_channels", result)
                        reachableDirectStreams = null
                        checkingStreams = true
                        scope.launch {
                            val checked = runCatching { countReachableDirectStreams(result) }.getOrDefault(0)
                            if (requestToken == loadToken) {
                                reachableDirectStreams = checked
                                checkingStreams = false
                            }
                        }
                        selectedGroup = "Toutes"
                        libraryTab = "Toutes"
                        sourceMode = "Personnel"
                        LiveTvStore.save(context, mapOf("source_mode" to "Personnel"))
                        message = "${result.size} chaîne(s) importée(s) depuis le fichier."
                    }
                }.onFailure { error ->
                    if (requestToken == loadToken) message = error.message ?: "Échec de l’importation."
                }
                if (requestToken == loadToken) loading = false
            }
        }
    }
    fun play(channel: LiveChannel) {
        if (channel.browserOnly) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(channel.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onSuccess {
                recordRecent(channel)
                message = "Ouverture dans le navigateur : ${channel.name}"
            }.onFailure {
                message = "Impossible d’ouvrir ce lien Web : ${it.message ?: "erreur inconnue"}"
            }
            return
        }
        val player = controller
        if (player == null) {
            message = "Le moteur de lecture n'est pas encore prêt. Réessayez dans quelques secondes."
            return
        }
        runCatching {
            val itemBuilder = MediaItem.Builder()
                .setUri(channel.url)
                .setMediaId(channel.url)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(channel.name).build())
            if (channel.url.substringBefore("?").endsWith(".m3u8", true)) {
                itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            if (!player.isCommandAvailable(Player.COMMAND_SET_MEDIA_ITEM)) error("Le lecteur n’accepte pas encore de nouvelle chaîne.")
            player.setMediaItem(itemBuilder.build())
            player.prepare()
            player.play()
        }.onSuccess {
            recordRecent(channel)
            message = "Lecture demandée : ${channel.name}"
        }.onFailure {
            message = "Lecture impossible pour cette chaîne : ${it.message ?: "flux non compatible"}"
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFF070B16)).verticalScroll(rememberScrollState()).padding(if (tvMode) 32.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(if (tvMode) 18.dp else 12.dp)
    ) {
        Text(tr(language, "live_tv_title"), color = Color(0xFF19D4C5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(tr(language, "internet_tv"), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text("Accédez aux flux publics disponibles sur Internet. La disponibilité dépend du diffuseur et du pays ; certaines chaînes peuvent être géobloquées ou momentanément hors ligne.", color = Color(0xFF9AA8BB), fontSize = 12.sp)

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121D32))) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(tr(language, "public_channels"), color = Color.White, fontWeight = FontWeight.Bold)
                Text("Choisissez une source TV. Les catalogues publics sont chargés à la demande et vos playlists personnelles restent disponibles.", color = Color(0xFF9AA8BB), fontSize = 12.sp)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("IPTV-ORG", "Famelack", "Free-TV", "Personnel").forEach { source ->
                        TextButton(onClick = { sourceMode = source; LiveTvStore.save(context, mapOf("source_mode" to source)); if (source != "Personnel") loadCountryCatalog(source) else countryCatalog = emptyList() }) {
                            Text(if (sourceMode == source) "• $source" else source, color = if (sourceMode == source) Color(0xFF19D4C5) else Color.White, fontSize = 11.sp)
                        }
                    }
                }
                Text(when (sourceMode) {
                    "Famelack" -> "Famelack · catalogue JSON par pays. Les flux vidéo directs sont lus dans APTV ; les liens YouTube/Web sont ouverts dans le navigateur."
                    "Free-TV" -> "Free-TV · playlist M3U8 publique mondiale."
                    "Personnel" -> "Importez une playlist M3U/M3U8 par URL ou ouvrez une playlist enregistrée."
                    else -> "IPTV-ORG · choisissez un pays ou une région pour charger les chaînes référencées."
                }, color = Color(0xFF9AA8BB), fontSize = 12.sp)
                if (sourceMode != "Personnel") {
                    OutlinedTextField(
                        value = countrySearch,
                        onValueChange = { countrySearch = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Rechercher un pays") },
                        placeholder = { Text("Nom du pays ou code…") }
                    )
                    Text(
                        if (countryCatalogLoading) "Récupération des pays disponibles…" else "${countryCatalog.size} pays avec chaînes disponibles dans $sourceMode",
                        color = Color(0xFF9AA8BB), fontSize = 11.sp
                    )
                    if (countryCatalogLoading) {
                        CircularProgressIndicator()
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth().height(220.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            countryCatalog.filter {
                                it.name.contains(countrySearch, true) || it.code.contains(countrySearch, true)
                            }.forEach { country ->
                                TextButton(
                                    onClick = { loadSelectedCountry(country) },
                                    enabled = !loading,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "${frenchCountryName(country)} (${country.code.uppercase(Locale.ROOT)})" +
                                            if (country.channelCount > 0) " · ${country.channelCount}" else "",
                                        color = Color(0xFF19D4C5), fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
                Text("Playlist M3U / M3U8 personnelle ou URL directe :", color = Color.White, fontSize = 12.sp)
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
                Button(
                    onClick = {
                        playlistPicker.launch(arrayOf(
                            "application/x-mpegURL", "audio/x-mpegurl",
                            "application/vnd.apple.mpegurl", "text/plain", "application/octet-stream"
                        ))
                    },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Importer un fichier M3U / M3U8 depuis le téléphone") }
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
                    }) { Text(tr(language, "save")) }
                }
            }
        }



        EpgGuideSection(channels.take(500).map { TvGuideChannel(it.name, it.url, it.tvgId) })

        if (lastWatched != null) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF17263D))) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("DERNIÈRE CHAÎNE REGARDÉE", color = Color(0xFF19D4C5), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text(lastWatched!!.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(lastWatched!!.group, color = Color(0xFF9AA8BB), fontSize = 11.sp)
                    Button(onClick = { play(lastWatched!!) }, modifier = Modifier.fillMaxWidth(), enabled = !loading) {
                        Text("▶  Ouvrir en aperçu")
                    }
                }
            }
        }
        Text(message, color = Color(0xFF19D4C5), fontSize = 12.sp)
        if (controller?.currentMediaItem != null) {
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(190.dp),
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        useController = true
                        keepScreenOn = true
                        runCatching { player = controller }
                    }
                },
                update = { view -> runCatching { view.player = controller } }
            )
        }
        if (channels.isNotEmpty() || favorites.isNotEmpty() || recent.isNotEmpty()) {
            Text(tr(language, "my_tv_library"), color = Color(0xFF19D4C5), fontWeight = FontWeight.Bold)
            Text("Favoris et historique sont conservés sur cet appareil, même après fermeture de l’application.", color = Color(0xFF9AA8BB), fontSize = 11.sp)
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
            if (visibleChannels.isEmpty()) {
                Text(
                    when (libraryTab) {
                        "Favoris" -> "Aucun favori pour le moment. Ouvrez Toutes et appuyez sur ☆ sur une chaîne."
                        "Historique" -> "Votre historique apparaîtra ici après votre première lecture."
                        else -> tr(language, "no_channels")
                    },
                    color = Color(0xFF9AA8BB), fontSize = 12.sp
                )
            }
            Text("Total récupéré : ${channels.size} chaîne(s) · ${channels.map { canonicalStreamUrl(it.url) }.distinct().size} flux distinct(s)", color = Color(0xFF9AA8BB), fontSize = 11.sp)
            Text(when { checkingStreams -> "Vérification réelle des flux directs en cours…" ; reachableDirectStreams != null -> "Flux directs accessibles lors du contrôle : ${reachableDirectStreams} / ${channels.count { !it.browserOnly }}" ; else -> "Flux exploitables : contrôle réseau en attente." }, color = if (checkingStreams) Color(0xFFFFD166) else Color(0xFF19D4C5), fontSize = 11.sp)
            Text("Liens Web ouverts dans le navigateur : ${channels.count { it.browserOnly }}", color = Color(0xFF9AA8BB), fontSize = 11.sp)
            Text("${visibleChannels.size} chaîne(s) affichée(s)", color = Color(0xFF9AA8BB), fontSize = 11.sp)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                visibleChannels.forEach { channel ->
                    val isFavorite = favorites.any { it.url == channel.url }
                    var channelFocused by remember(channel.url) { mutableStateOf(false) }
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2A47))) {
                        Row(Modifier.fillMaxWidth().padding(if (tvMode) 18.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(
                                Modifier.weight(1f)
                                    .border(if (channelFocused) 2.dp else 0.dp, if (channelFocused) Color(0xFF19D4C5) else Color.Transparent, RoundedCornerShape(8.dp))
                                    .onFocusChanged { channelFocused = it.isFocused }
                                    .clickable { play(channel) }
                                    .padding(6.dp)
                            ) {
                                Text(channel.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = if (tvMode) 17.sp else 14.sp)
                                Text(channel.group, color = Color(0xFF9AA8BB), fontSize = if (tvMode) 13.sp else 11.sp)
                            }
                            TextButton(onClick = { toggleFavorite(channel) }) {
                                Text(if (isFavorite) "★" else "☆", color = Color(0xFFFFD166), fontSize = 20.sp)
                            }
                            TextButton(onClick = { play(channel) }) {
                                Text("▶", color = Color(0xFF19D4C5))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
