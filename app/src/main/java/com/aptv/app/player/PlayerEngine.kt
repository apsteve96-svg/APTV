package com.aptv.app.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.aptv.app.settings.PlaybackProfile

data class PlayerStatus(
    val state: String = "IDLE",
    val isPlaying: Boolean = false,
    val position: Long = 0L,
    val duration: Long = 0L,
    val bufferedPosition: Long = 0L,
    val error: String? = null
)

class PlayerEngine(
    context: Context,
    profile: PlaybackProfile = PlaybackProfile.STABLE,
    private val onStatusChanged: (PlayerStatus) -> Unit = {}
) {
    private val appContext = context.applicationContext

    private val loadControl = createLoadControl(profile)

    val player: ExoPlayer = ExoPlayer.Builder(appContext)
        .setLoadControl(loadControl)
        .build()

    private var lastError: String? = null

    private val listener = object : Player.Listener {

        override fun onPlaybackStateChanged(playbackState: Int) {
            publishStatus()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            publishStatus()
        }

        override fun onPlayerError(error: PlaybackException) {
            lastError = "${error.errorCodeName}: ${error.message ?: "Erreur inconnue"}"
            publishStatus()
        }

        override fun onMediaItemTransition(
            mediaItem: MediaItem?,
            reason: Int
        ) {
            lastError = null
            publishStatus()
        }
    }

    init {
        player.addListener(listener)
    }

    private fun createLoadControl(
        profile: PlaybackProfile
    ): DefaultLoadControl {
        val values = when (profile) {
            PlaybackProfile.STABLE -> Triple(
                20_000,
                60_000,
                2_500
            )

            PlaybackProfile.DIRECT -> Triple(
                5_000,
                15_000,
                1_000
            )

            PlaybackProfile.ECONOMY -> Triple(
                30_000,
                90_000,
                5_000
            )
        }

        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                values.first,
                values.second,
                values.third,
                5_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
    }

    fun load(url: String, autoplay: Boolean = true) {
        val cleanUrl = url.trim()

        if (
            !cleanUrl.startsWith("https://") &&
            !cleanUrl.startsWith("http://")
        ) {
            lastError = "Adresse vidéo HTTP ou HTTPS invalide."
            publishStatus()
            return
        }

        val path = Uri.parse(cleanUrl).path
            ?.lowercase()
            .orEmpty()

        val mimeType = when {
            path.endsWith(".m3u8") -> "application/x-mpegURL"
            path.endsWith(".mpd") -> "application/dash+xml"
            else -> null
        }

        val mediaItem = MediaItem.Builder()
            .setUri(cleanUrl)
            .apply {
                if (mimeType != null) setMimeType(mimeType)
            }
            .build()

        try {
            lastError = null
            player.setMediaItem(mediaItem)
            player.prepare()
            player.playWhenReady = autoplay
            publishStatus()
        } catch (error: Exception) {
            lastError = error.localizedMessage ?: "Erreur de chargement."
            publishStatus()
        }
    }

    fun play() {
        player.play()
    }

    fun pause() {
        player.pause()
    }

    fun stop() {
        player.stop()
        publishStatus()
    }

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun setSpeed(speed: Float) {
        if (speed in 0.25f..3.0f) {
            player.playbackParameters = PlaybackParameters(speed)
        }
    }

    fun setVolume(volume: Float) {
        player.volume = volume.coerceIn(0f, 1f)
    }

    fun setRepeat(enabled: Boolean) {
        player.repeatMode = if (enabled) {
            Player.REPEAT_MODE_ONE
        } else {
            Player.REPEAT_MODE_OFF
        }
    }

    fun currentStatus(): PlayerStatus {
        val state = when (player.playbackState) {
            Player.STATE_IDLE -> "IDLE"
            Player.STATE_BUFFERING -> "BUFFERING"
            Player.STATE_READY -> "READY"
            Player.STATE_ENDED -> "ENDED"
            else -> "UNKNOWN"
        }

        return PlayerStatus(
            state = state,
            isPlaying = player.isPlaying,
            position = player.currentPosition.coerceAtLeast(0L),
            duration = if (player.duration == C.TIME_UNSET) {
                0L
            } else {
                player.duration.coerceAtLeast(0L)
            },
            bufferedPosition = player.bufferedPosition.coerceAtLeast(0L),
            error = lastError
        )
    }

    private fun publishStatus() {
        onStatusChanged(currentStatus())
    }

    fun release() {
        player.removeListener(listener)
        player.release()
    }
}
