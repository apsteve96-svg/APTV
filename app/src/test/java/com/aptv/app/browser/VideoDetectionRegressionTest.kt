package com.aptv.app.browser

import android.os.Looper
import android.net.Uri
import android.net.Uri
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VideoDetectionRegressionTest {
    @Test fun detectsSupportedFormatsAndUsesFallbackTitle() {
        val found = mutableListOf<DetectedVideo>()
        val bridge = VideoDetectionBridge(found::add)

        bridge.inspect("https://cdn.example/live.m3u8?token=abc")
        bridge.inspect("https://cdn.example/movie.mpd", "Film", "")
        bridge.inspect("https://cdn.example/movie.mp4", "MP4", "")
        bridge.inspect("https://cdn.example/movie.webm", "WebM", "")
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(listOf("HLS", "DASH", "MP4", "WEBM"), found.map { it.format })
        assertEquals("Vidéo détectée", found.first().title)
    }

    @Test fun rejectsUnsupportedSchemesAdsAndUnknownFormats() {
        val found = mutableListOf<DetectedVideo>()
        val bridge = VideoDetectionBridge(found::add)

        bridge.inspect("file:///sdcard/movie.mp4")
        bridge.inspect("https://ads.example/ads/tracker.mp4")
        bridge.inspect("https://doubleclick.net/video.mp4")
        bridge.inspect("https://cdn.example/page.html")
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(found.isEmpty())
    }

    @Test fun deduplicatesExpiringSignedUrlsButAllowsNewAfterClear() {
        val found = mutableListOf<DetectedVideo>()
        val bridge = VideoDetectionBridge(found::add)

        bridge.inspect("https://cdn.example/live.m3u8?token=one&quality=hd")
        bridge.inspect("https://cdn.example/live.m3u8?token=two&quality=hd")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, found.size)

        bridge.clearDetected()
        bridge.inspect("https://cdn.example/live.m3u8?token=three&quality=hd")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, found.size)
    }

    @Test fun detectsFormatFromMimeType() {
        val found = mutableListOf<DetectedVideo>()
        val bridge = VideoDetectionBridge(found::add)
        bridge.inspect("https://cdn.example/stream?id=1", "Live", "application/vnd.apple.mpegurl")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("HLS", found.single().format)
    }
    @Test fun acceptsOnlySameOriginTopLevelWebMessages() {
        val found = mutableListOf<DetectedVideo>()
        val bridge = VideoDetectionBridge(found::add)
        val payload = """{"type":"video","url":"https://cdn.example/live.m3u8","title":"Live","mimeType":""}"""

        bridge.onWebMessage("https://news.example/watch", payload, Uri.parse("https://evil.example"), true)
        bridge.onWebMessage("https://news.example/watch", payload, Uri.parse("https://news.example"), false)
        bridge.onWebMessage("https://news.example/watch", payload, Uri.parse("https://news.example:8443"), true)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(found.isEmpty())

        bridge.onWebMessage("https://news.example/watch", payload, Uri.parse("https://news.example"), true)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, found.size)
        assertEquals("HLS", found.single().format)
    }

    @Test fun capsRepeatedUniqueDetectionsPerTimeWindow() {
        val found = mutableListOf<DetectedVideo>()
        val bridge = VideoDetectionBridge(found::add)
        repeat(90) { index ->
            bridge.inspect("https://cdn.example/live$index.m3u8", "Live $index")
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(60, found.size)
    }

}
