package com.aptv.tv

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.focusable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private data class TvCountry(val label: String, val code: String, val region: Boolean = false)
internal data class TvChannel(val name: String, val url: String, val group: String, val tvgId: String = "")

private val tvCountries = listOf(
    TvCountry("Bénin", "bj"), TvCountry("Burkina Faso", "bf"), TvCountry("Cameroun", "cm"),
    TvCountry("Côte d’Ivoire", "ci"), TvCountry("Gabon", "ga"), TvCountry("Ghana", "gh"),
    TvCountry("Guinée", "gn"), TvCountry("Kenya", "ke"), TvCountry("Madagascar", "mg"),
    TvCountry("Mali", "ml"), TvCountry("Maroc", "ma"), TvCountry("Niger", "ne"),
    TvCountry("Nigeria", "ng"), TvCountry("RDC", "cd"), TvCountry("Rwanda", "rw"),
    TvCountry("Sénégal", "sn"), TvCountry("Afrique du Sud", "za"), TvCountry("Tanzanie", "tz"),
    TvCountry("Togo", "tg"), TvCountry("Tunisie", "tn"), TvCountry("Ouganda", "ug"),
    TvCountry("États-Unis", "us"), TvCountry("Royaume-Uni", "gb"), TvCountry("France", "fr"),
    TvCountry("Allemagne", "de"), TvCountry("Brésil", "br"), TvCountry("Inde", "in"),
    TvCountry("Japon", "jp"), TvCountry("Monde", "ww"), TvCountry("Afrique", "afr", true)
)

internal object TvChannelStore {
    private const val PREFS = "aptv_tv_channels"
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun read(context: Context, key: String): List<TvChannel> {
        val raw = prefs(context).getString(key, "[]") ?: "[]"
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val url = o.optString("url")
                if (!url.startsWith("http://") && !url.startsWith("https://")) null
                else TvChannel(o.optString("name", "Chaîne"), url, o.optString("group", "Chaînes"), o.optString("tvgId"))
            }
        }.getOrDefault(emptyList())
    }

    fun write(context: Context, key: String, list: List<TvChannel>) {
        val a = JSONArray()
        list.take(10000).forEach { a.put(JSONObject().put("name", it.name).put("url", it.url).put("group", it.group).put("tvgId", it.tvgId)) }
        prefs(context).edit().putString(key, a.toString()).apply()
    }

    fun readPlaylists(context: Context): List<Pair<String, String>> {
        val raw = prefs(context).getString("playlists", "[]") ?: "[]"
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val u = o.optString("url")
                if (u.startsWith("http://") || u.startsWith("https://")) o.optString("name") to u else null
            }
        }.getOrDefault(emptyList())
    }

    fun writePlaylists(context: Context, list: List<Pair<String, String>>) {
        val a = JSONArray()
        list.take(40).forEach { (name, url) -> a.put(JSONObject().put("name", name).put("url", url)) }
        prefs(context).edit().putString("playlists", a.toString()).apply()
    }
}

private suspend fun fetchTvPlaylist(address: String): List<TvChannel> = withContext(Dispatchers.IO) {
    val connection = URL(address).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 12000
        connection.readTimeout = 25000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "APTV-Ultimate-TV/1.0")
        val code = connection.responseCode
        if (code !in 200..299) error("Réponse du serveur : HTTP $code")
        if (connection.contentLengthLong > 12L * 1024 * 1024) error("Playlist trop volumineuse (limite 12 Mo).")
        val output = java.io.ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                if (total > 12 * 1024 * 1024) error("Playlist trop volumineuse (limite 12 Mo).")
                output.write(buffer, 0, n)
            }
        }
        val text = output.toByteArray().toString(Charsets.UTF_8).removePrefix("\uFEFF")
        val channels = mutableListOf<TvChannel>()
        var name = ""
        var group = "Chaînes"
        var id = ""
        text.lineSequence().take(100000).forEach { raw ->
            val line = raw.trim()
            if (line.startsWith("#EXTINF", true)) {
                val meta = line.substringAfter("#EXTINF:", "")
                name = meta.substringAfterLast(",", "").trim().ifBlank { "Chaîne ${channels.size + 1}" }
                group = Regex("group-title=\"([^\"]*)\"").find(meta)?.groupValues?.getOrNull(1).orEmpty().ifBlank { "Chaînes" }
                id = Regex("tvg-id=\"([^\"]*)\"").find(meta)?.groupValues?.getOrNull(1).orEmpty()
            } else if ((line.startsWith("https://", true) || line.startsWith("http://", true)) && channels.size < 10000) {
                channels.add(TvChannel(name.ifBlank { "Chaîne ${channels.size + 1}" }, line, group, id))
                name = ""; group = "Chaînes"; id = ""
            }
        }
        val result = channels.distinctBy { it.url }
        if (result.isEmpty()) error("Aucune chaîne M3U exploitable dans cette playlist.")
        result
    } finally { connection.disconnect() }
}

