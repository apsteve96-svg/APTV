package com.aptv.app.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.media3.common.Player

object DiagnosticsExport {

    private var loadStartedAt = 0L
    private var readyAt = 0L

    fun markLoad() {
        loadStartedAt = SystemClock.elapsedRealtime()
        readyAt = 0L
    }

    fun markReady() {
        if (loadStartedAt > 0L && readyAt == 0L) {
            readyAt = SystemClock.elapsedRealtime()
        }
    }

    private fun startupMs(): Long? =
        if (readyAt > 0L && loadStartedAt > 0L) readyAt - loadStartedAt else null

    private fun maskUrl(url: String): String {
        return try {
            val uri = Uri.parse(url)
            val base = (uri.scheme ?: "?") + "://" + (uri.host ?: "?") + (uri.path ?: "")
            if (uri.query.isNullOrEmpty()) base else "$base ?[parametres masques]"
        } catch (_: Exception) {
            "[adresse illisible]"
        }
    }

    fun build(
        player: Player?,
        d: StreamDiagnostics,
        error: String?,
        profile: String
    ): String {
        val url = player?.currentMediaItem?.mediaId.orEmpty()
        val errorName = player?.playerError?.errorCodeName
        val startup = startupMs()?.let { "$it ms" } ?: "non mesure"

        return buildString {
            appendLine("APTV - diagnostic")
            appendLine("Flux : " + if (url.startsWith("http")) maskUrl(url) else "aucun")
            appendLine("Etat : " + d.playbackState)
            appendLine("Resolution : " + d.resolution)
            appendLine("Debit video : " + d.bitrate)
            appendLine("Codec video : " + d.videoCodec)
            appendLine("Codec audio : " + d.audioCodec)
            appendLine("Tampon : " + d.bufferPercent + " %")
            appendLine("Position : " + d.positionSeconds + " s / " + d.durationSeconds + " s")
            appendLine("Profil : $profile")
            appendLine("Demarrage mesure : $startup")
            if (errorName != null || error != null) {
                appendLine("Erreur : " + (errorName ?: "") + " " + (error ?: ""))
            }
            appendLine("Appareil : " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE)
        }
    }

    fun copy(context: Context, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("APTV", text))
        Toast.makeText(context, "Diagnostic copié", Toast.LENGTH_SHORT).show()
    }
}
