package com.aptv.app.ui

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.session.MediaController
import androidx.media3.ui.PlayerView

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

    DisposableEffect(controller) {
        if (controller == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onTracksChanged(tracks: Tracks) {
                    tracksVersion++
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    selectedHeight = null
                    applyQuality(controller, null)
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

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black, RoundedCornerShape(12.dp))
        ) {
            if (!fullscreen) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = controller
                            useController = true
                            this.keepScreenOn = keepScreenOn
                        }
                    },
                    update = {
                        it.player = controller
                        it.keepScreenOn = keepScreenOn
                    }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            OutlinedButton(
                onClick = { fullscreen = true },
                enabled = controller != null
            ) {
                Text("Plein écran")
            }
        }
    }

    if (fullscreen) {
        FullscreenPlayer(
            controller = controller,
            onQuality = { showQuality = true },
            qualityAvailable = options.isNotEmpty(),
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
                showQuality = false
            },
            onDismiss = { showQuality = false }
        )
    }
}

@Composable
private fun FullscreenPlayer(
    controller: MediaController?,
    onQuality: () -> Unit,
    qualityAvailable: Boolean,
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
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = controller
                        useController = true
                        keepScreenOn = true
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
                    if (qualityAvailable) {
                        OutlinedButton(onClick = onQuality) { Text("Qualité") }
                    }
                    OutlinedButton(onClick = onClose) { Text("Fermer") }
                }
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