@Composable
fun TvLiveLibraryScreen(onPlay: (Uri) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var channels by remember { mutableStateOf(TvChannelStore.read(context, "all_channels")) }
    var favorites by remember { mutableStateOf(TvChannelStore.read(context, "favorites")) }
    var recent by remember { mutableStateOf(TvChannelStore.read(context, "recent")) }
    var playlists by remember { mutableStateOf(TvChannelStore.readPlaylists(context)) }
    var selectedCountry by remember { mutableStateOf("bj") }
    var search by remember { mutableStateOf("") }
    var customUrl by remember { mutableStateOf("") }
    var customName by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf("CHAÎNES") }
    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Sélectionnez un pays pour charger ses chaînes publiques.") }

    fun load(url: String, label: String) {
        loading = true
        status = "Chargement de $label…"
        scope.launch {
            runCatching { fetchTvPlaylist(url) }
                .onSuccess { result ->
                    channels = result
                    TvChannelStore.write(context, "all_channels", result)
                    selectedCountry = tvCountries.firstOrNull { it.label == label }?.code ?: label
                    status = "${result.size} chaînes chargées pour $label."
                }
                .onFailure { status = it.message ?: "Impossible de charger la playlist." }
            loading = false
        }
    }

    val shown = when (activeTab) {
        "FAVORIS" -> favorites
        "RÉCENTS" -> recent
        else -> channels
    }.filter { it.name.contains(search, true) || it.group.contains(search, true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 34.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("BIBLIOTHÈQUE TV", color = Color(0xFF42D6A4), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Chaînes publiques par pays · favoris · historique · playlists personnelles", color = Color.LightGray, fontSize = 14.sp)
                }
                if (loading) CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
            }
        }
        item { Text("CHOISIR UN PAYS OU UNE RÉGION", color = Color.White, fontWeight = FontWeight.Bold) }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                tvCountries.forEach { country ->
                    FilterChip(
                        selected = selectedCountry == country.code,
                        onClick = {
                            val path = if (country.region) "regions" else "countries"
                            load("https://iptv-org.github.io/iptv/$path/${country.code}.m3u", country.label)
                        },
                        label = { Text(country.label) },
                        enabled = !loading,
                        modifier = Modifier.tvFocusIntoView().focusable()
                    )
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("CHAÎNES", "FAVORIS", "RÉCENTS").forEach { tab ->
                    FilterChip(selected = activeTab == tab, onClick = { activeTab = tab }, label = { Text(tab) }, modifier = Modifier.tvFocusIntoView().focusable())
                }
                Spacer(Modifier.weight(1f))
                Text("${shown.size} résultat(s)", color = Color.LightGray)
            }
        }
        item {
            OutlinedTextField(
                search, { search = it },
                modifier = Modifier.fillMaxWidth().tvFocusIntoView().focusable(),
                singleLine = true,
                label = { Text("Rechercher une chaîne ou une catégorie") }
            )
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF151E2D)), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("MES PLAYLISTS PERSONNELLES (M3U / M3U8)", color = Color.White, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(customName, { customName = it }, modifier = Modifier.weight(1f).tvFocusIntoView(), singleLine = true, label = { Text("Nom") })
                        OutlinedTextField(customUrl, { customUrl = it }, modifier = Modifier.weight(2f).tvFocusIntoView(), singleLine = true, label = { Text("URL de playlist") })
                        Button(enabled = !loading && customUrl.startsWith("http"), onClick = {
                            val name = customName.ifBlank { "Ma playlist" }
                            playlists = (listOf(name to customUrl.trim()) + playlists.filterNot { it.second == customUrl.trim() }).take(40)
                            TvChannelStore.writePlaylists(context, playlists)
                            status = "Playlist enregistrée dans votre bibliothèque."
                            customName = ""; customUrl = ""
                        }) { Text("ENREGISTRER") }
                    }
                    if (playlists.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            playlists.forEach { (name, url) ->
                                AssistChip(onClick = { load(url, name) }, label = { Text(name) }, enabled = !loading, modifier = Modifier.tvFocusIntoView().focusable())
                            }
                        }
                    }
                }
            }
        }
        item {
            Text(status, color = Color(0xFF42D6A4), fontSize = 13.sp)
        }
        if (shown.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (channels.isEmpty() && activeTab == "CHAÎNES") "Choisissez un pays ci-dessus pour afficher ses chaînes."
                        else "Aucun résultat dans cette sélection.",
                        color = Color.LightGray, fontSize = 18.sp
                    )
                }
            }
        } else {
            items(shown, key = { it.url }) { channel ->
                val isFavorite = favorites.any { it.url == channel.url }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF151E2D)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(channel.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(channel.group, color = Color.LightGray, fontSize = 11.sp, maxLines = 1)
                        }
                        TextButton(onClick = {
                            favorites = if (isFavorite) favorites.filterNot { it.url == channel.url } else (listOf(channel) + favorites).take(500)
                            TvChannelStore.write(context, "favorites", favorites)
                        }, modifier = Modifier.tvFocusIntoView().focusable()) {
                            Text(if (isFavorite) "★" else "☆", color = Color(0xFFFFD166), fontSize = 20.sp)
                        }
                        Button(onClick = {
                            recent = (listOf(channel) + recent.filterNot { it.url == channel.url }).take(100)
                            TvChannelStore.write(context, "recent", recent)
                            onPlay(Uri.parse(channel.url))
                        }, modifier = Modifier.tvFocusIntoView().focusable()) { Text("REGARDER") }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(18.dp)) }
    }
}
