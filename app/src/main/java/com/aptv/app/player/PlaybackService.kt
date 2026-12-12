package com.aptv.app.player

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.cast.CastPlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.aptv.app.settings.PlaybackProfile
import com.aptv.app.settings.SettingsRepository
import androidx.media3.common.Player

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private lateinit var exoPlayer: ExoPlayer
    private var castPlayer: CastPlayer? = null
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val profile = SettingsRepository.load(this).profile

        val loadControl = BufferProfiles.createLoadControl(profile)

        // Some HLS sources use video codecs that the first hardware decoder
        // cannot initialize. Allow Media3 to try the next compatible decoder
        // instead of leaving audio playing with a black video surface.
        val renderersFactory = DefaultRenderersFactory(this)
            .setEnableDecoderFallback(true)

        exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setLoadControl(loadControl)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()

        exoPlayer.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )

        exoPlayer.addListener(object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                DiagnosticsExport.recordThrowable(this@PlaybackService, "Media3 onPlayerError: ${error.errorCodeName}", error)
            }
        })
        // Keep local playback as the safe fallback when Cast services are unavailable.
        val sessionPlayer: Player = if (com.aptv.app.CastRuntime.isInitialized) {
            runCatching {
                CastPlayer.Builder(this)
                    .setLocalPlayer(exoPlayer)
                    .build()
                    .also { castPlayer = it }
            }.onFailure {
                DiagnosticsExport.recordThrowable(this, "Initialisation CastPlayer", it)
            }.getOrDefault(exoPlayer)
        } else {
            exoPlayer
        }
        mediaSession = MediaSession.Builder(this, sessionPlayer).build()
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo
    ): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        if (!exoPlayer.isPlaying && castPlayer?.isPlaying != true) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null

        if (castPlayer != null) {
            castPlayer?.release()
            castPlayer = null
        } else if (::exoPlayer.isInitialized) {
            exoPlayer.release()
        }

        super.onDestroy()
    }
}
