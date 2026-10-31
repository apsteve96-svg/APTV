package com.aptv.app

import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF43B5A0),
                    background = Color(0xFF101418),
                    surface = Color(0xFF1B2228)
                )
            ) {
                APTVApp()
            }
        }
    }
}

private enum class AppPage {
    HOME, BROWSER, PLAYER
}

@Composable
private fun APTVApp() {
    var page by remember { mutableStateOf(AppPage.HOME) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "APTV",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("ULTIMATE", style = MaterialTheme.typography.labelLarge)
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = page == AppPage.HOME,
                    onClick = { page = AppPage.HOME },
                    icon = { Text("⌂") },
                    label = { Text("Accueil") }
                )
                NavigationBarItem(
                    selected = page == AppPage.BROWSER,
                    onClick = { page = AppPage.BROWSER },
                    icon = { Text("◎") },
                    label = { Text("Navigateur") }
                )
                NavigationBarItem(
                    selected = page == AppPage.PLAYER,
                    onClick = { page = AppPage.PLAYER },
                    icon = { Text("▶") },
                    label = { Text("Lecteur") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (page) {
                AppPage.HOME -> HomeScreen(
                    openBrowser = { page = AppPage.BROWSER },
                    openPlayer = { page = AppPage.PLAYER }
                )
                AppPage.BROWSER -> BrowserScreen()
                AppPage.PLAYER -> PlayerScreen()
            }
        }
    }
}

@Composable
private fun HomeScreen(
    openBrowser: () -> Unit,
    openPlayer: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "Bienvenue sur APTV",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Text(
            "Votre espace personnel de navigation et de lecture multimédia.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FeatureCard(
            title = "Navigateur Internet",
            description = "Explorez vos sites et contenus vidéo.",
            action = "Ouvrir le navigateur",
            onClick = openBrowser
        )

        FeatureCard(
            title = "Lecteur multimédia",
            description = "Préparez la lecture de vos flux vidéo compatibles.",
            action = "Ouvrir le lecteur",
            onClick = openPlayer
        )

        Text(
            "APTV Ultimate • Personal Edition",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FeatureCard(
    title: String,
    description: String,
    action: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(
                description,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onClick) {
                Text(action)
            }
        }
    }
}

@Composable
private fun BrowserScreen() {
    val context = LocalContext.current
    var address by remember { mutableStateOf("https://www.google.com") }
    var currentUrl by remember { mutableStateOf("https://www.google.com") }

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = true
            webViewClient = WebViewClient()
            loadUrl(currentUrl)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Adresse Internet") }
            )

            Button(
                onClick = {
                    val target = when {
                        address.startsWith("https://") ||
                            address.startsWith("http://") -> address
                        address.contains(".") && !address.contains(" ") ->
                            "https://$address"
                        else ->
                            "https://www.google.com/search?q=${address.replace(" ", "+")}"
                    }

                    currentUrl = target
                    webView.loadUrl(target)
                },
                modifier = Modifier.align(Alignment.CenterVertically)
            ) {
                Text("GO")
            }
        }

        AndroidView(
            factory = { webView },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun PlayerScreen() {
    val context = LocalContext.current
    var mediaUrl by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("En attente d'une adresse vidéo.") }

    val player = remember {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(player) {
        onDispose {
            player.release()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Lecteur APTV",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = mediaUrl,
            onValueChange = { mediaUrl = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("URL du flux vidéo") },
            placeholder = { Text("https://exemple.com/video.m3u8") },
            singleLine = true
        )

        Button(
            onClick = {
                val url = mediaUrl.trim()
                if (url.startsWith("https://") || url.startsWith("http://")) {
                    try {
                        player.setMediaItem(MediaItem.fromUri(url))
                        player.prepare()
                        player.play()
                        status = "Chargement du flux..."
                    } catch (error: Exception) {
                        status = "Erreur : ${error.localizedMessage}"
                    }
                } else {
                    status = "Adresse vidéo invalide."
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Lire la vidéo")
        }

        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
        )

        Text(
            status,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            "Formats prévus : HLS, DASH et fichiers vidéo compatibles.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
