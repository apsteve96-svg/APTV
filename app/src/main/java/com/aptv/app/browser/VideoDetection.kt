package com.aptv.app.browser

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONObject
import java.util.LinkedHashSet
import java.util.Locale

data class DetectedVideo(
    val url: String,
    val title: String,
    val format: String
)

/** Origin check for WebMessageListener: only the current top-level HTTP(S) document may send. */
internal fun isTrustedMainFrameMessage(
    pageUrl: String?,
    sourceOrigin: Uri?,
    isMainFrame: Boolean
): Boolean {
    if (!isMainFrame || pageUrl.isNullOrBlank() || sourceOrigin == null) return false
    val page = Uri.parse(pageUrl)
    fun origin(uri: Uri): String? {
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "http" && scheme != "https") return null
        val port = when {
            uri.port >= 0 -> uri.port
            scheme == "https" -> 443
            else -> 80
        }
        return "$scheme://$host:$port"
    }
    return origin(page) != null && origin(page) == origin(sourceOrigin)
}

class VideoDetectionBridge(
    private val callback: (DetectedVideo) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val detected = LinkedHashSet<String>()
    private val rateLock = Any()
    private var windowStartedAt = 0L
    private var acceptedInWindow = 0

    /** Called only by AndroidX WebMessageListener, never by a page-exposed JavaScript interface. */
    fun onWebMessage(
        pageUrl: String?,
        payload: String?,
        sourceOrigin: Uri?,
        isMainFrame: Boolean
    ) {
        if (!isTrustedMainFrameMessage(pageUrl, sourceOrigin, isMainFrame)) return
        val json = runCatching { JSONObject(payload.orEmpty()) }.getOrNull() ?: return
        if (json.optString("type") != "video") return
        inspect(
            json.optString("url"),
            json.optString("title"),
            json.optString("mimeType")
        )
    }

    /** Native network-resource inspection is kept for compatibility with sites using media requests. */
    fun inspect(
        url: String?,
        title: String = "",
        mimeType: String = ""
    ) {
        if (url.isNullOrBlank()) return
        val cleanUrl = url.trim()
        val parsed = runCatching { Uri.parse(cleanUrl) }.getOrNull() ?: return
        val scheme = parsed.scheme?.lowercase(Locale.ROOT)
        if (scheme != "https" && scheme != "http") return

        val lower = cleanUrl.lowercase(Locale.ROOT)
        val mime = mimeType.lowercase(Locale.ROOT)
        val format = when {
            lower.substringBefore("?").substringBefore("#").endsWith(".m3u8") || mime.contains("mpegurl") -> "HLS"
            lower.substringBefore("?").substringBefore("#").endsWith(".mpd") || mime.contains("dash+xml") -> "DASH"
            lower.substringBefore("?").substringBefore("#").endsWith(".mp4") || mime.contains("video/mp4") -> "MP4"
            lower.substringBefore("?").substringBefore("#").endsWith(".webm") || mime.contains("video/webm") -> "WEBM"
            lower.substringBefore("?").substringBefore("#").endsWith(".m4v") -> "M4V"
            lower.substringBefore("?").substringBefore("#").endsWith(".mov") -> "MOV"
            else -> return
        }

        if (lower.contains("doubleclick") || lower.contains("googlesyndication") ||
            lower.contains("adservice") || lower.contains("/ads/")) return

        val key = dedupeKey(cleanUrl)
        synchronized(detected) { if (key in detected) return }
        if (!allowRateLimitedMessage()) return
        synchronized(detected) {
            if (key in detected) return
            if (detected.size >= MAX_DETECTED) {
                val iterator = detected.iterator()
                repeat((MAX_DETECTED / 4).coerceAtLeast(1)) { if (iterator.hasNext()) { iterator.next(); iterator.remove() } }
            }
            detected.add(key)
        }

        val candidate = DetectedVideo(
            url = cleanUrl,
            title = title.take(160).ifBlank { "Vidéo détectée" },
            format = format
        )
        mainHandler.post { callback(candidate) }
    }

    private fun allowRateLimitedMessage(): Boolean = synchronized(rateLock) {
        val now = SystemClock.elapsedRealtime()
        if (now - windowStartedAt >= RATE_WINDOW_MS) {
            windowStartedAt = now
            acceptedInWindow = 0
        }
        if (acceptedInWindow >= MAX_PER_WINDOW) return@synchronized false
        acceptedInWindow++
        true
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
        synchronized(detected) { detected.clear() }
    }

    private companion object {
        const val MAX_DETECTED = 2_000
        const val MAX_PER_WINDOW = 60
        const val RATE_WINDOW_MS = 10_000L
    }
}
