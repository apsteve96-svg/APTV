package com.aptv.tv

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.keepScreenOn = true
        setContent { AptvTvApp() }
    }
}

private enum class TvPage { HOME, LIVE, WEB, PLAYER, DOWNLOADS }

@Composable
private fun AptvTvApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var page by remember { mutableStateOf(TvPage.HOME) }
    var mediaUrl by remember { mutableStateOf("") }
    var downloadUrl by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("Prêt") }
    var playerUri by remember { mutableStateOf<Uri?>(null) }
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            playerUri = uri
            page = TvPage.PLAYER
        }
    }

    BackHandler(enabled = page != TvPage.HOME) {
        if (page == TvPage.PLAYER) player?.pause()
        page = TvPage.HOME
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFF42D6A4), background = Color(0xFF090E18),
        surface = Color(0xFF151E2D), onBackground = Color.White, onSurface = Color.White
    )) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF090E18)) {
            when (page) {
                TvPage.HOME -> HomeScreen(notice, { page = TvPage.LIVE }, { page = TvPage.WEB },
                    { picker.launch(arrayOf("video/*")) }, { mediaUrl = it; playerUri = Uri.parse(it); page = TvPage.PLAYER },
                    { page = TvPage.DOWNLOADS })
                TvPage.LIVE -> UrlScreen("TV EN DIRECT", "Adresse d'un flux vidéo (HLS, MP4, etc.)",
                    mediaUrl, { mediaUrl = it }, "LIRE") {
                    if (mediaUrl.isNotBlank()) { playerUri = Uri.parse(mediaUrl.trim()); page = TvPage.PLAYER }
                    else notice = "Saisis d'abord l'adresse du flux."
                }
                TvPage.WEB -> WebScreen()
                TvPage.PLAYER -> {
                    val uri = playerUri
                    if (uri != null) VideoScreen(uri) { player = it } else CenterMessage("Aucune vidéo sélectionnée")
                }
                TvPage.DOWNLOADS -> DownloadsScreen(downloadUrl, { downloadUrl = it }, notice) {
                    val raw = downloadUrl.trim()
                    if (raw.startsWith("https://") || raw.startsWith("http://")) {
                        try {
                            val req = DownloadManager.Request(Uri.parse(raw))
                                .setTitle("Téléchargement APTV")
                                .setDescription("Enregistrement sur la télévision")
                                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS,
                                    "aptv-" + System.currentTimeMillis() + ".download")
                            (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
                            notice = "Téléchargement ajouté à la file."
                        } catch (e: Exception) { notice = "Échec : " + (e.message ?: "erreur inconnue") }
                    } else notice = "Adresse HTTP ou HTTPS requise."
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(notice: String, onLive: () -> Unit, onWeb: () -> Unit, onPlayer: () -> Unit,
    onUrl: (String) -> Unit, onDownloads: () -> Unit) {
    var url by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 54.dp, vertical = 34.dp),
        verticalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text("APTV", color = Color(0xFF42D6A4), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("ULTIMATE TV", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
            Text("Votre espace vidéo, directement sur grand écran.", color = Color.LightGray, fontSize = 18.sp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TvAction("TV EN DIRECT", onLive, Modifier.weight(1f))
                TvAction("FAWANEWS", onWeb, Modifier.weight(1f))
                TvAction("VIDÉOS", onPlayer, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                TvAction("TÉLÉCHARGEMENTS", onDownloads, Modifier.weight(1f))
                OutlinedTextField(url, { url = it }, modifier = Modifier.weight(2f), label = { Text("Adresse vidéo ou flux") }, singleLine = true)
                TvAction("OUVRIR", { if (url.isNotBlank()) onUrl(url.trim()) }, Modifier.weight(1f))
            }
        }
        Text(notice, color = Color(0xFFB8C5D8), fontSize = 14.sp)
    }
}

@Composable
private fun TvAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(onClick = onClick, modifier = modifier.height(62.dp).focusable(),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF18283A))) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun UrlScreen(title: String, hint: String, value: String, onValue: (String) -> Unit,
    action: String, onAction: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(48.dp), verticalArrangement = Arrangement.Center) {
        Text(title, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(hint, color = Color.LightGray, fontSize = 18.sp)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(value, onValue, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("URL") })
        Spacer(Modifier.height(18.dp))
        TvAction(action, onAction, Modifier.width(220.dp))
    }
}

@Composable
private fun WebScreen() {
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                webViewClient = WebViewClient()
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                loadUrl("http://fawanews.sc")
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun VideoScreen(uri: Uri, onPlayer: (ExoPlayer) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val exo = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(exo) {
        onPlayer(exo)
        onDispose { exo.release() }
    }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                this.player = exo
                useController = true
                keepScreenOn = true
            }
        },
        modifier = Modifier.fillMaxSize(),
        update = { view -> view.player = exo }
    )
}

@Composable
private fun DownloadsScreen(value: String, onValue: (String) -> Unit, notice: String, onDownload: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(48.dp), verticalArrangement = Arrangement.Center) {
        Text("TÉLÉCHARGEMENTS", fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text("Télécharge les fichiers vidéo dont tu disposes des droits. Ils sont enregistrés dans l'espace privé APTV de la télévision.",
            color = Color.LightGray, fontSize = 17.sp)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(value, onValue, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Adresse directe du fichier vidéo") })
        Spacer(Modifier.height(18.dp))
        TvAction("DÉMARRER LE TÉLÉCHARGEMENT", onDownload, Modifier.width(340.dp))
        Spacer(Modifier.height(18.dp))
        Text(notice, color = Color(0xFF42D6A4), fontSize = 16.sp)
    }
}

@Composable
private fun CenterMessage(message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message, color = Color.White, fontSize = 24.sp)
    }
}
