package com.aptv.tv

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.webkit.WebView
import android.webkit.URLUtil
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionDialogBuilder


/**
 * Keep focused controls visible while navigating with an Android TV remote.
 * This is especially important on long forms and horizontally scrolling toolbars.
 */
internal fun Modifier.tvFocusIntoView(): Modifier = composed {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    this.bringIntoViewRequester(requester).onFocusChanged { state ->
        if (state.isFocused) {
            scope.launch { requester.bringIntoView() }
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.keepScreenOn = true
        setContent { AptvTvApp() }
    }
}

private enum class TvPage { HOME, LIVE, LIBRARY, EPG, WEB, PLAYER, DOWNLOADS, SETTINGS }

@Composable
private fun AptvTvApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var page by remember { mutableStateOf(TvPage.HOME) }
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    val pageHistory = remember { mutableStateListOf(TvPage.HOME) }

    fun navigate(target: TvPage) {
        if (pageHistory.lastOrNull() != target) pageHistory.add(target)
        page = target
    }

    fun goBack() {
        if (pageHistory.size > 1) {
            val leaving = pageHistory.removeAt(pageHistory.lastIndex)
            if (leaving == TvPage.PLAYER) player?.pause()
            page = pageHistory.last()
        } else {
            page = TvPage.HOME
        }
    }
    var mediaUrl by remember { mutableStateOf("") }
    var downloadUrl by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("Prêt") }
    var playerUri by remember { mutableStateOf<Uri?>(null) }
    var playerIsLive by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            playerUri = uri
            playerIsLive = false
            navigate(TvPage.PLAYER)
        }
    }

    BackHandler(enabled = pageHistory.size > 1) {
        goBack()
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFF42D6A4), background = Color(0xFF090E18),
        surface = Color(0xFF151E2D), onBackground = Color.White, onSurface = Color.White
    )) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF090E18)) {
            when (page) {
                TvPage.HOME -> HomeScreen(context, notice, { navigate(TvPage.LIVE) }, { navigate(TvPage.WEB) },
                    { picker.launch(arrayOf("video/*")) }, { mediaUrl = it; playerUri = Uri.parse(it); playerIsLive = isLikelyLiveStream(Uri.parse(it)); navigate(TvPage.PLAYER) },
                    { navigate(TvPage.DOWNLOADS) }, { navigate(TvPage.LIBRARY) }, { navigate(TvPage.EPG) }, { navigate(TvPage.SETTINGS) },
                    { url -> mediaUrl = url; playerUri = Uri.parse(url); playerIsLive = true; navigate(TvPage.PLAYER) })
                TvPage.LIVE -> UrlScreen("TV EN DIRECT", "Adresse d'un flux vidéo (HLS, MP4, etc.)",
                    mediaUrl, { mediaUrl = it }, "LIRE") {
                    if (mediaUrl.isNotBlank()) { playerUri = Uri.parse(mediaUrl.trim()); playerIsLive = true; navigate(TvPage.PLAYER) }
                    else notice = "Saisis d'abord l'adresse du flux."
                }
                TvPage.LIBRARY -> TvLiveLibraryScreen { uri -> playerUri = uri; playerIsLive = true; navigate(TvPage.PLAYER) }
                TvPage.EPG -> TvEpgScreen(onPlay = { uri -> playerUri = uri; playerIsLive = true; navigate(TvPage.PLAYER) })
                TvPage.WEB -> WebScreen { uri -> playerUri = uri; playerIsLive = isLikelyLiveStream(uri); navigate(TvPage.PLAYER) }
                TvPage.PLAYER -> {
                    val uri = playerUri
                    if (uri != null) VideoScreen(uri, isLive = playerIsLive, onPlayer = { player = it }, onSettings = { navigate(TvPage.SETTINGS) }) else CenterMessage("Aucune vidéo sélectionnée")
                }
                TvPage.SETTINGS -> TvPlayerSettingsScreen(onBack = { goBack() })
                TvPage.DOWNLOADS -> DownloadsScreen(
                    context = context,
                    value = downloadUrl,
                    onValue = { downloadUrl = it },
                    notice = notice,
                    onDownload = {
                        val raw = downloadUrl.trim()
                        if (raw.startsWith("https://") || raw.startsWith("http://")) {
                            try {
                                val uri = Uri.parse(raw)
                                val fileName = URLUtil.guessFileName(raw, null, null)
                                    .replace(Regex("[^A-Za-z0-9._-]"), "_")
                                val req = DownloadManager.Request(uri)
                                    .setTitle(fileName)
                                    .setDescription("Téléchargement APTV")
                                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                    .setAllowedOverMetered(true)
                                    .setAllowedOverRoaming(false)
                                    .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS,
                                        "aptv-" + System.currentTimeMillis() + "-" + fileName)
                                (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
                                notice = "Téléchargement ajouté à la file."
                            } catch (e: Exception) { notice = "Échec : " + (e.message ?: "erreur inconnue") }
                        } else notice = "Adresse HTTP ou HTTPS requise."
                    },
                    onPlay = { uri -> playerUri = uri; playerIsLive = false; navigate(TvPage.PLAYER) }
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(context: Context, notice: String, onLive: () -> Unit, onWeb: () -> Unit, onPlayer: () -> Unit,
    onUrl: (String) -> Unit, onDownloads: () -> Unit, onLibrary: () -> Unit, onEpg: () -> Unit, onSettings: () -> Unit,
    onPlayChannel: (String) -> Unit) {
    var url by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val addressBringIntoView = remember { BringIntoViewRequester() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 54.dp, vertical = 34.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("APTV  /  ULTIMATE TV", color = Color(0xFF42D6A4), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Votre espace vidéo", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
            Text("Tout votre divertissement, au même endroit.", color = Color(0xFFB8C5D8), fontSize = 18.sp)
        }

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("ACCÈS RAPIDE", color = Color(0xFF42D6A4), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                TvAction("TV EN DIRECT", onLive, Modifier.weight(1f))
                TvAction("FAWANEWS", onWeb, Modifier.weight(1f), highlighted = true)
                TvAction("VIDÉOS", onPlayer, Modifier.weight(1f))
                TvAction("RÉGLAGES LECTEUR", onSettings, Modifier.weight(1f))
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("BIBLIOTHÈQUE & OUTILS", color = Color(0xFF42D6A4), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                TvAction("BIBLIOTHÈQUE TV", onLibrary, Modifier.weight(1f))
                TvAction("GUIDE TV / EPG", onEpg, Modifier.weight(1f))
                TvAction("TÉLÉCHARGEMENTS", onDownloads, Modifier.weight(1f))
            }
        }

        val recentChannels = remember(context) { TvChannelStore.read(context, "recent").take(8) }
        val favoriteChannels = remember(context) { TvChannelStore.read(context, "favorites").take(8) }

        if (recentChannels.isNotEmpty() || favoriteChannels.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (recentChannels.isNotEmpty()) {
                    Text("REPRENDRE RAPIDEMENT", color = Color(0xFF42D6A4), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        recentChannels.forEach { channel ->
                            AssistChip(
                                onClick = { onPlayChannel(channel.url) },
                                label = { Text(channel.name, maxLines = 1) },
                                modifier = Modifier.tvFocusIntoView().focusable()
                            )
                        }
                    }
                }
                if (favoriteChannels.isNotEmpty()) {
                    Text("MES CHAÎNES FAVORITES", color = Color(0xFF42D6A4), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        favoriteChannels.forEach { channel ->
                            AssistChip(
                                onClick = { onPlayChannel(channel.url) },
                                label = { Text("★ " + channel.name, maxLines = 1) },
                                modifier = Modifier.tvFocusIntoView().focusable()
                            )
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("OUVRIR UNE ADRESSE", color = Color(0xFF42D6A4), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier
                        .weight(1f)
                        .bringIntoViewRequester(addressBringIntoView)
                        .onFocusChanged { state ->
                            if (state.isFocused) scope.launch { addressBringIntoView.bringIntoView() }
                        },
                    label = { Text("Adresse vidéo ou flux") },
                    singleLine = true
                )
                TvAction("OUVRIR", { if (url.isNotBlank()) onUrl(url.trim()) }, Modifier.width(190.dp))
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFF111C2B),
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF263B52))
        ) {
            Text(
                text = notice,
                color = Color(0xFFB8C5D8),
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
            )
        }
    }
}

@Composable
private fun TvAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(14.dp)

    Button(
        onClick = onClick,
        modifier = modifier
            .height(78.dp)
            .bringIntoViewRequester(bringIntoView)
            .onFocusChanged { state ->
                focused = state.isFocused
                if (state.isFocused) scope.launch { bringIntoView.bringIntoView() }
            }
            .graphicsLayer {
                val scale = if (focused) 1.035f else 1f
                scaleX = scale
                scaleY = scale
            }
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) Color(0xFF42D6A4) else Color(0xFF2A3B50),
                shape = shape
            ),
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = when {
                focused -> Color(0xFF214A4A)
                highlighted -> Color(0xFF15533F)
                else -> Color(0xFF18283A)
            },
            contentColor = Color.White
        )
    ) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun UrlScreen(title: String, hint: String, value: String, onValue: (String) -> Unit,
    action: String, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(48.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(hint, color = Color.LightGray, fontSize = 18.sp)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(value, onValue, modifier = Modifier.fillMaxWidth().tvFocusIntoView(), singleLine = true, label = { Text("URL") })
        Spacer(Modifier.height(18.dp))
        TvAction(action, onAction, Modifier.width(220.dp))
    }
}


