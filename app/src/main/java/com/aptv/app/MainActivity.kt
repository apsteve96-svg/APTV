package com.aptv.app

import android.os.Bundle
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.util.Rational

import android.content.ComponentName
import android.net.Uri
import java.util.concurrent.Executor
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.aptv.app.player.PlaybackService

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.aptv.app.browser.BrowserScreen
import com.aptv.app.browser.DetectedVideo
import com.aptv.app.player.PlayerStatus
import com.aptv.app.player.StreamDiagnosticsReader
import com.aptv.app.settings.APTVSettings
import com.aptv.app.settings.PlaybackProfile
import com.aptv.app.settings.SettingsRepository

private val AppBackground = Color(0xFF0B1016)
private val AppSurface = Color(0xFF151E28)
private val AppSurface2 = Color(0xFF1D2A36)
private val AppAccent = Color(0xFF42D6B0)
private val AppText = Color(0xFFF2F6F8)
private val AppMuted = Color(0xFF9BAAB7)

class MainActivity : ComponentActivity() {

    private var pipEnabled = false

    var isPipMode by mutableStateOf(false)
        private set

    fun setPipEnabled(enabled: Boolean) {
        pipEnabled = enabled

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val builder = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setAutoEnterEnabled(enabled)
            }

            setPictureInPictureParams(builder.build())
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()

        if (pipEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S
        ) {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
            )
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(
            isInPictureInPictureMode,
            newConfig
        )
        isPipMode = isInPictureInPictureMode
    }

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
    HOME, BROWSER, PLAYER, SETTINGS
}

@Composable
private fun APTVApp() {
    val context = LocalContext.current

    val sessionToken = remember(context) {
        SessionToken(context, ComponentName(context, PlaybackService::class.java))
    }

    val controllerFuture = remember(sessionToken) {
        MediaController.Builder(context, sessionToken).buildAsync()
    }

    var mediaController by remember {
        mutableStateOf<MediaController?>(null)
    }

    DisposableEffect(controllerFuture) {
        val listener = Runnable {
            mediaController = runCatching {
                controllerFuture.get()
            }.getOrNull()
        }

        controllerFuture.addListener(listener, Executor { it.run() })

        onDispose {
            MediaController.releaseFuture(controllerFuture)
        }
    }

    var page by remember { mutableStateOf(AppPage.HOME) }

    var controllerPlaying by remember {
        mutableStateOf(false)
    }

    DisposableEffect(mediaController) {
        val player = mediaController

        if (player == null) {
            controllerPlaying = false
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    controllerPlaying = isPlaying
                }
            }

            player.addListener(listener)
            controllerPlaying = player.isPlaying

            onDispose {
                player.removeListener(listener)
            }
        }
    }

    val activity = context as? MainActivity
    val pipMode = activity?.isPipMode ?: false

    SideEffect {
        activity?.setPipEnabled(controllerPlaying)
    }

    var selectedVideo by remember { mutableStateOf<DetectedVideo?>(null) }

    var browserStarted by remember { mutableStateOf(false) }
    LaunchedEffect(page) {
        if (page == AppPage.BROWSER) browserStarted = true
    }

    Scaffold(
        containerColor = AppBackground,
        topBar = {
            if (!pipMode) {
            Surface(color = AppBackground, shadowElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 13.dp),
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
            }
        },
        bottomBar = {
            if (!pipMode) {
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
                    label = { Text("Web") }
                )
                NavigationBarItem(
                    selected = page == AppPage.PLAYER,
                    onClick = { page = AppPage.PLAYER },
                    icon = { Text("▶", fontSize = 19.sp) },
                    label = { Text("Lecteur") }
                )
                NavigationBarItem(
                    selected = page == AppPage.SETTINGS,
                    onClick = { page = AppPage.SETTINGS },
                    icon = { Text("⚙", fontSize = 19.sp) },
                    label = { Text("Réglages") }
                )
            }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (browserStarted) {
                    Box(
                        modifier = if (page == AppPage.BROWSER && !pipMode) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier.size(0.dp)
                        }
                    ) {
                        BrowserScreen(
                            active = page == AppPage.BROWSER && !pipMode,
                            onOpenVideo = { video ->
                                selectedVideo = video
                                page = AppPage.PLAYER
                            }
                        )
                    }
                }

                when (if (pipMode) AppPage.PLAYER else page) {
                AppPage.HOME -> HomeScreen(
                    openBrowser = { page = AppPage.BROWSER },
                    openPlayer = { page = AppPage.PLAYER },
                    openSettings = { page = AppPage.SETTINGS }
                )

                AppPage.BROWSER -> Unit

                AppPage.PLAYER -> PlayerScreen(
                    initialVideo = selectedVideo,
                    onVideoConsumed = { selectedVideo = null },
                    controller = mediaController,
                    pipMode = pipMode
                )

                AppPage.SETTINGS -> SettingsScreen()
            }
        }
    }
}

