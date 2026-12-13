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
    private const val PREFS = "aptv_crash_diagnostics"
    private const val LAST_ERROR = "last_error"
    private const val LAST_CRASH = "last_crash"
    private const val LAST_CAST_EVENT = "last_cast_event"
    @Volatile private var appContext: Context? = null
    private var loadStartedAt = 0L
    private var readyAt = 0L

    fun initialize(context: Context) { appContext = context.applicationContext; GitHubDiagnosticsReporter.uploadPending(context) }

    fun markLoad() { loadStartedAt = SystemClock.elapsedRealtime(); readyAt = 0L }
    fun markReady() {
        if (loadStartedAt > 0L && readyAt == 0L) readyAt = SystemClock.elapsedRealtime()
    }

    fun recordCastEvent(context: Context, event: String) {
        initialize(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(LAST_CAST_EVENT, "${System.currentTimeMillis()}: $event".take(2000)).commit()
    }

    fun recordThrowable(context: Context, source: String, throwable: Throwable) {
        initialize(context)
        val trace = buildString {
            appendLine("Source: $source")
            appendLine("Type: ${throwable.javaClass.name}")
            appendLine("Message: ${throwable.message}")
            throwable.stackTrace.take(35).forEach { appendLine(" at $it") }
            var cause = throwable.cause
            var depth = 0
            while (cause != null && depth < 4) {
                appendLine("Caused by: ${cause.javaClass.name}: ${cause.message}")
                cause.stackTrace.take(15).forEach { appendLine(" at $it") }
                cause = cause.cause
                depth++
            }
        }.take(12000)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(LAST_ERROR, trace).commit()
        GitHubDiagnosticsReporter.uploadPending(context)
    }

    fun recordFatal(context: Context, thread: Thread, throwable: Throwable) {
        initialize(context)
        val trace = buildString {
            appendLine("THREAD: ${thread.name}")
            appendLine("TYPE: ${throwable.javaClass.name}")
            appendLine("MESSAGE: ${throwable.message}")
            throwable.stackTrace.take(60).forEach { appendLine(" at $it") }
            var cause = throwable.cause
            var depth = 0
            while (cause != null && depth < 5) {
                appendLine("Caused by: ${cause.javaClass.name}: ${cause.message}")
                cause.stackTrace.take(20).forEach { appendLine(" at $it") }
                cause = cause.cause
                depth++
            }
        }.take(16000)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(LAST_CRASH, trace).commit()
    }

    private fun startupMs(): Long? = if (readyAt > 0L && loadStartedAt > 0L) readyAt - loadStartedAt else null

    private fun maskUrl(url: String): String = try {
        val uri = Uri.parse(url)
        val base = (uri.scheme ?: "?") + "://" + (uri.host ?: "?") + (uri.path ?: "")
        if (uri.query.isNullOrEmpty()) base else "$base ?[parametres masques]"
    } catch (_: Exception) { "[adresse illisible]" }

    fun build(player: Player?, d: StreamDiagnostics, error: String?, profile: String): String {
        val url = player?.currentMediaItem?.mediaId.orEmpty()
        val errorName = player?.playerError?.errorCodeName
        val startup = startupMs()?.let { "$it ms" } ?: "non mesure"
        val saved = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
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
            appendLine("Dernier evenement Cast : " + (saved?.getString(LAST_CAST_EVENT, null) ?: "Aucun evenement Cast capture."))
            appendLine("Demarrage mesure : $startup")
            if (errorName != null || error != null) appendLine("Erreur lecteur : ${errorName ?: ""} ${error ?: ""}")
            appendLine("Appareil : ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
            appendLine("\n--- DERNIER PLANTAGE FATAL ---")
            appendLine(saved?.getString(LAST_CRASH, null) ?: "Aucun plantage Java fatal capture.")
            appendLine("\n--- DERNIERE ERREUR DU LECTEUR ---")
            appendLine(saved?.getString(LAST_ERROR, null) ?: "Aucune erreur du lecteur enregistree.")
        }
    }

    fun copy(context: Context, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("APTV", text))
        Toast.makeText(context, "Diagnostic copié", Toast.LENGTH_SHORT).show()
    }
}
