package com.aptv.app.browser

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import java.util.Locale

data class DetectedVideo(
    val url: String,
    val title: String,
    val format: String
)

class VideoDetectionBridge(
    private val callback: (DetectedVideo) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val detected = mutableSetOf<String>()

    @JavascriptInterface
    fun onVideoFound(url: String, title: String, mimeType: String) {
        inspect(url, title, mimeType)
    }

    fun inspect(
        url: String?,
        title: String = "",
        mimeType: String = ""
    ) {
        if (url.isNullOrBlank()) return

        val cleanUrl = url.trim()

        if (
            !cleanUrl.startsWith("https://") &&
            !cleanUrl.startsWith("http://")
        ) return

        val lower = cleanUrl.lowercase(Locale.ROOT)
        val mime = mimeType.lowercase(Locale.ROOT)

        val format = when {
            lower.substringBefore("?").endsWith(".m3u8") ||
                mime.contains("mpegurl") -> "HLS"

            lower.substringBefore("?").endsWith(".mpd") ||
                mime.contains("dash+xml") -> "DASH"

            lower.substringBefore("?").endsWith(".mp4") ||
                mime.contains("video/mp4") -> "MP4"

            lower.substringBefore("?").endsWith(".webm") ||
                mime.contains("video/webm") -> "WEBM"

            lower.substringBefore("?").endsWith(".m4v") -> "M4V"

            lower.substringBefore("?").endsWith(".mov") -> "MOV"

            else -> return
        }

        synchronized(detected) {
            if (
            lower.contains("doubleclick") ||
            lower.contains("googlesyndication") ||
            lower.contains("adservice") ||
            lower.contains("/ads/")
        ) return

        if (!detected.add(dedupeKey(cleanUrl))) return
        }

        val candidate = DetectedVideo(
            url = cleanUrl,
            title = title.ifBlank { "Vidéo détectée" },
            format = format
        )

        mainHandler.post {
            callback(candidate)
        }
    }

    private val volatileParams = setOf(
        "token", "expires", "expire", "exp", "e", "st", "sig", "signature",
        "hash", "hdnea", "hdntl", "policy", "key-pair-id", "t", "ts",
        "timestamp", "_", "cb"
    )

    private fun dedupeKey(url: String): String {
        val q = url.indexOf('?')
        if (q < 0) return url
        val base = url.substring(0, q)
        val kept = url.substring(q + 1).split('&').filter { part ->
            val name = part.substringBefore('=').lowercase(Locale.ROOT)
            name.isNotEmpty() && name !in volatileParams && !name.startsWith("x-amz-")
        }
        return if (kept.isEmpty()) base else base + "?" + kept.joinToString("&")
    }

    fun clearDetected() {
        synchronized(detected) {
            detected.clear()
        }
    }
}
