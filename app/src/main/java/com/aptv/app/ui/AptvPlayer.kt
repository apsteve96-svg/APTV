@file:OptIn(androidx.media3.common.util.UnstableApi::class, androidx.media3.common.util.ExperimentalApi::class)

package com.aptv.app.ui

import android.view.View
import android.content.Context
import android.app.Activity
import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.cast.MediaRouteButtonViewProvider
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.session.MediaController
import androidx.media3.ui.PlayerView
import com.yinnho.upnpcast.DLNACast
import com.yinnho.upnpcast.CastOptions
import kotlinx.coroutines.launch
import com.aptv.app.player.VideoEnhancementEngine
import com.aptv.app.settings.SettingsRepository
import com.aptv.app.settings.VideoEnhancementMode

private fun Modifier.playerGestures(context: Context): Modifier = pointerInput(context) {
    var brightnessSide = true
    detectDragGesturesAfterLongPress(
        onDragStart = { point -> brightnessSide = point.x < size.width / 2f },
        onDrag = { change, amount ->
            change.consume()
            val height = size.height.toFloat().coerceAtLeast(1f)
            if (brightnessSide) {
                val activity = context as? Activity
                if (activity != null) {
                    val attributes = activity.window.attributes
                    val current = if (attributes.screenBrightness < 0f) 0.5f else attributes.screenBrightness
                    attributes.screenBrightness = (current - amount.y / height).coerceIn(0.03f, 1f)
                    activity.window.attributes = attributes
                }
            } else {
                val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                val delta = (-amount.y / height * max).roundToInt()
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (current + delta).coerceIn(0, max), 0)
            }
        }
    )
}
private data class MediaTrackOption(val label: String, val group: Tracks.Group, val index: Int)

private fun readTrackOptions(player: Player, type: Int): List<MediaTrackOption> {
    val result = mutableListOf<MediaTrackOption>()
    player.currentTracks.groups.forEach { group ->
        if (group.type == type) {
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val format = group.getTrackFormat(i)
                val lang = format.language?.takeIf { it.isNotBlank() && it != "und" }
                val name = format.label?.takeIf { it.isNotBlank() } ?: lang ?: "Piste " + (i + 1)
                result.add(MediaTrackOption(name, group, i))
            }
        }
    }
    return result
}

private fun applyTrack(player: Player, type: Int, option: MediaTrackOption?, disabled: Boolean = false) {
    val builder = player.trackSelectionParameters.buildUpon()
        .clearOverridesOfType(type)
        .setTrackTypeDisabled(type, disabled)
    if (option != null) {
        builder.setTrackTypeDisabled(type, false)
            .setOverrideForType(TrackSelectionOverride(option.group.mediaTrackGroup, listOf(option.index)))
    }
    player.trackSelectionParameters = builder.build()
}
private data class QualityOption(
    val height: Int,
    val label: String,
    val group: Tracks.Group,
    val trackIndex: Int
)

private fun heightLabel(h: Int): String = when {
    h >= 2160 -> "${h}p (4K)"
    h >= 1080 -> "${h}p (Full HD)"
    h >= 720 -> "${h}p (HD)"
    else -> "${h}p"
}

private fun readQualityOptions(player: Player): List<QualityOption> {
    val found = mutableListOf<QualityOption>()
    for (group in player.currentTracks.groups) {
        if (group.type != C.TRACK_TYPE_VIDEO) continue
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val height = group.getTrackFormat(i).height
            if (height <= 0) continue
            found.add(QualityOption(height, heightLabel(height), group, i))
        }
    }
    return found
        .groupBy { it.height }
        .map { entry ->
            entry.value.maxByOrNull {
                it.group.getTrackFormat(it.trackIndex).bitrate
            } ?: entry.value.first()
        }
        .sortedByDescending { it.height }
}

private fun applyQuality(player: Player, option: QualityOption?) {
    val builder = player.trackSelectionParameters.buildUpon()
    if (option == null) {
        builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
    } else {
        builder.setOverrideForType(
            TrackSelectionOverride(option.group.mediaTrackGroup, listOf(option.trackIndex))
        )
    }
    player.trackSelectionParameters = builder.build()
}

