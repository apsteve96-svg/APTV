package com.aptv.app.player

import android.content.Intent
import android.os.Handler
import android.os.Looper
import java.io.IOException
import android.content.SharedPreferences
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.cast.CastPlayer
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.aptv.app.settings.PlaybackProfile
import com.aptv.app.settings.SettingsRepository

@kotlin.OptIn(androidx.media3.common.util.UnstableApi::class, androidx.media3.common.util.ExperimentalApi::class)
class PlaybackService : MediaSessionService() {

    private var exoPlayer: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var castPlayer: CastPlayer? = null
    private var currentProfile: PlaybackProfile? = null

    private val prefsListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "profile") applyProfileIfChanged()
        }

    @kotlin.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun buildPlayer(profile: PlaybackProfile): ExoPlayer {
        val player = ExoPlayer.Builder(this)
            .setLoadControl(BufferProfiles.createLoadControl(profile, this))
            .setMediaSourceFactory(StreamContext.mediaSourceFactory(this))
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()

        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )

        VideoEnhancementEngine.attach(this, player)

        // Retry transient network failures with bounded backoff; never loop on
        // unsupported formats, HTTP errors unrelated to connectivity, or decoder failures.
        var retryCount = 0
        val retryHandler = Handler(Looper.getMainLooper())
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) retryCount = 0
            }

            override fun onPlayerError(error: PlaybackException) {
                DiagnosticsExport.recordThrowable(this@PlaybackService, "Media3 onPlayerError: ${error.errorCodeName}", error)
                val networkFailure = generateSequence(error as Throwable?) { it.cause }
                    .any { it is IOException }
                if (!SettingsRepository.load(this@PlaybackService).automaticReconnect ||
                    !networkFailure || retryCount >= 3) return

                retryCount += 1
                val attempt = retryCount
                val resumePosition = player.currentPosition.coerceAtLeast(0L)
                val resumePlayback = player.playWhenReady
                val delayMs = when (attempt) {
                    1 -> 1_500L
                    2 -> 3_500L
                    else -> 7_000L
                }

                retryHandler.postDelayed({
                    if (exoPlayer === player && player.playbackState == Player.STATE_IDLE) {
                        player.seekTo(resumePosition)
                        player.prepare()
                        player.playWhenReady = resumePlayback
                    }
                }, delayMs)
            }
        })
        return player
    }

    override fun onCreate() {
        super.onCreate()

        val profile = SettingsRepository.load(this).profile
        val player = buildPlayer(profile)
        exoPlayer = player
        currentProfile = profile
        val routedPlayer = CastPlayer.Builder(this).setLocalPlayer(player).build()
        castPlayer = routedPlayer
        mediaSession = MediaSession.Builder(this, routedPlayer).build()

        getSharedPreferences("aptv_settings", MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(prefsListener)
    }

    private fun applyProfileIfChanged() {
        val newProfile = SettingsRepository.load(this).profile
        if (newProfile == currentProfile) return
        val old = exoPlayer ?: return

        val item = old.currentMediaItem
        val position = old.currentPosition.coerceAtLeast(0L)
        val wasPlaying = old.playWhenReady

        val newPlayer = buildPlayer(newProfile)
        if (item != null) {
            newPlayer.setMediaItem(item, position)
            newPlayer.prepare()
            newPlayer.playWhenReady = wasPlaying
        }

        val newRoutedPlayer = CastPlayer.Builder(this).setLocalPlayer(newPlayer).build()
        mediaSession?.player = newRoutedPlayer
        castPlayer = newRoutedPlayer
        exoPlayer = newPlayer
        currentProfile = newProfile
        old.release()
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo
    ): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (exoPlayer?.isPlaying != true) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        getSharedPreferences("aptv_settings", MODE_PRIVATE)
            .unregisterOnSharedPreferenceChangeListener(prefsListener)

        mediaSession?.release()
        mediaSession = null
        castPlayer = null

        exoPlayer?.let { player ->
            VideoEnhancementEngine.detach(player)
            player.release()
        }
        exoPlayer = null

        super.onDestroy()
    }
}
