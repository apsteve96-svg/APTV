package com.aptv.app

import android.os.Bundle
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.util.Rational

import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.pm.ActivityInfo
import android.net.Uri
import java.util.concurrent.Executor
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.cast.MediaRouteButtonFactory
import androidx.mediarouter.app.MediaRouteButton
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.aptv.app.player.PlaybackService

import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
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
import com.aptv.app.ui.AptvTopBar
import com.aptv.app.ui.AptvHome
import com.aptv.app.ui.LiveTvScreen
import com.aptv.app.ui.AptvSettings
import com.aptv.app.ui.AptvVideoSurface
import com.aptv.app.browser.DetectedVideo
import com.aptv.app.player.PlayerStatus
import com.aptv.app.player.StreamDiagnosticsReader
import com.aptv.app.settings.APTVSettings
import com.aptv.app.settings.PlaybackProfile
import com.aptv.app.settings.SettingsRepository
import com.aptv.app.settings.profileDescription
import com.aptv.app.settings.profileLabel
import com.aptv.app.i18n.AppLanguage
import com.aptv.app.i18n.AppLanguageRepository
import com.aptv.app.i18n.tr
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.LayoutDirection

private val AppBackground = Color(0xFF070B16)
private val AppSurface = Color(0xFF121D32)
private val AppSurface2 = Color(0xFF1B2A47)
private val AppAccent = Color(0xFF1685FF)
private val AppText = Color(0xFFFFFFFF)
private val AppMuted = Color(0xFF9AA8BB)

class MainActivity : FragmentActivity() {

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
        val television = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        if (television) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            @Suppress("DEPRECATION")
            val immersiveFlags = android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
                android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            window.decorView.systemUiVisibility = immersiveFlags
        }
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AppAccent,
                    onPrimary = Color.White,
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
    HOME, BROWSER, PLAYER, LIVE_TV, SETTINGS
}

@Composable
private fun APTVApp() {
    val context = LocalContext.current
    val tvMode = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) }
    var language by remember { mutableStateOf(AppLanguageRepository.load(context)) }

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
    var hasMediaItem by remember {
        mutableStateOf(false)
    }

    DisposableEffect(mediaController) {
        val player = mediaController

        if (player == null) {
            controllerPlaying = false
            hasMediaItem = false
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    controllerPlaying = isPlaying
                }

                override fun onMediaItemTransition(
                    mediaItem: MediaItem?,
                    reason: Int
                ) {
                    hasMediaItem = mediaItem != null
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    hasMediaItem = player.currentMediaItem != null
                }
            }

            player.addListener(listener)
            controllerPlaying = player.isPlaying
            hasMediaItem = player.currentMediaItem != null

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
    var pendingUrl by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(page) {
        if (page == AppPage.BROWSER) browserStarted = true
    }

    // Global navigation fallback: the browser handles WebView history and
    // its library first; this handler returns to the app's home screen.
    BackHandler(enabled = !pipMode && page != AppPage.HOME) {
        page = AppPage.HOME
    }

    CompositionLocalProvider(LocalLayoutDirection provides if (language == AppLanguage.ARABIC) LayoutDirection.Rtl else LayoutDirection.Ltr) {
    Scaffold(
        containerColor = AppBackground,
        topBar = {
            if (!pipMode) {
                AptvTopBar(
                    items = listOf("home", "browser", "player", "live_tv", "settings").map { tr(language, it) },
                    selected = when (page) {
                        AppPage.HOME -> 0
                        AppPage.BROWSER -> 1
                        AppPage.PLAYER -> 2
                        AppPage.LIVE_TV -> 3
                        AppPage.SETTINGS -> 4
                    },
                    tvMode = tvMode,
                    onSelect = { index ->
                        page = when (index) {
                            0 -> AppPage.HOME
                            1 -> AppPage.BROWSER
                            2 -> AppPage.PLAYER
                            3 -> AppPage.LIVE_TV
                            else -> AppPage.SETTINGS
                        }
                    }
                )
            }
        },
        bottomBar = { }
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
                            pendingUrl = pendingUrl,
                            onPendingConsumed = { pendingUrl = null },
                            onOpenVideo = { video ->
                                selectedVideo = video
                                page = AppPage.PLAYER
                            }
                        )
                    }
                }

                when (if (pipMode) AppPage.PLAYER else page) {
                AppPage.HOME -> AptvHome(
                    language = language,
                    onOpenUrl = { url ->
                        pendingUrl = url
                        page = AppPage.BROWSER
                    },
                    onResumeBrowser = { page = AppPage.BROWSER },
                    onOpenPlayer = { page = AppPage.PLAYER },
                    onPlayVideo = { video ->
                        selectedVideo = video
                        page = AppPage.PLAYER
                    },
                    onOpenLiveTv = { page = AppPage.LIVE_TV },
                    tvMode = tvMode
                )

                AppPage.BROWSER -> Unit

                AppPage.PLAYER -> PlayerScreen(
                    initialVideo = selectedVideo,
                    onVideoConsumed = { selectedVideo = null },
                    controller = mediaController,
                    pipMode = pipMode
                )

                AppPage.LIVE_TV -> LiveTvScreen(controller = mediaController, tvMode = tvMode, language = language)

                AppPage.SETTINGS -> AptvSettings(language = language, onLanguageChange = { selected ->
                    AppLanguageRepository.save(context, selected)
                    language = selected
                })
            }

            // Keep a compact in-app player mounted while the user browses other sections.
            if (!pipMode && page != AppPage.PLAYER && hasMediaItem && mediaController != null) {
                MiniPlayerOverlay(
                    controller = mediaController!!,
                    isPlaying = controllerPlaying,
                    onExpand = { page = AppPage.PLAYER },
                    onTogglePlayback = {
                        if (mediaController!!.isPlaying) mediaController!!.pause()
                        else mediaController!!.play()
                    },
                    onClose = {
                        mediaController?.stop()
                        mediaController?.clearMediaItems()
                        hasMediaItem = false
                    },
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }
    }
    }
}

@OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun MiniPlayerOverlay(
    controller: MediaController,
    isPlaying: Boolean,
    onExpand: () -> Unit,
    onTogglePlayback: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        var width by remember { mutableStateOf(196.dp) }
        var dragX by remember { mutableFloatStateOf(0f) }
        var dragY by remember { mutableFloatStateOf(0f) }
        val density = androidx.compose.ui.platform.LocalDensity.current
        val maxWidthPx = constraints.maxWidth.toFloat()
        val maxHeightPx = constraints.maxHeight.toFloat()
        val widthPx = with(density) { width.toPx() }
        val heightPx = with(density) { (width * 0.78f).toPx() }
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset { IntOffset(dragX.roundToInt(), dragY.roundToInt()) }
                .pointerInput(maxWidthPx, maxHeightPx, width) {
                    detectDragGestures { change, amount ->
                        change.consume()
                        dragX = (dragX + amount.x).coerceIn(-(maxWidthPx - widthPx).coerceAtLeast(0f), 0f)
                        dragY = (dragY + amount.y).coerceIn(-(maxHeightPx - heightPx).coerceAtLeast(0f), 0f)
                    }
                }
                .padding(12.dp)
                .width(width),
            color = AppSurface,
            shape = RoundedCornerShape(14.dp),
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier.padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    factory = { viewContext ->
                        PlayerView(viewContext).apply {
                            player = controller
                            useController = false
                            keepScreenOn = true
                            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                        }
                    },
                    update = {
                        it.player = controller
                        it.useController = false
                        it.keepScreenOn = true
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { width = (width - 24.dp).coerceAtLeast(160.dp) }) {
                        Text("−", color = AppText, fontSize = 16.sp)
                    }
                    TextButton(onClick = onExpand) { Text("Agrandir", color = AppText, fontSize = 12.sp) }
                    AndroidView(
                        modifier = Modifier.size(42.dp),
                        factory = { viewContext ->
                            MediaRouteButton(viewContext).also { button ->
                                MediaRouteButtonFactory.setUpMediaRouteButton(viewContext, button)
                            }
                        }
                    )
                    TextButton(onClick = onTogglePlayback) { Text(if (isPlaying) "Pause" else "Lire", color = AppAccent, fontSize = 12.sp) }
                    TextButton(onClick = { width = (width + 24.dp).coerceAtMost(320.dp) }) {
                        Text("+", color = AppText, fontSize = 16.sp)
                    }
                    TextButton(onClick = onClose) { Text("×", color = Color(0xFFFF8A80), fontSize = 16.sp) }
                }
                Text("Maintenir et glisser pour déplacer", color = AppMuted, fontSize = 9.sp)
            }
        }
    }
}
@OptIn(androidx.media3.common.util.UnstableApi::class)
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
        if (player.playbackState == Player.STATE_READY) {
            com.aptv.app.player.DiagnosticsExport.markReady()
        }
        com.aptv.app.player.ResumeStore.track(context, player)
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
                    if (!isPlaying) com.aptv.app.player.ResumeStore.saveNow(context, controller)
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
                com.aptv.app.player.ResumeStore.saveNow(context, controller)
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

    fun loadStream(
        url: String,
        autoplay: Boolean,
        detectedFormat: String? = null
    ) {
        val player = controller ?: return
        val cleanUrl = url.trim()

        if (!cleanUrl.startsWith("https://") &&
            !cleanUrl.startsWith("http://")
        ) return

        // Some providers hide the real format behind signed or extensionless URLs.
        // Keep the format detected by the browser instead of relying only on the URL.
        val path = cleanUrl.substringBefore("?").lowercase()
        val format = detectedFormat?.uppercase()
        val mime = when {
            format == "HLS" || path.endsWith(".m3u8") ->
                MimeTypes.APPLICATION_M3U8
            format == "DASH" || path.endsWith(".mpd") ->
                MimeTypes.APPLICATION_MPD
            else -> null
        }

        val builder = MediaItem.Builder().setUri(Uri.parse(cleanUrl)).setMediaId(cleanUrl)
        if (mime != null) builder.setMimeType(mime)
        // A 30-second live offset is an ExoPlayer live-position target, not
        // a claim that 30 seconds are downloaded into local memory. It only
        // applies to HLS/DASH streams whose manifests expose a seekable live window.
        val playbackPreferences = SettingsRepository.load(context)
        if (mime != null && playbackPreferences.liveDelayEnabled) {
            builder.setLiveConfiguration(
                MediaItem.LiveConfiguration.Builder()
                    .setTargetOffsetMs(playbackPreferences.liveTargetOffsetMs)
                    .build()
            )
        }

        try {
            com.aptv.app.player.StreamContext.activate(cleanUrl)
            com.aptv.app.player.DiagnosticsExport.markLoad()
            // Live streams must always start at the live edge. Never apply a
            // stale VOD resume position to an HLS/DASH live manifest.
            val resumePosition = if (mime == null) {
                runCatching { com.aptv.app.player.ResumeStore.get(context, cleanUrl) }.getOrDefault(0L)
            } else 0L
            player.setMediaItem(builder.build(), resumePosition)
            if (settings.saveHistory) {
                runCatching { com.aptv.app.data.VideoHistory.add(context, cleanUrl) }
            }
            player.prepare()
            player.playWhenReady = autoplay
            if (autoplay) player.play()
            refreshStatus(player)
        } catch (error: Exception) {
            // Invalid/unsupported stream metadata must not crash the whole app.
            runCatching { player.stop() }
            playerStatus = PlayerStatus(
                state = "ERROR",
                error = "Impossible d'ouvrir ce flux : ${error.message ?: error.javaClass.simpleName}"
            )
        }
    }

    LaunchedEffect(initialVideo?.url, controller) {
        val url = initialVideo?.url
        if (controller != null && !url.isNullOrBlank()) {
            address = url
            loadStream(url, settings.autoplay, initialVideo.format)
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "LECTEUR MULTIMÉDIA",
                color = AppAccent,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 1.5.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Caster sur TV", color = AppText, fontSize = 12.sp)
                AndroidView(
                    modifier = Modifier.size(48.dp),
                    factory = { viewContext ->
                        MediaRouteButton(viewContext).also { button ->
                            MediaRouteButtonFactory.setUpMediaRouteButton(viewContext, button)
                        }
                    }
                )
            }
        }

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

        AptvVideoSurface(
            controller = controller,
            keepScreenOn = settings.keepScreenOn
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Diffuser cette vidéo sur un téléviseur", color = AppMuted, fontSize = 12.sp)
            AndroidView(
                modifier = Modifier.size(52.dp),
                factory = { viewContext ->
                    MediaRouteButton(viewContext).also { button ->
                        MediaRouteButtonFactory.setUpMediaRouteButton(viewContext, button)
                    }
                }
            )
        }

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
                    "PROFIL : ${profileLabel(settings.profile)}",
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

                Button(
                    onClick = {
                        com.aptv.app.player.DiagnosticsExport.copy(
                            context,
                            com.aptv.app.player.DiagnosticsExport.build(
                                controller,
                                diagnostics,
                                playerStatus.error,
                                profileLabel(settings.profile)
                            )
                        )
                    }
                ) {
                    Text("Copier le diagnostic")
                }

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

