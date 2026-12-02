package com.aptv.app.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

class BrowserEngine(
    context: Context,
    private val onVideoDetected: (DetectedVideo) -> Unit,
    private val onPageChanged: (String, String) -> Unit = { _, _ -> },
    private val onLoadingChanged: (Boolean) -> Unit = {},
    private val onNavigationChanged: (Boolean, Boolean) -> Unit = { _, _ -> }
) {
    private val bridge = VideoDetectionBridge { video ->
        com.aptv.app.player.StreamContext.remember(video.url)
        onVideoDetected(video)
    }

    val webView: WebView = createWebView(context)

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(context: Context): WebView {
        return WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = true
                mediaPlaybackRequiresUserGesture = true
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                allowFileAccess = false
                allowContentAccess = false

                // Never load insecure HTTP subresources inside an HTTPS page.
                mixedContentMode =
                    android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW

                // Safe Browsing is available from Android 8.0 (API 26).
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(
                    view: WebView?,
                    newProgress: Int
                ) {
                    onLoadingChanged(newProgress < 100)
                    notifyNavigation(view)
                }

                override fun onReceivedTitle(
                    view: WebView?,
                    title: String?
                ) {
                    onPageChanged(title ?: "", view?.url ?: "")
                }
            }

            addJavascriptInterface(bridge, "APTVBridge")

            webViewClient = object : WebViewClient() {

                override fun onPageStarted(
                    view: WebView?,
                    url: String?,
                    favicon: Bitmap?
                ) {
                    bridge.clearDetected()
                    com.aptv.app.player.StreamContext.pageUrl = url ?: ""
                    onLoadingChanged(true)
                    onPageChanged(view?.title ?: "", url ?: "")
                    notifyNavigation(view)
                }

                override fun onPageFinished(
                    view: WebView?,
                    url: String?
                ) {
                    onLoadingChanged(false)
                    onPageChanged(view?.title ?: "", url ?: "")
                    notifyNavigation(view)
                    installVideoObserver(view)
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): android.webkit.WebResourceResponse? {
                    request?.url?.toString()?.let { resourceUrl ->
                        bridge.inspect(
                            url = resourceUrl,
                            title = "Ressource détectée"
                        )
                    }
                    return null
                }
            }
        }
    }

    private fun notifyNavigation(view: WebView?) {
        onNavigationChanged(
            view?.canGoBack() == true,
            view?.canGoForward() == true
        )
    }

    private fun installVideoObserver(view: WebView?) {
        val script = """
            (function() {
                if (window.__aptvObserverInstalled) return;
                window.__aptvObserverInstalled = true;

                function inspectVideo(video) {
                    if (!video) return;

                    var sources = [];

                    if (video.currentSrc) sources.push(video.currentSrc);
                    if (video.src) sources.push(video.src);

                    var children = video.querySelectorAll('source');

                    for (var i = 0; i < children.length; i++) {
                        if (children[i].src) {
                            sources.push(children[i].src);
                        }
                    }

                    sources.forEach(function(url) {
                        if (!url || !window.APTVBridge) return;

                        window.APTVBridge.onVideoFound(
                            url,
                            document.title || 'Vidéo détectée',
                            video.getAttribute('type') || ''
                        );
                    });
                }

                function scanVideos() {
                    document.querySelectorAll('video').forEach(inspectVideo);

                    var resources =
                        performance.getEntriesByType('resource');

                    resources.forEach(function(resource) {
                        var url = resource.name || '';

                        if (/\.m3u8(?:$|\?)/i.test(url) ||
                            /\.mpd(?:$|\?)/i.test(url) ||
                            /\.(mp4|webm|m4v|mov)(?:$|\?)/i.test(url)) {

                            window.APTVBridge.onVideoFound(
                                url,
                                document.title || 'Vidéo détectée',
                                ''
                            );
                        }
                    });
                }

                scanVideos();

                var observer = new MutationObserver(function() {
                    scanVideos();
                });

                observer.observe(document.documentElement, {
                    childList: true,
                    subtree: true,
                    attributes: true,
                    attributeFilter: ['src']
                });

                document.addEventListener('loadedmetadata', function(event) {
                    if (event.target &&
                        event.target.tagName === 'VIDEO') {
                        inspectVideo(event.target);
                    }
                }, true);
            })();
        """.trimIndent()

        view?.evaluateJavascript(script, null)
    }

    fun load(url: String) {
        if (url.startsWith("https://") || url.startsWith("http://")) {
            webView.loadUrl(url)
        }
    }

    fun search(input: String) {
        val value = input.trim()
        if (value.isEmpty()) return

        val target = when {
            value.startsWith("https://") ||
                value.startsWith("http://") -> value

            value.contains(".") && !value.contains(" ") ->
                "https://$value"

            else ->
                "https://www.google.com/search?q=${Uri.encode(value)}"
        }

        load(target)
    }

    fun goBack() {
        if (webView.canGoBack()) webView.goBack()
    }

    fun goForward() {
        if (webView.canGoForward()) webView.goForward()
    }

    fun reload() {
        webView.reload()
    }

    fun loadHome(html: String) {
        webView.loadDataWithBaseURL("about:blank", html, "text/html", "UTF-8", null)
    }

    fun canGoBack(): Boolean = webView.canGoBack()

    fun canGoForward(): Boolean = webView.canGoForward()

    fun currentUrl(): String = webView.url ?: ""

    fun destroy() {
        webView.stopLoading()
        webView.removeJavascriptInterface("APTVBridge")
        webView.destroy()
    }
}
