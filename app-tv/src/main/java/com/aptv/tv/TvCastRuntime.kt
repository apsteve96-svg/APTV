package com.aptv.tv

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.support.v4.media.MediaMetadataCompat
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/**
 * Bridges Cast Connect load requests to the existing APTV TV player.
 * The UI and player implementation remain owned by MainActivity/VideoScreen.
 */
object TvCastRuntime {
    @Volatile var isInitialized: Boolean = false
        private set

    fun initialize(context: android.content.Context) {
        isInitialized = runCatching {
            com.google.android.gms.cast.tv.CastReceiverContext.initInstance(context.applicationContext)
            true
        }.getOrDefault(false)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var currentPlayer: ExoPlayer? = null
    private var pendingLoad: Uri? = null

    @Volatile var onLoadRequested: ((Uri) -> Unit)? = null
        set(value) {
            field = value
            if (value != null) {
                val pending = pendingLoad
                pendingLoad = null
                if (pending != null) mainHandler.post { value(pending) }
            }
        }

    fun attachPlayer(player: ExoPlayer) {
        currentPlayer = player
        player.addListener(playerListener)
        publishState(player)
    }

    fun detachPlayer(player: ExoPlayer) {
        if (currentPlayer === player) {
            player.removeListener(playerListener)
            currentPlayer = null
        }
    }

    fun requestLoad(uri: Uri) {
        mainHandler.post {
            val callback = onLoadRequested
            if (callback != null) callback(uri) else pendingLoad = uri
        }
    }

    fun play() { currentPlayer?.play() }
    fun pause() { currentPlayer?.pause() }
    fun seekTo(positionMs: Long) { currentPlayer?.seekTo(positionMs) }

    fun bindSession(session: MediaSessionCompat) {
        session.setCallback(object : MediaSessionCompat.Callback() {
            override fun onPlay() = play()
            override fun onPause() = pause()
            override fun onSeekTo(pos: Long) = seekTo(pos)
            override fun onStop() {
                currentPlayer?.stop()
            }
        })
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            currentPlayer?.let(::publishState)
        }
        override fun onPlaybackStateChanged(playbackState: Int) {
            currentPlayer?.let(::publishState)
        }
        override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) {
            currentPlayer?.let(::publishState)
        }
    }

    private fun publishState(player: ExoPlayer) {
        // MediaSessionCompat is updated by the owning Activity through the active session.
        activeSession?.let { session ->
            val title = player.mediaMetadata.title?.toString() ?: "APTV"
            session.setMetadata(
                MediaMetadataCompat.Builder()
                    .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                    .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, player.duration.coerceAtLeast(0L))
                    .build()
            )
            val state = when {
                player.playbackState == Player.STATE_BUFFERING -> PlaybackStateCompat.STATE_BUFFERING
                player.playbackState == Player.STATE_ENDED -> PlaybackStateCompat.STATE_STOPPED
                player.isPlaying -> PlaybackStateCompat.STATE_PLAYING
                else -> PlaybackStateCompat.STATE_PAUSED
            }
            session.setPlaybackState(
                PlaybackStateCompat.Builder()
                    .setActions(
                        PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or
                            PlaybackStateCompat.ACTION_SEEK_TO or PlaybackStateCompat.ACTION_STOP
                    )
                    .setState(state, player.currentPosition, player.playbackParameters.speed)
                    .build()
            )
        }
    }

    @Volatile var activeSession: MediaSessionCompat? = null
        private set

    fun setSession(session: MediaSessionCompat?) {
        activeSession = session
        currentPlayer?.let(::publishState)
    }
}