private fun isLikelyLiveStream(uri: Uri): Boolean {
    val path = uri.path.orEmpty().lowercase()
    val full = uri.toString().lowercase()
    return path.endsWith(".m3u8") || path.endsWith(".mpd") ||
        full.contains("playlist.m3u") || full.contains("/live/") || full.contains("type=m3u8")
}

@Composable
private fun VideoScreen(uri: Uri, isLive: Boolean, onPlayer: (ExoPlayer) -> Unit, onSettings: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val config = remember(context) { TvPlaybackConfig.read(context) }
    val trackSelector = remember(context, config) {
        DefaultTrackSelector(context).apply {
            val builder = buildUponParameters()
                .setMaxVideoSize(Int.MAX_VALUE, config.maxHeight)
                .setMaxVideoBitrate(if (config.profile.maxBitrate > 0) config.profile.maxBitrate else Int.MAX_VALUE)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !config.subtitlesEnabled)
            if (config.audioLanguage.isNotBlank()) builder.setPreferredAudioLanguage(config.audioLanguage.trim())
            if (config.subtitleLanguage.isNotBlank()) builder.setPreferredTextLanguage(config.subtitleLanguage.trim())
            parameters = builder.build()
        }
    }
    // HTTP robuste pour les flux IPTV : délais réseau explicites, redirections
    // inter-protocoles autorisées et politique de nouvelle tentative sur les segments.
    val dataSourceFactory = remember(context) {
        DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("APTV-Ultimate-TV/1.0")
    }
    val mediaSourceFactory = remember(dataSourceFactory) {
        DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(6))
    }
    val loadControl = remember(config.profile) {
        DefaultLoadControl.Builder()
            .setBufferDurationsMs(config.profile.minBufferMs, config.profile.maxBufferMs,
                config.profile.playbackBufferMs, config.profile.rebufferMs)
            .build()
    }
    val resumePrefs = remember(context) {
        context.getSharedPreferences("aptv_tv_playback", Context.MODE_PRIVATE)
    }
    val resumeKey = remember(uri) { "position_" + uri.toString().hashCode() }
    val exo = remember(uri, trackSelector) {
        ExoPlayer.Builder(context, mediaSourceFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                // Ne jamais restaurer une position VOD sur une chaîne en direct.
                val savedPosition = if (isLive) 0L else resumePrefs.getLong(resumeKey, 0L)
                if (savedPosition > 5_000L) seekTo(savedPosition)
                setPlaybackParameters(PlaybackParameters(config.speed))
                playWhenReady = true
            }
    }
    var retryAttempt by remember(exo) { mutableIntStateOf(0) }
    var playbackError by remember(exo) { mutableStateOf<String?>(null) }
    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playbackError = error.message ?: "Erreur de lecture du flux."
                retryAttempt += 1
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    playbackError = null
                    retryAttempt = 0
                }
            }
        }
        exo.addListener(listener)
        onDispose { exo.removeListener(listener) }
    }
    LaunchedEffect(exo, retryAttempt) {
        if (retryAttempt in 1..3) {
            val waitMs = when (retryAttempt) { 1 -> 2000L; 2 -> 5000L; else -> 10000L }
            delay(waitMs)
            if (exo.playbackState == Player.STATE_IDLE) {
                exo.prepare()
                exo.playWhenReady = true
            }
        }
    }
    var showDiagnostics by remember(exo) { mutableStateOf(false) }
    var diagnosticTick by remember(exo) { mutableIntStateOf(0) }
    LaunchedEffect(exo) { while (true) { diagnosticTick++; delay(1000) } }
    val videoFormat = exo.videoFormat
    val audioFormat = exo.audioFormat
    val stateLabel = when (exo.playbackState) { Player.STATE_IDLE -> "En attente"; Player.STATE_BUFFERING -> "Mise en mémoire tampon"; Player.STATE_READY -> if (exo.isPlaying) "Lecture" else "Prêt / pause"; Player.STATE_ENDED -> "Terminé"; else -> "Inconnu" }
    val resolutionLabel = if (videoFormat != null && videoFormat.width > 0 && videoFormat.height > 0) videoFormat.width.toString() + " × " + videoFormat.height else "Non détectée"
    val fpsLabel = if (videoFormat != null && videoFormat.frameRate > 0f) String.format(java.util.Locale.getDefault(), "%.2f FPS", videoFormat.frameRate) else "Non communiqué"
    val videoCodecLabel = videoFormat?.sampleMimeType ?: "Non détecté"
    val audioCodecLabel = audioFormat?.sampleMimeType ?: "Non détecté"
    val bitrateLabel = if (videoFormat != null && videoFormat.bitrate > 0) (videoFormat.bitrate / 1000).toString() + " kb/s (déclaré)" else "Non communiqué"
    val bufferLabel = exo.bufferedPercentage.toString() + "% / " + (exo.totalBufferedDuration / 1000) + " s"
    DisposableEffect(exo, resumePrefs, resumeKey) {
        onPlayer(exo)
        onDispose {
            if (!isLive && exo.playbackState != Player.STATE_ENDED && exo.currentPosition > 5_000L) {
                resumePrefs.edit().putLong(resumeKey, exo.currentPosition).apply()
            } else {
                resumePrefs.edit().remove(resumeKey).apply()
            }
            exo.release()
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                TrackSelectionDialogBuilder(context, "Piste audio", exo, C.TRACK_TYPE_AUDIO)
                    .setAllowAdaptiveSelections(false)
                    .setShowDisableOption(false)
                    .build()
                    .show()
            }) { Text("AUDIO") }
            TextButton(onClick = {
                TrackSelectionDialogBuilder(context, "Sous-titres", exo, C.TRACK_TYPE_TEXT)
                    .setAllowAdaptiveSelections(false)
                    .setShowDisableOption(true)
                    .build()
                    .show()
            }) { Text("SOUS-TITRES") }
            TextButton(onClick = { showDiagnostics = true }) { Text("DIAGNOSTICS") }
            TextButton(onClick = onSettings) { Text("PARAMÈTRES") }
        }
        if (playbackError != null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    if (retryAttempt <= 3) "Problème de flux — nouvelle tentative $retryAttempt/3 : ${playbackError}"
                    else "Lecture interrompue : ${playbackError}",
                    color = Color(0xFFFFC078),
                    modifier = Modifier.weight(1f),
                    fontSize = 13.sp
                )
                if (retryAttempt > 3) {
                    TextButton(onClick = {
                        retryAttempt = 0
                        playbackError = null
                        exo.prepare()
                        exo.playWhenReady = true
                    }) { Text("RÉESSAYER") }
                }
            }
        }
        if (showDiagnostics) {
            Dialog(onDismissRequest = { showDiagnostics = false }) {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF151E2D)), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("DIAGNOSTICS DU FLUX", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF42D6A4))
                        DiagnosticLine("État", stateLabel)
                        DiagnosticLine("Résolution", resolutionLabel)
                        DiagnosticLine("Images/seconde annoncées", fpsLabel)
                        DiagnosticLine("Codec vidéo", videoCodecLabel)
                        DiagnosticLine("Codec audio", audioCodecLabel)
                        DiagnosticLine("Débit piste (métadonnée)", bitrateLabel)
                        DiagnosticLine("Tampon", bufferLabel)
                        DiagnosticLine("Chargement", if (exo.isLoading) "Oui" else "Non")
                        DiagnosticLine("Position", (exo.currentPosition / 1000).toString() + " s")
                        DiagnosticLine("Actualisation", diagnosticTick.toString() + " s")
                        Text("Le débit indiqué est celui déclaré par la piste, pas une mesure du débit Internet.", color = Color.LightGray, fontSize = 12.sp)
                        TextButton(onClick = { showDiagnostics = false }, modifier = Modifier.align(Alignment.End)) { Text("FERMER") }
                    }
                }
            }
        }
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = exo
                    useController = true
                    keepScreenOn = true
                }
            },
            modifier = Modifier.fillMaxSize().weight(1f),
            update = { view -> view.player = exo }
        )
    }
}