@Composable
fun AptvVideoSurface(
    controller: MediaController?,
    keepScreenOn: Boolean
) {
    var fullscreen by remember { mutableStateOf(false) }
    var showQuality by remember { mutableStateOf(false) }
    var tracksVersion by remember { mutableIntStateOf(0) }
    var selectedHeight by remember { mutableStateOf<Int?>(null) }
    var showAudio by remember { mutableStateOf(false) }
    var showSubtitles by remember { mutableStateOf(false) }
    var showEnhancement by remember { mutableStateOf(false) }
    var showDlnaPicker by remember { mutableStateOf(false) }
    var dlnaDevices by remember { mutableStateOf<List<DLNACast.Device>>(emptyList()) }
    var dlnaScanning by remember { mutableStateOf(false) }
    var dlnaConnected by remember { mutableStateOf(false) }
    var dlnaMessage by remember { mutableStateOf<String?>(null) }
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    val context = LocalContext.current
    val qualityPrefs = remember(context) { context.getSharedPreferences("aptv_playback", Context.MODE_PRIVATE) }
    var enhancementMode by remember { mutableStateOf(SettingsRepository.load(context).videoEnhancementMode) }
    val deviceProfile = remember(context) { VideoEnhancementEngine.detectDevice(context) }

    fun discoverDlnaDevices() {
        showDlnaPicker = true
        dlnaScanning = true
        dlnaMessage = null
        coroutineScope.launch {
            try {
                dlnaDevices = DLNACast.search(timeout = 6000L)
                if (dlnaDevices.isEmpty()) {
                    dlnaMessage = "Aucun appareil DLNA détecté. Vérifiez que le téléphone et le téléviseur sont sur le même Wi-Fi."
                }
            } catch (error: Exception) {
                dlnaMessage = "Recherche impossible : ${error.message ?: "erreur réseau"}"
            } finally {
                dlnaScanning = false
            }
        }
    }

    DisposableEffect(controller) {
        if (controller == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onTracksChanged(tracks: Tracks) {
                    tracksVersion++
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    tracksVersion++
                }
            }
            controller.addListener(listener)
            tracksVersion++
            onDispose { controller.removeListener(listener) }
        }
    }

    val options = remember(tracksVersion, controller) {
        if (controller != null) readQualityOptions(controller) else emptyList()
    }
    val audioOptions = remember(tracksVersion, controller) {
        if (controller != null) readTrackOptions(controller, C.TRACK_TYPE_AUDIO) else emptyList()
    }
    val subtitleOptions = remember(tracksVersion, controller) {
        if (controller != null) readTrackOptions(controller, C.TRACK_TYPE_TEXT) else emptyList()
    }
    androidx.compose.runtime.LaunchedEffect(tracksVersion, controller, options) {
        val player = controller ?: return@LaunchedEffect
        val preferred = qualityPrefs.getInt("preferred_video_height", 0)
        val option = options.firstOrNull { it.height == preferred }
        if (preferred > 0 && option != null) {
            applyQuality(player, option)
            selectedHeight = option.height
        } else {
            selectedHeight = null
            applyQuality(player, null)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black, RoundedCornerShape(12.dp))
                .playerGestures(context)
        ) {
            if (!fullscreen) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = controller
                            useController = true
                            this.keepScreenOn = keepScreenOn
                            setMediaRouteButtonViewProvider(MediaRouteButtonViewProvider())
                        }
                    },
                    update = {
                        it.player = controller
                        it.keepScreenOn = keepScreenOn
                    }
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { showQuality = true },
                enabled = controller != null && options.isNotEmpty()
            ) {
                Text(
                    if (options.isEmpty()) {
                        "Qualité : non proposée"
                    } else {
                        "Qualité : " + (selectedHeight?.let { "${it}p" } ?: "Auto")
                    }
                )
            }
            OutlinedButton(onClick = { showAudio = true }, enabled = audioOptions.isNotEmpty()) { Text("Audio") }
            OutlinedButton(onClick = { showSubtitles = true }, enabled = subtitleOptions.isNotEmpty()) { Text("Sous-titres") }
            OutlinedButton(onClick = { showEnhancement = true }) { Text("Image : " + if (enhancementMode == VideoEnhancementMode.ENHANCED) "GPU" else "Standard") }
            OutlinedButton(
                onClick = { discoverDlnaDevices() },
                enabled = controller?.currentMediaItem?.localConfiguration?.uri != null
            ) { Text("DLNA / Smart TV") }
            OutlinedButton(
                onClick = { fullscreen = true },
                enabled = controller != null
            ) {
                Text("Plein écran")
            }
        }
    }

    if (showDlnaPicker) {
        AlertDialog(
            onDismissRequest = { if (!dlnaScanning) showDlnaPicker = false },
            title = { Text("Téléviseurs et appareils DLNA") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (dlnaScanning) Text("Recherche des appareils sur le réseau local…")
                    dlnaMessage?.let { Text(it) }
                    if (dlnaConnected) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = {
                                coroutineScope.launch {
                                    dlnaMessage = if (DLNACast.pause()) "Lecture mise en pause sur le téléviseur." else "Pause non prise en charge."
                                }
                            }) { Text("Pause") }
                            TextButton(onClick = {
                                coroutineScope.launch {
                                    dlnaMessage = if (DLNACast.play()) "Lecture reprise sur le téléviseur." else "Reprise impossible."
                                }
                            }) { Text("Lire") }
                            TextButton(onClick = {
                                coroutineScope.launch {
                                    val stopped = DLNACast.stop()
                                    dlnaConnected = false
                                    dlnaMessage = if (stopped) "Diffusion arrêtée." else "Arrêt non confirmé par le téléviseur."
                                }
                            }) { Text("Arrêter") }
                        }
                    }
                    dlnaDevices.forEach { device ->
                        TextButton(
                            onClick = {
                                val mediaItem = controller?.currentMediaItem
                                val mediaUrl = mediaItem?.localConfiguration?.uri?.toString()
                                if (mediaItem == null || mediaUrl.isNullOrBlank()) {
                                    dlnaMessage = "Aucun flux direct disponible pour la diffusion."
                                } else {
                                    coroutineScope.launch {
                                        dlnaMessage = "Connexion à ${device.name}…"
                                        try {
                                            val mime = mediaItem.localConfiguration?.mimeType
                                            val sent = DLNACast.castToDevice(
                                                device = device,
                                                url = mediaUrl,
                                                title = mediaItem.mediaMetadata.title?.toString() ?: "APTV Ultimate",
                                                options = CastOptions(mimeType = mime)
                                            )
                                            dlnaMessage = if (sent) {
                                                dlnaConnected = true
                                                controller?.pause()
                                                "Lecture envoyée à " + device.name + "."
                                            } else {
                                                "Le téléviseur a refusé ce format ou cette adresse."
                                            }
                                        } catch (error: Exception) {
                                            dlnaMessage = "Échec DLNA : ${error.message ?: "erreur inconnue"}"
                                        }
                                    }
                                }
                            },
                            enabled = !dlnaScanning
                        ) {
                            Text("${device.name}  ·  ${device.address}")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { discoverDlnaDevices() }, enabled = !dlnaScanning) {
                    Text("Rechercher")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDlnaPicker = false }, enabled = !dlnaScanning) {
                    Text("Fermer")
                }
            }
        )
    }

    if (fullscreen) {
        FullscreenPlayer(
            controller = controller,
            onQuality = { showQuality = true },
            onAudio = { showAudio = true },
            onSubtitles = { showSubtitles = true },
            onEnhancement = { showEnhancement = true },
            qualityAvailable = options.isNotEmpty(),
            audioAvailable = audioOptions.isNotEmpty(),
            subtitlesAvailable = subtitleOptions.isNotEmpty(),
            onClose = { fullscreen = false }
        )
    }

    if (showQuality) {
        QualityDialog(
            options = options,
            selectedHeight = selectedHeight,
            onSelect = { option ->
                if (controller != null) applyQuality(controller, option)
                selectedHeight = option?.height
                qualityPrefs.edit().putInt("preferred_video_height", option?.height ?: 0).apply()
                showQuality = false
            },
            onDismiss = { showQuality = false }
        )
    }

    if (showEnhancement) {
        VideoModeDialog(
            selected = enhancementMode,
            enhancedAvailable = deviceProfile.supportsGpuEffects,
            onSelect = { mode ->
                val current = SettingsRepository.load(context)
                val next = current.copy(videoEnhancementMode = mode)
                SettingsRepository.save(context, next)
                val applied = VideoEnhancementEngine.apply(context, mode)
                enhancementMode = if (mode == VideoEnhancementMode.ENHANCED && !applied) VideoEnhancementMode.STANDARD else mode
                if (enhancementMode != mode) {
                    SettingsRepository.save(context, next.copy(videoEnhancementMode = enhancementMode))
                }
                showEnhancement = false
            },
            onDismiss = { showEnhancement = false }
        )
    }

    if (showAudio) {
        TrackDialog("Piste audio", audioOptions, "Automatique", null,
            onSelect = { option -> controller?.let { applyTrack(it, C.TRACK_TYPE_AUDIO, option) }; showAudio = false },
            onDisable = null, onDismiss = { showAudio = false })
    }
    if (showSubtitles) {
        TrackDialog("Sous-titres", subtitleOptions, "Automatique", "Désactivés",
            onSelect = { option -> controller?.let { applyTrack(it, C.TRACK_TYPE_TEXT, option) }; showSubtitles = false },
            onDisable = { controller?.let { applyTrack(it, C.TRACK_TYPE_TEXT, null, true) }; showSubtitles = false },
            onDismiss = { showSubtitles = false })
    }
}

