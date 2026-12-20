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
import android.os.Message
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

data class BrowserWindowInfo(val id: Int, val title: String, val url: String)

class BrowserEngine(
    context: Context,
    private val onVideoDetected: (DetectedVideo) -> Unit,
    private val onPageChanged: (String, String) -> Unit = { _, _ -> },
    private val onLoadingChanged: (Boolean) -> Unit = {},
    private val onNavigationChanged: (Boolean, Boolean) -> Unit = { _, _ -> },
    private val onWindowsChanged: (List<BrowserWindowInfo>, Int?) -> Unit = { _, _ -> }
) {
    private val bridge = VideoDetectionBridge { video ->
        com.aptv.app.player.StreamContext.remember(video.url)
        onVideoDetected(video)
    }

    private val popupViews = linkedMapOf<Int, WebView>()
    private var nextPopupId = 1
    private var activePopupId: Int? = null

    private companion object { const val MAX_POPUP_WINDOWS = 4 }
    val webView: WebView = createWebView(context)

    fun activeWebView(): WebView = activePopupId?.let { popupViews[it] } ?: webView
    fun popupWindows(): List<BrowserWindowInfo> = popupViews.map { (id, view) ->
        BrowserWindowInfo(id, view.title?.takeIf { it.isNotBlank() } ?: "Nouvelle fenêtre", view.url ?: "")
    }
    fun activeWindowId(): Int? = activePopupId
    fun hasPopupWindows(): Boolean = popupViews.isNotEmpty()

    fun selectWindow(id: Int?) {
        if (id == null || popupViews.containsKey(id)) {
            activePopupId = id
            notifyWindows()
        }
    }

    fun closePopupWindow(id: Int) {
        closePopup(id)
    }

    fun closeAllPopups() {
        popupViews.keys.toList().forEach { closePopup(it) }
    }

    fun closeActivePopup(): Boolean {
        val id = activePopupId ?: return false
        closePopup(id)
        return true
    }

    fun handleBack(): Boolean {
        val current = activeWebView()
        if (current.canGoBack()) {
            current.goBack()
            return true
        }
        if (activePopupId != null) return closeActivePopup()
        return false
    }

    private fun notifyWindows() {
        onWindowsChanged(popupWindows(), activePopupId)
        notifyNavigation(activeWebView())
    }

    private fun closePopup(id: Int) {
        val view = popupViews.remove(id) ?: return
        view.stopLoading()
        view.loadUrl("about:blank")
        view.removeJavascriptInterface("APTVBridge")
        view.webChromeClient = null
        view.destroy()
        if (activePopupId == id) activePopupId = popupViews.keys.lastOrNull()
        notifyWindows()
    }

    private fun createPopupWebView(context: Context): WebView {
        return WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(true)
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settings.safeBrowsingEnabled = true
            installSecureBridge(this)
            webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean {
                    if (!isUserGesture || popupViews.size >= MAX_POPUP_WINDOWS) return false
                    return createPopupWindow(context, resultMsg)
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    onPageChanged(title ?: "", view?.url ?: "")
                    notifyWindows()
                }
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    onLoadingChanged(newProgress < 100)
                    notifyWindows()
                }
                override fun onCloseWindow(window: WebView?) {
                    val closingId = popupViews.entries.firstOrNull { it.value === window }?.key
                    if (closingId != null) closePopup(closingId)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    bridge.clearDetected()
                    onLoadingChanged(true)
                    onPageChanged(view?.title ?: "", url ?: "")
                    notifyWindows()
                }
                override fun onPageFinished(view: WebView?, url: String?) {
                    onLoadingChanged(false)
                    onPageChanged(view?.title ?: "", url ?: "")
                    installVideoObserver(view)
                    notifyWindows()
                }
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): android.webkit.WebResourceResponse? {
                    request?.url?.toString()?.let { bridge.inspect(it, "Ressource détectée") }
                    return null
                }
            }
        }
    }

    private fun createPopupWindow(context: Context, resultMsg: Message?): Boolean {
        if (resultMsg == null) return false
        val id = nextPopupId++
        val popup = createPopupWebView(context)
        popupViews[id] = popup
        activePopupId = id
        val transport = resultMsg.obj as? WebView.WebViewTransport ?: run {
            popupViews.remove(id)
            popup.destroy()
            activePopupId = popupViews.keys.lastOrNull()
            return false
        }
        transport.webView = popup
        resultMsg.sendToTarget()
        notifyWindows()
        return true
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(context: Context): WebView {
        return WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = true
                mediaPlaybackRequiresUserGesture = true
                javaScriptCanOpenWindowsAutomatically = true
                setSupportMultipleWindows(true)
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
                override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean {
                    if (!isUserGesture || popupViews.size >= MAX_POPUP_WINDOWS) return false
                    return createPopupWindow(context, resultMsg)
                }

                override fun onProgressChanged(
                    view: WebView?,
                    newProgress: Int
                ) {
                    onLoadingChanged(newProgress < 100)
                    notifyNavigation(view)
                }

                override fun onCloseWindow(window: WebView?) {
                    val closingId = popupViews.entries.firstOrNull { it.value === window }?.key
                    if (closingId != null) closePopup(closingId)
                }

                override fun onReceivedTitle(
                    view: WebView?,
                    title: String?
                ) {
                    onPageChanged(title ?: "", view?.url ?: "")
                }
            }

            installSecureBridge(this)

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

    /**
     * The wildcard only enables delivery to the listener. The bridge independently
     * validates the sender origin and rejects every subframe.
     */
    private fun installSecureBridge(view: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(view, "APTVBridge", setOf("*")) {
                sourceView, message, sourceOrigin, isMainFrame, _ ->
            bridge.onWebMessage(sourceView.url, message.data, sourceOrigin, isMainFrame)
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
                var seen = new Set(), scanTimer = 0, lastScan = 0;
                function sendVideo(url, mime) {
                    if (!url || !window.APTVBridge || typeof window.APTVBridge.postMessage !== 'function' || seen.has(url)) return;
                    if (seen.size >= 1800) { var first = seen.values().next(); if (!first.done) seen.delete(first.value); }
                    seen.add(url);
                    try {
                        window.APTVBridge.postMessage(JSON.stringify({
                            type: 'video', url: String(url),
                            title: document.title || 'Vidéo détectée', mimeType: mime || ''
                        }));
                    } catch (_) {}
                }
                function inspectVideo(video) {
                    if (!video || video.tagName !== 'VIDEO') return;
                    if (video.currentSrc) sendVideo(video.currentSrc, video.getAttribute('type') || '');
                    if (video.src) sendVideo(video.src, video.getAttribute('type') || '');
                    var sources = video.querySelectorAll('source');
                    for (var i = 0; i < sources.length && i < 16; i++)
                        if (sources[i].src) sendVideo(sources[i].src, sources[i].type || '');
                }
                function scanVideos() {
                    lastScan = Date.now();
                    var videos = document.querySelectorAll('video');
                    for (var i = 0; i < videos.length && i < 100; i++) inspectVideo(videos[i]);
                    var resources = performance.getEntriesByType('resource');
                    for (var j = Math.max(0, resources.length - 1000); j < resources.length; j++) {
                        var url = resources[j].name || '';
                        if (/\.m3u8(?:$|[?#])/i.test(url) || /\.mpd(?:$|[?#])/i.test(url) ||
                            /\.(mp4|webm|m4v|mov)(?:$|[?#])/i.test(url)) sendVideo(url, '');
                    }
                }
                function scheduleScan() {
                    if (scanTimer) return;
                    scanTimer = setTimeout(function() { scanTimer = 0; scanVideos(); },
                        Math.max(250, 650 - (Date.now() - lastScan)));
                }
                scanVideos();
                if (document.documentElement) {
                    new MutationObserver(scheduleScan).observe(document.documentElement, {
                        childList: true, subtree: true, attributes: true, attributeFilter: ['src']
                    });
                }
                document.addEventListener('loadedmetadata', function(event) {
                    if (event.target && event.target.tagName === 'VIDEO') inspectVideo(event.target);
                }, true);
            })();
        """.trimIndent()
        view?.evaluateJavascript(script, null)
    }

    fun load(url: String) {
        if (url.startsWith("https://") || url.startsWith("http://")) {
            activeWebView().loadUrl(url)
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
        handleBack()
    }

    fun goForward() {
        if (activeWebView().canGoForward()) activeWebView().goForward()
    }

    fun reload() {
        activeWebView().reload()
    }

    fun loadHome(html: String) {
        activeWebView().loadDataWithBaseURL("about:blank", html, "text/html", "UTF-8", null)
    }

    fun canGoBack(): Boolean = activeWebView().canGoBack()

    fun canGoForward(): Boolean = activeWebView().canGoForward()

    fun currentUrl(): String = activeWebView().url ?: ""

    fun destroy() {
        popupViews.values.toList().forEach { view ->
            view.stopLoading()
            view.removeJavascriptInterface("APTVBridge")
            view.destroy()
        }
        popupViews.clear()
        activePopupId = null
        webView.stopLoading()
        webView.removeJavascriptInterface("APTVBridge")
        webView.destroy()
    }
}