private data class TvDownload(
    val id: Long,
    val title: String,
    val status: Int,
    val downloaded: Long,
    val total: Long,
    val localUri: String?
)

@Composable
private fun DownloadsScreen(
    context: Context,
    value: String,
    onValue: (String) -> Unit,
    notice: String,
    onDownload: () -> Unit,
    onPlay: (Uri) -> Unit
) {
    val manager = remember { context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager }
    var downloads by remember { mutableStateOf(emptyList<TvDownload>()) }

    LaunchedEffect(manager) {
        while (true) {
            val result = mutableListOf<TvDownload>()
            var cursor: Cursor? = null
            try {
                cursor = manager.query(DownloadManager.Query())
                cursor?.use { c ->
                    val idCol = c.getColumnIndex(DownloadManager.COLUMN_ID)
                    val titleCol = c.getColumnIndex(DownloadManager.COLUMN_TITLE)
                    val statusCol = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    val soFarCol = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    val totalCol = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                    val uriCol = c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                    while (c.moveToNext()) {
                        result.add(TvDownload(
                            id = c.getLong(idCol),
                            title = if (titleCol >= 0) c.getString(titleCol) ?: "Fichier vidéo" else "Fichier vidéo",
                            status = c.getInt(statusCol),
                            downloaded = c.getLong(soFarCol),
                            total = c.getLong(totalCol),
                            localUri = if (uriCol >= 0) c.getString(uriCol) else null
                        ))
                    }
                }
            } catch (_: Exception) { }
            downloads = result
            delay(1200)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 44.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("TÉLÉCHARGEMENTS", fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text("Les fichiers sont enregistrés dans l'espace privé APTV de la télévision.", color = Color.LightGray, fontSize = 16.sp)
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value, onValue, modifier = Modifier.weight(1f).tvFocusIntoView(), singleLine = true,
                    label = { Text("Adresse directe du fichier vidéo") })
                TvAction("TÉLÉCHARGER", onDownload, Modifier.width(190.dp))
            }
        }
        item { Text(notice, color = Color(0xFF42D6A4), fontSize = 14.sp) }
        if (downloads.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                    Text("Aucun téléchargement pour le moment.", color = Color.LightGray, fontSize = 20.sp)
                }
            }
        } else {
            items(downloads, key = { it.id }) { item ->
                val fraction = if (item.total > 0) (item.downloaded.toFloat() / item.total).coerceIn(0f, 1f) else 0f
                val stateText = when (item.status) {
                    DownloadManager.STATUS_PENDING -> "En attente"
                    DownloadManager.STATUS_RUNNING -> "Téléchargement : ${(fraction * 100).toInt()} %"
                    DownloadManager.STATUS_PAUSED -> "En pause par le gestionnaire Android"
                    DownloadManager.STATUS_SUCCESSFUL -> "Terminé"
                    DownloadManager.STATUS_FAILED -> "Échec du téléchargement"
                    else -> "État inconnu"
                }
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF151E2D)), shape = RoundedCornerShape(12.dp)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(stateText, color = Color.LightGray, fontSize = 13.sp)
                            if (item.status == DownloadManager.STATUS_RUNNING || item.status == DownloadManager.STATUS_PENDING) {
                                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        if (item.status == DownloadManager.STATUS_SUCCESSFUL && !item.localUri.isNullOrBlank()) {
                            TextButton(onClick = { onPlay(Uri.parse(item.localUri)) }, modifier = Modifier.tvFocusIntoView().focusable()) { Text("LIRE") }
                        }
                        TextButton(onClick = { manager.remove(item.id) }, modifier = Modifier.tvFocusIntoView().focusable()) { Text("SUPPRIMER") }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(18.dp)) }
    }
}

@Composable
private fun CenterMessage(message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message, color = Color.White, fontSize = 24.sp)
    }
}


@Composable
private fun DiagnosticLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.LightGray, fontSize = 14.sp)
        Spacer(Modifier.width(12.dp))
        Text(value, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
