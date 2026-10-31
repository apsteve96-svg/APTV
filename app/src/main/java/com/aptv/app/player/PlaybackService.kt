package com.aptv.app.player

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.aptv.app.settings.PlaybackProfile
import com.aptv.app.settings.SettingsRepository

class PlaybackService : MediaSessionService() {

    private lateinit var exoPlayer: ExoPlayer
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val profile = SettingsRepository.load(this).profile

        val buffers = when (profile) {
            PlaybackProfile.STABLE -> Triple(20_000, 60_000, 2_500)
            PlaybackProfile.DIRECT -> Triple(5_000, 15_000, 1_000)
            PlaybackProfile.ECONOMY -> Triple(30_000, 90_000, 5_000)
        }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                buffers.first,
                buffers.second,
                buffers.third,
                5_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        exoPlayer = ExoPlayer.Builder(this)
            .setLoadControl(loadControl)
            .build()

        exoPlayer.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )

        mediaSession = MediaSession.Builder(this, exoPlayer)
            .build()
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo
    ): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        if (!exoPlayer.isPlaying) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null

        if (::exoPlayer.isInitialized) {
            exoPlayer.release()
        }

        super.onDestroy()
    }
}