@Composable
private fun FullscreenPlayer(
    controller: MediaController?,
    onQuality: () -> Unit,
    onAudio: () -> Unit,
    onSubtitles: () -> Unit,
    onEnhancement: () -> Unit,
    qualityAvailable: Boolean,
    audioAvailable: Boolean,
    subtitlesAvailable: Boolean,
    onClose: () -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window
            if (window != null) {
                val insets = WindowCompat.getInsetsController(window, view)
                insets.hide(WindowInsetsCompat.Type.systemBars())
                insets.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }

        var controlsVisible by remember { mutableStateOf(true) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .playerGestures(LocalContext.current)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = controller
                        useController = true
                        keepScreenOn = true
                        setMediaRouteButtonViewProvider(MediaRouteButtonViewProvider())
                        controllerShowTimeoutMs = 4000
                        isFocusable = true
                        isFocusableInTouchMode = true
                        setControllerVisibilityListener(
                            PlayerView.ControllerVisibilityListener { visibility ->
                                controlsVisible = visibility == View.VISIBLE
                            }
                        )
                        post { requestFocus() }
                    }
                },
                update = { it.player = controller }
            )

            if (controlsVisible) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (qualityAvailable) OutlinedButton(onClick = onQuality) { Text("Qualité") }
                    if (audioAvailable) OutlinedButton(onClick = onAudio) { Text("Audio") }
                    if (subtitlesAvailable) OutlinedButton(onClick = onSubtitles) { Text("Sous-titres") }
                    OutlinedButton(onClick = onEnhancement) { Text("Image") }
                    OutlinedButton(onClick = onClose) { Text("Fermer") }
                }
            }
        }
    }
}