@Composable
private fun HomeScreen(
    openBrowser: () -> Unit,
    openPlayer: () -> Unit,
    openSettings: () -> Unit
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

        HomeFeatureCard(
            symbol = "◎",
            title = "Navigateur Internet",
            description = "Accédez à vos sites préférés et détectez les flux vidéo compatibles.",
            action = "Ouvrir le navigateur",
            onClick = openBrowser
        )

        HomeFeatureCard(
            symbol = "▶",
            title = "Lecteur multimédia",
            description = "Lisez vos flux HLS, DASH et fichiers vidéo pris en charge par Media3.",
            action = "Ouvrir le lecteur",
            onClick = openPlayer
        )

        HomeFeatureCard(
            symbol = "⚙",
            title = "Configuration",
            description = "Personnalisez le comportement du navigateur et les profils de lecture.",
            action = "Configurer APTV",
            onClick = openSettings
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
                    "Un navigateur intégré et un moteur multimédia basés sur les technologies Android.",
                    color = AppMuted,
                    fontSize = 12.sp,
                    lineHeight = 19.sp
                )

                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    TechTag("WEB")
                    TechTag("HLS")
                    TechTag("DASH")
                    TechTag("MEDIA3")
                }
            }
        }

        Text(
            "APTV Ultimate • Version personnelle 2.0",
            color = AppMuted,
            fontSize = 10.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
            textAlign = TextAlign.Center
        )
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
        colors = CardDefaults.cardColors(containerColor = AppSurface)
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
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}


@Composable
private fun PlayerScreen(
    initialVideo: DetectedVideo?,
    onVideoConsumed: () -> Unit,
    controller: MediaController?,
    pipMode: Boolean
) {
    val context = LocalContext.current
    val settings = remember { SettingsRepository.load(context) }

    var address by remember { mutableStateOf("") }
    var playerStatus by remember { mutableStateOf(PlayerStatus()) }
    var speed by remember { mutableFloatStateOf(1f) }

    fun refreshStatus(player: Player) {
        playerStatus = PlayerStatus(
            state = when (player.playbackState) {
                Player.STATE_IDLE -> "IDLE"
                Player.STATE_BUFFERING -> "BUFFERING"
                Player.STATE_READY -> "READY"
                Player.STATE_ENDED -> "ENDED"
                else -> "UNKNOWN"
            },
            isPlaying = player.isPlaying,
            position = player.currentPosition.coerceAtLeast(0L),
            duration = player.duration.takeIf { it > 0L } ?: 0L,
            bufferedPosition = player.bufferedPosition.coerceAtLeast(0L),
            error = player.playerError?.message
        )
    }

    DisposableEffect(controller) {
        if (controller == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    refreshStatus(controller)
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    refreshStatus(controller)
                }

                override fun onPlayerError(
                    error: androidx.media3.common.PlaybackException
                ) {
                    refreshStatus(controller)
                }

                override fun onMediaItemTransition(
                    mediaItem: MediaItem?,
                    reason: Int
                ) {
                    refreshStatus(controller)
                }
            }

            controller.addListener(listener)
            refreshStatus(controller)

            onDispose {
                controller.removeListener(listener)
            }
        }
    }

    LaunchedEffect(controller) {
        val player = controller
        if (player != null) {
            while (true) {
                refreshStatus(player)
                kotlinx.coroutines.delay(1000)
            }
        }
    }

    fun loadStream(url: String, autoplay: Boolean) {
        val player = controller ?: return
        val cleanUrl = url.trim()

        if (!cleanUrl.startsWith("https://") &&
            !cleanUrl.startsWith("http://")
        ) return

        val path = cleanUrl.substringBefore("?").lowercase()
        val mime = when {
            path.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
            path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            else -> null
        }

        val builder = MediaItem.Builder().setUri(Uri.parse(cleanUrl))
        if (mime != null) builder.setMimeType(mime)

        player.setMediaItem(builder.build())
        player.prepare()
        player.playWhenReady = autoplay
        if (autoplay) player.play()

        refreshStatus(player)
    }

    LaunchedEffect(initialVideo?.url, controller) {
        val url = initialVideo?.url
        if (controller != null && !url.isNullOrBlank()) {
            address = url
            loadStream(url, settings.autoplay)
            onVideoConsumed()
        }
    }

    val diagnostics = remember(playerStatus, controller) {
        if (controller != null) {
            StreamDiagnosticsReader.read(controller)
        } else {
            com.aptv.app.player.StreamDiagnostics()
        }
    }

    if (pipMode) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    player = controller
                    useController = false
                    keepScreenOn = true
                }
            },
            update = {
                it.player = controller
                it.useController = false
                it.keepScreenOn = true
            }
        )
    } else {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Text(
            "LECTEUR MULTIMÉDIA",
            color = AppAccent,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = 1.5.sp
        )

        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Adresse du flux vidéo") },
            placeholder = { Text("https://exemple.com/video.m3u8") },
            singleLine = true
        )

        Button(
            onClick = { loadStream(address, true) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            enabled = controller != null &&
                (address.startsWith("https://") ||
                 address.startsWith("http://"))
        ) {
            Text("▶  LANCER LA LECTURE", fontWeight = FontWeight.Bold)
        }

        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black, RoundedCornerShape(12.dp)),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    player = controller
                    useController = true
                    keepScreenOn = settings.keepScreenOn
                }
            },
            update = {
                it.player = controller
                it.keepScreenOn = settings.keepScreenOn
            }
        )

        if (controller == null) {
            Text("Connexion au moteur multimédia…", color = AppMuted)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val player = controller ?: return@OutlinedButton
                    if (player.isPlaying) player.pause() else player.play()
                },
                modifier = Modifier.weight(1f),
                enabled = controller != null
            ) {
                Text(if (playerStatus.isPlaying) "Pause" else "Reprendre")
            }

            OutlinedButton(
                onClick = { controller?.stop() },
                modifier = Modifier.weight(1f),
                enabled = controller != null
            ) {
                Text("Arrêter")
            }
        }

        Surface(
            color = AppSurface,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text(
                    "VITESSE DE LECTURE",
                    color = AppAccent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                )

                Text(
                    "${"%.2f".format(speed)}×",
                    color = AppText,
                    fontWeight = FontWeight.Bold
                )

                Slider(
                    value = speed,
                    onValueChange = {
                        speed = it
                        controller?.setPlaybackParameters(PlaybackParameters(it))
                    },
                    valueRange = 0.25f..3f,
                    enabled = controller != null
                )

                Text(
                    "PROFIL : ${settings.profile.name}",
                    color = AppMuted,
                    fontSize = 11.sp
                )
            }
        }

        Surface(
            color = AppSurface,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "DIAGNOSTICS DU FLUX",
                    color = AppAccent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                DiagnosticLine("État", diagnostics.playbackState)
                DiagnosticLine("Résolution", diagnostics.resolution)
                DiagnosticLine("Débit vidéo", diagnostics.bitrate)
                DiagnosticLine("Codec vidéo", diagnostics.videoCodec)
                DiagnosticLine("Codec audio", diagnostics.audioCodec)
                DiagnosticLine("Tampon", "${diagnostics.bufferPercent} %")
                DiagnosticLine("Position", "${diagnostics.positionSeconds} s")
                DiagnosticLine("Durée", "${diagnostics.durationSeconds} s")

                if (playerStatus.error != null) {
                    Text(
                        playerStatus.error!!,
                        color = Color(0xFFFF8A80),
                        fontSize = 12.sp
                    )
                }
            }
        }

        Text(
            "La compatibilité dépend du format, du serveur et des éventuelles protections du flux.",
            color = AppMuted,
            fontSize = 11.sp,
            lineHeight = 17.sp
        )
    }
}
    }

