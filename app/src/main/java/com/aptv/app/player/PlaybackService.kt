package com.aptv.app.player

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.cast.CastPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.aptv.app.settings.PlaybackProfile
import com.aptv.app.settings.SettingsRepository
import androidx.media3.common.Player

@kotlin.OptIn(androidx.media3.common.util.UnstableApi::class, androidx.media3.common.util.ExperimentalApi::class)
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
        // Keep ExoPlayer as the local decoder; CastPlayer only routes playback
        // when the user explicitly selects a Chromecast target.
        val routedPlayer = CastPlayer.Builder(this).setLocalPlayer(exoPlayer).build()
        castPlayer = routedPlayer
        mediaSession = MediaSession.Builder(this, routedPlayer).build()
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
        castPlayer = null

        if (::exoPlayer.isInitialized) {
            exoPlayer.release()
        }

        super.onDestroy()
    }
}
