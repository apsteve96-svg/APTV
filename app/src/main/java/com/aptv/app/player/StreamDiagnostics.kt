package com.aptv.app.player

import androidx.media3.common.Format
import androidx.media3.common.Player

data class StreamDiagnostics(
    val resolution: String = "Inconnue",
    val bitrate: String = "Inconnu",
    val videoCodec: String = "Inconnu",
    val audioCodec: String = "Inconnu",
    val playbackState: String = "Inactif",
    val bufferPercent: Int = 0,
    val durationSeconds: Long = 0L,
    val positionSeconds: Long = 0L
)

object StreamDiagnosticsReader {

    fun read(player: Player): StreamDiagnostics {
        val videoFormat = player.videoFormat
        val audioFormat = player.audioFormat

        return StreamDiagnostics(
            resolution = videoFormat?.let {
                if (it.width > 0 && it.height > 0) {
                    "${it.width} × ${it.height}"
                } else {
                    "Inconnue"
                }
            } ?: "Inconnue",

            bitrate = videoFormat?.bitrate
                ?.takeIf { it > 0 }
                ?.let { "${it / 1000} kb/s" }
                ?: "Inconnu",

            videoCodec = codecName(videoFormat),
            audioCodec = codecName(audioFormat),

            playbackState = when (player.playbackState) {
                Player.STATE_IDLE -> "Inactif"
                Player.STATE_BUFFERING -> "Mise en mémoire tampon"
                Player.STATE_READY -> "Prêt"
                Player.STATE_ENDED -> "Terminé"
                else -> "Inconnu"
            },

            bufferPercent = player.bufferedPercentage.coerceIn(0, 100),

            durationSeconds = (player.duration
                .takeIf { it > 0 } ?: 0L) / 1000L,

            positionSeconds = player.currentPosition
                .coerceAtLeast(0L) / 1000L
        )
    }

    private fun codecName(format: Format?): String {
        val mime = format?.sampleMimeType ?: return "Inconnu"

        return when {
            mime.contains("avc") -> "H.264 / AVC"
            mime.contains("hevc") -> "H.265 / HEVC"
            mime.contains("av01") -> "AV1"
            mime.contains("vp9") -> "VP9"
            mime.contains("vp8") -> "VP8"
            mime.contains("mp4a") -> "AAC"
            mime.contains("ac3") -> "Dolby Digital"
            mime.contains("eac3") -> "Dolby Digital Plus"
            mime.contains("opus") -> "Opus"
            mime.contains("vorbis") -> "Vorbis"
            else -> mime
        }
    }
}