@Composable
private fun VideoModeDialog(
    selected: VideoEnhancementMode,
    enhancedAvailable: Boolean,
    onSelect: (VideoEnhancementMode) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = AptvColors.Card) {
            Column(Modifier.padding(18.dp).widthIn(min = 280.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Amélioration vidéo", color = AptvColors.TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                QualityRow("Standard · consommation minimale", selected == VideoEnhancementMode.STANDARD) { onSelect(VideoEnhancementMode.STANDARD) }
                QualityRow("Amélioré · filtres GPU", selected == VideoEnhancementMode.ENHANCED) { if (enhancedAvailable) onSelect(VideoEnhancementMode.ENHANCED) }
                Text(if (enhancedAvailable) "Filtres GPU légers disponibles sur cet appareil." else "Filtres GPU indisponibles sur cet appareil.", color = AptvColors.TextMuted, fontSize = 11.sp)
                Text("IA · bientôt", color = AptvColors.TextMuted, fontWeight = FontWeight.SemiBold)
                Text("Le modèle neuronal temps réel n’est pas encore intégré. Ce mode reste volontairement désactivé.", color = AptvColors.TextMuted, fontSize = 11.sp)
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Fermer") }
            }
        }
    }
}

@Composable
private fun TrackDialog(
    title: String,
    options: List<MediaTrackOption>,
    automaticLabel: String,
    disabledLabel: String?,
    onSelect: (MediaTrackOption?) -> Unit,
    onDisable: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = AptvColors.Card) {
            Column(Modifier.padding(18.dp).widthIn(min = 270.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, color = AptvColors.TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                QualityRow(automaticLabel, false) { onSelect(null) }
                if (disabledLabel != null && onDisable != null) QualityRow(disabledLabel, false, onDisable)
                options.forEach { option -> QualityRow(option.label, false) { onSelect(option) } }
            }
        }
    }
}
@Composable
private fun QualityDialog(
    options: List<QualityOption>,
    selectedHeight: Int?,
    onSelect: (QualityOption?) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = AptvColors.Card
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .widthIn(min = 260.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Qualité vidéo",
                    color = AptvColors.TextMain,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                QualityRow(
                    label = "Automatique (recommandé)",
                    selected = selectedHeight == null
                ) { onSelect(null) }
                options.forEach { option ->
                    QualityRow(
                        label = option.label,
                        selected = selectedHeight == option.height
                    ) { onSelect(option) }
                }
            }
        }
    }
}

@Composable
private fun QualityRow(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                when {
                    selected -> AptvColors.Blue
                    focused -> AptvColors.CardHigh
                    else -> Color.Transparent
                }
            )
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) AptvColors.Turquoise else Color.Transparent,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Text(
            text = (if (selected) "✓  " else "     ") + label,
            color = AptvColors.TextMain,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
