package com.aptv.app

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

private val AppBackground = Color(0xFF0B1016)
private val AppSurface = Color(0xFF151E28)
private val AppSurface2 = Color(0xFF1D2A36)
private val AppAccent = Color(0xFF42D6B0)
private val AppText = Color(0xFFF2F6F8)
private val AppMuted = Color(0xFF9BAAB7)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AppAccent,
                    onPrimary = Color(0xFF07130F),
                    background = AppBackground,
                    surface = AppSurface,
                    onSurface = AppText,
                    onSurfaceVariant = AppMuted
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
        containerColor = AppBackground,
        topBar = {
            Surface(
                color = AppBackground,
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(AppAccent, RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "A",
                            color = Color(0xFF07130F),
                            fontSize = 25.sp,
                            fontWeight = FontWeight.Black
                        )
                    }

                    Spacer(Modifier.width(12.dp))

                    Column {
                        Text(
                            "APTV ULTIMATE",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            letterSpacing = 1.sp
                        )
                        Text(
                            "PERSONAL EDITION",
                            color = AppMuted,
                            fontSize = 9.sp,
                            letterSpacing = 2.sp
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    Surface(
                        color = Color(0xFF18372F),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            "PERSONAL",
                            color = AppAccent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(
                                horizontal = 10.dp,
                                vertical = 6.dp
                            )
                        )
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = AppSurface,
                contentColor = AppText
            ) {
                NavigationBarItem(
                    selected = page == AppPage.HOME,
                    onClick = { page = AppPage.HOME },
                    icon = { Text("⌂", fontSize = 21.sp) },
                    label = { Text("Accueil") }
                )

                NavigationBarItem(
                    selected = page == AppPage.BROWSER,
                    onClick = { page = AppPage.BROWSER },
                    icon = { Text("◎", fontSize = 21.sp) },
                    label = { Text("Navigateur") }
                )

                NavigationBarItem(
                    selected = page == AppPage.PLAYER,
                    onClick = { page = AppPage.PLAYER },
                    icon = { Text("▶", fontSize = 19.sp) },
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
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Spacer(Modifier.height(4.dp))

        Text(
            "VOTRE ESPACE MULTIMÉDIA",
            color = AppAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp
        )

        Text(
            "Tout votre contenu.\nAu même endroit.",
            fontSize = 30.sp,
            lineHeight = 37.sp,
            fontWeight = FontWeight.ExtraBold,
            color = AppText
        )

        Text(
            "Naviguez sur Internet et profitez de vos contenus vidéo compatibles avec APTV Ultimate.",
            color = AppMuted,
            fontSize = 14.sp,
            lineHeight = 22.sp
        )

        Spacer(Modifier.height(4.dp))

        HomeFeatureCard(
            symbol = "◎",
            title = "Navigateur Internet",
            description = "Accédez à vos sites préférés et explorez les contenus vidéo du Web.",
            action = "Ouvrir le navigateur",
            onClick = openBrowser
        )

        HomeFeatureCard(
            symbol = "▶",
            title = "Lecteur multimédia",
            description = "Lisez vos flux vidéo et vos fichiers compatibles avec le moteur multimédia APTV.",
            action = "Ouvrir le lecteur",
            onClick = openPlayer
        )

        Surface(
            color = AppSurface,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(17.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text(
                    "TECHNOLOGIE APTV",
                    color = AppAccent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )

                Text(
                    "Un navigateur intégré et un moteur de lecture multimédia basés sur les technologies Android.",
                    color = AppMuted,
                    fontSize = 12.sp,
                    lineHeight = 19.sp
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    TechTag("WEB")
                    TechTag("HLS")
                    TechTag("DASH")
                    TechTag("MEDIA3")
                }
            }
        }

        Text(
            "APTV Ultimate • Version personnelle 1.0",
            color = AppMuted,
            fontSize = 10.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 5.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun HomeFeatureCard(
    symbol: String,
    title: String,
    description: String,
    action: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = AppSurface
        )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        Color(0xFF193B34),
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    symbol,
                    color = AppAccent,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                title,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                description,
                color = AppMuted,
                fontSize = 13.sp,
                lineHeight = 20.sp
            )

            Button(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(action, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun TechTag(label: String) {
    Surface(
        color = AppSurface2,
        shape = RoundedCornerShape(7.dp)
    ) {
        Text(
            label,
            color = AppAccent,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(
                horizontal = 8.dp,
                vertical = 6.dp
            )
        )
    }
}

@Composable
private fun BrowserScreen() {
    val context = LocalContext.current

    var address by remember {
        mutableStateOf("https://www.google.com")
    }

    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.javaScriptCanOpenWindowsAutomatically = false

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(
                    view: WebView?,
                    newProgress: Int
                ) {
                    progress = newProgress
                }
            }

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(
                    view: WebView?,
                    url: String?,
                    favicon: Bitmap?
                ) {
                    if (url != null) address = url
                    progress = 5
                }

                override fun onPageFinished(
                    view: WebView?,
                    url: String?
                ) {
                    if (url != null) address = url
                    progress = 100
                    canGoBack = canGoBack()
                    canGoForward = canGoForward()
                }
            }

            loadUrl("https://www.google.com")
        }
    }

    fun navigate(input: String) {
        val value = input.trim()
        if (value.isEmpty()) return

        val target = when {
            value.startsWith("https://") ||
                value.startsWith("http://") -> value

            value.contains(".") &&
                !value.contains(" ") -> "https://$value"

            else -> "https://www.google.com/search?q=${Uri.encode(value)}"
        }

        address = target
        webView.loadUrl(target)
    }

    BackHandler(enabled = canGoBack) {
        webView.goBack()
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
    ) {
        Text(
            "NAVIGATEUR",
            color = AppAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            modifier = Modifier.padding(
                start = 16.dp,
                top = 13.dp,
                bottom = 8.dp
            )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                label = { Text("Adresse ou recherche") }
            )

            Button(
                onClick = { navigate(address) },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(
                    horizontal = 13.dp,
                    vertical = 14.dp
                )
            ) {
                Text("GO")
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = {
                    if (webView.canGoBack()) webView.goBack()
                },
                enabled = canGoBack
            ) {
                Text("← Retour")
            }

            TextButton(
                onClick = {
                    if (webView.canGoForward()) webView.goForward()
                },
                enabled = canGoForward
            ) {
                Text("Suivant →")
            }

            TextButton(
                onClick = { webView.reload() }
            ) {
                Text("↻ Actualiser")
            }

            TextButton(
                onClick = { webView.loadUrl("https://www.google.com") }
            ) {
                Text("Accueil")
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = AppAccent
            )
        }

        AndroidView(
            factory = { webView },
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
        )
    }
}

@Composable
private fun PlayerScreen() {
    val context = LocalContext.current

    var mediaUrl by remember { mutableStateOf("") }
    var status by remember {
        mutableStateOf("En attente d'une adresse vidéo.")
    }

    var isPlaying by remember { mutableStateOf(false) }

    val player = remember {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                status = when (playbackState) {
                    Player.STATE_BUFFERING -> "Chargement du flux vidéo..."
                    Player.STATE_READY -> "Flux prêt."
                    Player.STATE_ENDED -> "Lecture terminée."
                    Player.STATE_IDLE -> "En attente d'une vidéo."
                    else -> status
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                status = "Erreur de lecture : ${error.errorCodeName}"
                isPlaying = false
            }
        }

        player.addListener(listener)

        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .background(AppBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Text(
            "LECTEUR MULTIMÉDIA",
            color = AppAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp
        )

        Text(
            "Votre lecteur vidéo",
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold
        )

        Text(
            "Lisez vos flux et fichiers vidéo compatibles.",
            color = AppMuted,
            fontSize = 13.sp
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(17.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.Black
            )
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(225.dp)
            )
        }

        OutlinedTextField(
            value = mediaUrl,
            onValueChange = { mediaUrl = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Adresse du flux vidéo") },
            placeholder = {
                Text("https://exemple.com/video.m3u8")
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        Button(
            onClick = {
                val url = mediaUrl.trim()

                if (
                    url.startsWith("https://") ||
                    url.startsWith("http://")
                ) {
                    try {
                        player.setMediaItem(
                            MediaItem.fromUri(url)
                        )
                        player.prepare()
                        player.play()
                        status = "Préparation de la lecture..."
                    } catch (error: Exception) {
                        status = "Impossible de lire cette adresse."
                    }
                } else {
                    status = "Adresse invalide. Utilisez HTTP ou HTTPS."
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                "▶  LANCER LA LECTURE",
                fontWeight = FontWeight.Bold
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    if (player.isPlaying) {
                        player.pause()
                    } else {
                        player.play()
                    }
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (isPlaying) "Pause" else "Reprendre")
            }

            OutlinedButton(
                onClick = {
                    player.stop()
                    status = "Lecture arrêtée."
                    isPlaying = false
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Arrêter")
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = AppSurface,
            shape = RoundedCornerShape(13.dp)
        ) {
            Column(
                modifier = Modifier.padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    "ÉTAT DU LECTEUR",
                    color = AppAccent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                Text(
                    status,
                    color = AppText,
                    fontSize = 13.sp
                )

                Text(
                    "Compatibilité prévue : HLS, DASH et fichiers vidéo pris en charge par Media3.",
                    color = AppMuted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp
                )
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}
