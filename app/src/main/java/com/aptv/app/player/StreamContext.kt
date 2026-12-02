@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aptv.app.player

import android.content.Context
import android.net.Uri
import android.webkit.WebSettings
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import java.util.concurrent.ConcurrentHashMap

object StreamContext {

    @Volatile
    var pageUrl: String = ""

    private val referers = ConcurrentHashMap<String, String>()

    @Volatile
    private var activeReferer: String? = null

    fun remember(streamUrl: String) {
        val page = pageUrl
        if (page.startsWith("http") && referers.size < 300) {
            referers[streamUrl] = page
        }
    }

    fun activate(streamUrl: String) {
        activeReferer = referers[streamUrl]
    }

    private fun originOf(page: String): String? {
        return try {
            val uri = Uri.parse(page)
            val scheme = uri.scheme ?: return null
            val host = uri.host ?: return null
            val port = uri.port
            if (port == -1) "$scheme://$host" else "$scheme://$host:$port"
        } catch (_: Exception) {
            null
        }
    }

    fun mediaSourceFactory(context: Context): MediaSource.Factory {
        val userAgent = try {
            WebSettings.getDefaultUserAgent(context)
        } catch (_: Exception) {
            "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
        }

        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)

        val resolving = ResolvingDataSource.Factory(http) { spec ->
            val referer = activeReferer
            if (referer == null) {
                spec
            } else {
                val headers = HashMap(spec.httpRequestHeaders)
                headers["Referer"] = referer
                originOf(referer)?.let { headers["Origin"] = it }
                spec.withRequestHeaders(headers)
            }
        }

        return DefaultMediaSourceFactory(DefaultDataSource.Factory(context, resolving))
    }
}