@Composable
private fun DiagnosticLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = AppMuted, fontSize = 12.sp)
        Text(value, color = AppText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SettingsScreen() {
    val context = LocalContext.current
    var settings by remember {
        mutableStateOf(SettingsRepository.load(context))
    }

    fun update(value: APTVSettings) {
        settings = value
        SettingsRepository.save(context, value)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        Text(
            "RÉGLAGES APTV",
            color = AppAccent,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 1.5.sp
        )

        Surface(
            color = AppSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Profil de lecture", fontWeight = FontWeight.Bold)

                PlaybackProfile.values().forEach { profile ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.profile == profile,
                            onClick = { update(settings.copy(profile = profile)) }
                        )
                        Column {
                            Text(profile.name)
                            Text(
                                when (profile) {
                                    PlaybackProfile.STABLE -> "Tampon équilibré pour une lecture régulière."
                                    PlaybackProfile.DIRECT -> "Démarrage plus rapide, réseau stable recommandé."
                                    PlaybackProfile.ECONOMY -> "Tampon plus important pour les connexions irrégulières."
                                },
                                color = AppMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        Surface(
            color = AppSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(15.dp)) {
                SettingSwitch(
                    "Lecture automatique",
                    "Démarrer automatiquement les vidéos ouvertes.",
                    settings.autoplay
                ) { update(settings.copy(autoplay = it)) }

                HorizontalDivider(color = AppSurface2)

                SettingSwitch(
                    "Enregistrer l'historique",
                    "Conserver les pages visitées.",
                    settings.saveHistory
                ) { update(settings.copy(saveHistory = it)) }

                HorizontalDivider(color = AppSurface2)

                SettingSwitch(
                    "Accélération matérielle",
                    "Autoriser l'accélération vidéo prise en charge par Android.",
                    settings.hardwareAcceleration
                ) { update(settings.copy(hardwareAcceleration = it)) }

                HorizontalDivider(color = AppSurface2)

                SettingSwitch(
                    "Garder l'écran allumé",
                    "Empêcher la mise en veille pendant la lecture.",
                    settings.keepScreenOn
                ) { update(settings.copy(keepScreenOn = it)) }
            }
        }

        Text(
            "Les réglages sont enregistrés sur cet appareil.",
            color = AppMuted,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(
                description,
                color = AppMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
