package com.aptv.tv

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import kotlinx.coroutines.delay
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private const val WEB_HOME = "http://fawanews.sc"
private const val SEARCH_HOME = "https://html.duckduckgo.com/html/?q="
private data class BrowserVideo(val url: String, val title: String)

private const val VIDEO_SCAN_SCRIPT = """
(function() {
  const found = new Map();
  const add = (url, title) => {
    if (!url || !/^https?:/i.test(url)) return;
    const clean = url.split('#')[0];
    if (/\.(m3u8|mp4|mpd|m4v|webm|mov)(\?|$)/i.test(clean) ||
        /googlevideo\.com\/videoplayback/i.test(clean)) {
      if (!found.has(clean)) found.set(clean, (title || 'Vidéo détectée').slice(0, 100));
    }
  };
  document.querySelectorAll('video').forEach((v, i) => {
    add(v.currentSrc || v.src, v.getAttribute('aria-label') || v.title || ('Vidéo ' + (i + 1)));
    v.querySelectorAll('source').forEach(s => add(s.src, s.title || v.title || ('Vidéo ' + (i + 1))));
  });
  document.querySelectorAll('source').forEach((s, i) => add(s.src, s.title || ('Source vidéo ' + (i + 1))));
  const resources = performance.getEntriesByType('resource');
  resources.slice(Math.max(0, resources.length - 500)).forEach(e => add(e.name, 'Flux vidéo'));
  return Array.from(found, ([url, title]) => ({url, title})).slice(0, 12);
})()
"""

@Composable
fun WebScreen(onPlayDetected: (Uri) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("aptv_tv_browser", Context.MODE_PRIVATE) }
    var address by remember { mutableStateOf(WEB_HOME) }
    var pageTitle by remember { mutableStateOf("FawaNews") }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var desktopMode by remember { mutableStateOf(prefs.getBoolean("desktop_mode", false)) }
    var bookmarks by remember {
        mutableStateOf(prefs.getStringSet("bookmarks", emptySet())?.toList()?.sorted() ?: emptyList())
    }
    var history by remember {
        mutableStateOf(prefs.getString("history", "")?.split("\n")?.filter { it.isNotBlank() } ?: emptyList())
    }
    var showBookmarks by remember { mutableStateOf(false) }
    var collectionTab by remember { mutableStateOf("favorites") }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var status by remember { mutableStateOf("Navigateur prêt") }
    var detectedVideos by remember { mutableStateOf(emptyList<BrowserVideo>()) }
    var focusDetectedVideos by remember { mutableStateOf(false) }
    val firstDetectedVideoFocus = remember { FocusRequester() }
    val latestWebView by rememberUpdatedState(webView)

    LaunchedEffect(focusDetectedVideos, detectedVideos) {
        if (focusDetectedVideos && detectedVideos.isNotEmpty()) {
            firstDetectedVideoFocus.requestFocus()
            focusDetectedVideos = false
        }
    }

    // Scan borné et moins fréquent : préserve la fluidité du WebView pendant le défilement.
    LaunchedEffect(webView) {
        while (true) {
            delay(3500)
            val current = webView
            if (current != null && current.url?.startsWith("http") == true) {
                current.evaluateJavascript(VIDEO_SCAN_SCRIPT) { raw ->
                    runCatching {
                        val array = JSONArray(raw ?: "[]")
                        val found = (0 until array.length()).mapNotNull { index ->
                            val item = array.optJSONObject(index) ?: return@mapNotNull null
                            val url = item.optString("url")
                            if (url.startsWith("http://") || url.startsWith("https://")) {
                                BrowserVideo(url, item.optString("title", "Vidéo détectée"))
                            } else null
                        }.distinctBy { it.url }.take(12)
                        if (found != detectedVideos) detectedVideos = found
                    }
                }
            }
        }
    }

    fun normalizeAddress(input: String): String {
        val value = input.trim()
        if (value.isEmpty()) return WEB_HOME
        if (value.startsWith("http://", true) || value.startsWith("https://", true)) return value
        if (value.startsWith("www.", true) || (value.contains(".") && !value.contains(" "))) return "https://$value"
        return SEARCH_HOME + Uri.encode(value)
    }

    fun rememberVisited(url: String) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        history = (listOf(url) + history.filterNot { it == url }).take(80)
        prefs.edit().putString("history", history.joinToString("\n")).apply()
    }

    fun updateNavigation(view: WebView?) {
        canGoBack = view?.canGoBack() == true
        canGoForward = view?.canGoForward() == true
    }

    fun navigate(input: String) {
        val target = normalizeAddress(input)
        address = target
        showBookmarks = false
        webView?.loadUrl(target)
    }

    BackHandler(enabled = canGoBack) {
        webView?.goBack()
        updateNavigation(webView)
    }

    DisposableEffect(Unit) {
        onDispose {
            latestWebView?.let { view ->
                runCatching {
                    view.stopLoading()
                    view.loadUrl("about:blank")
                    view.clearHistory()
                    view.removeAllViews()
                    view.destroy()
                }
            }
            webView = null
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("WEB", color = Color(0xFF42D6A4), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                pageTitle.ifBlank { "Navigation Web" },
                color = Color.White, fontSize = 17.sp, maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = {
                desktopMode = !desktopMode
                prefs.edit().putBoolean("desktop_mode", desktopMode).apply()
                webView?.let { view ->
                    applyBrowserMode(view, desktopMode)
                    view.reload()
                }
            }, modifier = Modifier.tvFocusIntoView().focusable()) { Text(if (desktopMode) "MODE MOBILE" else "MODE ORDINATEUR") }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                modifier = Modifier.weight(1f).heightIn(min = 54.dp).tvFocusIntoView(),
                singleLine = true,
                label = { Text("Adresse web ou recherche") },
                textStyle = LocalTextStyle.current.copy(fontSize = 15.sp)
            )
            Button(onClick = { navigate(address) }, modifier = Modifier.height(54.dp).tvFocusIntoView().focusable()) {
                Text("ALLER")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = {
                webView?.goBack()
                updateNavigation(webView)
            }, enabled = canGoBack, modifier = Modifier.tvFocusIntoView().focusable()) { Text("◀") }
            OutlinedButton(onClick = {
                webView?.goForward()
                updateNavigation(webView)
            }, enabled = canGoForward, modifier = Modifier.tvFocusIntoView().focusable()) { Text("▶") }
            OutlinedButton(onClick = { webView?.reload() }, modifier = Modifier.tvFocusIntoView().focusable()) { Text("ACTUALISER") }
            OutlinedButton(onClick = { navigate(WEB_HOME) }, modifier = Modifier.tvFocusIntoView().focusable()) { Text("ACCUEIL") }
            if (detectedVideos.isNotEmpty()) {
                OutlinedButton(
                    onClick = { focusDetectedVideos = true },
                    modifier = Modifier.tvFocusIntoView().focusable()
                ) { Text("FLUX (" + detectedVideos.size + ")") }
            }
            OutlinedButton(onClick = {
                val current = webView?.url ?: address
                if (current.isNotBlank()) {
                    bookmarks = (bookmarks + current).distinct().take(100)
                    prefs.edit().putStringSet("bookmarks", bookmarks.toSet()).apply()
                    status = "Favori enregistré"
                }
            }, modifier = Modifier.tvFocusIntoView().focusable()) { Text("★ FAVORI") }
            OutlinedButton(onClick = { showBookmarks = !showBookmarks }, modifier = Modifier.tvFocusIntoView().focusable()) {
                Text(if (showBookmarks) "MASQUER" else "FAVORIS")
            }
        }

        // Contrôles de défilement explicites : certains sites ont des zones imbriquées
        // qui ne répondent pas correctement aux flèches d'une télécommande TV.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("DÉFILEMENT PAGE", color = Color.LightGray, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { webView?.scrollTo(0, 0) }, modifier = Modifier.tvFocusIntoView().focusable()) {
                Text("HAUT")
            }
            OutlinedButton(onClick = { webView?.scrollBy(0, -520) }, modifier = Modifier.tvFocusIntoView().focusable()) {
                Text("▲")
            }
            OutlinedButton(onClick = { webView?.scrollBy(0, 520) }, modifier = Modifier.tvFocusIntoView().focusable()) {
                Text("▼")
            }
            OutlinedButton(onClick = { webView?.scrollTo(0, Int.MAX_VALUE) }, modifier = Modifier.tvFocusIntoView().focusable()) {
                Text("BAS")
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (detectedVideos.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF152A2A))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("FLUX VIDÉO DÉTECTÉS", color = Color(0xFF42D6A4), fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Text(detectedVideos.size.toString() + " disponible(s)", color = Color.LightGray, fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        Text("OK pour lire dans APTV", color = Color.White, fontSize = 11.sp)
                    }
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        contentPadding = PaddingValues(vertical = 3.dp)
                    ) {
                        items(detectedVideos, key = { it.url }) { video ->
                            val host = runCatching { Uri.parse(video.url).host.orEmpty() }.getOrDefault("")
                            val focusModifier = if (video.url == detectedVideos.firstOrNull()?.url) {
                                Modifier.focusRequester(firstDetectedVideoFocus)
                            } else Modifier
                            Button(
                                onClick = { onPlayDetected(Uri.parse(video.url)) },
                                modifier = Modifier.widthIn(min = 220.dp, max = 330.dp).heightIn(min = 58.dp)
                                    .then(focusModifier).tvFocusIntoView().focusable()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("▶  " + video.title.ifBlank { "Flux vidéo" }, maxLines = 1)
                                    Text(host, maxLines = 1, fontSize = 10.sp, color = Color.White.copy(alpha = 0.8f))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showBookmarks) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF151E2D))) {
                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("MES PAGES", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { showBookmarks = false }) { Text("FERMER") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = collectionTab == "favorites",
                            onClick = { collectionTab = "favorites" },
                            label = { Text("★ FAVORIS (" + bookmarks.size + ")") },
                            modifier = Modifier.tvFocusIntoView().focusable()
                        )
                        FilterChip(
                            selected = collectionTab == "history",
                            onClick = { collectionTab = "history" },
                            label = { Text("HISTORIQUE (" + history.size + ")") },
                            modifier = Modifier.tvFocusIntoView().focusable()
                        )
                    }
                    HorizontalDivider()
                    if (collectionTab == "favorites") {
                        if (bookmarks.isEmpty()) {
                            Text("Aucun favori enregistré.", color = Color.LightGray)
                        } else {
                            LazyColumn(Modifier.heightIn(max = 190.dp)) {
                                items(bookmarks, key = { it }) { saved ->
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(onClick = { navigate(saved) }, modifier = Modifier.weight(1f)) {
                                            Text(Uri.parse(saved).host ?: saved, maxLines = 1)
                                        }
                                        TextButton(onClick = {
                                            bookmarks = bookmarks.filterNot { it == saved }
                                            prefs.edit().putStringSet("bookmarks", bookmarks.toSet()).apply()
                                        }) { Text("RETIRER") }
                                    }
                                }
                            }
                            TextButton(onClick = {
                                bookmarks = emptyList()
                                prefs.edit().remove("bookmarks").apply()
                            }) { Text("EFFACER TOUS LES FAVORIS") }
                        }
                    } else {
                        if (history.isEmpty()) {
                            Text("Aucune page consultée récemment.", color = Color.LightGray)
                        } else {
                            LazyColumn(Modifier.heightIn(max = 190.dp)) {
                                items(history, key = { it }) { visited ->
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(onClick = { navigate(visited) }, modifier = Modifier.weight(1f)) {
                                            Text(visited, maxLines = 1)
                                        }
                                        TextButton(onClick = {
                                            history = history.filterNot { it == visited }
                                            prefs.edit().putString("history", history.joinToString("\n")).apply()
                                        }) { Text("RETIRER") }
                                    }
                                }
                            }
                            TextButton(onClick = {
                                history = emptyList()
                                prefs.edit().remove("history").apply()
                            }) { Text("EFFACER TOUT L'HISTORIQUE") }
                        }
                    }
                }
            }
        }

        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f),
            factory = { ctx ->
                WebView(ctx).apply {
                    webView = this
                    isFocusable = true
                    isFocusableInTouchMode = true
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.loadsImagesAutomatically = true
                    settings.mediaPlaybackRequiresUserGesture = true
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    settings.setSupportMultipleWindows(false)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        settings.safeBrowsingEnabled = true
                    }
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    applyBrowserMode(this, desktopMode)
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                            address = url
                            progress = 5
                            updateNavigation(view)
                        }

                        override fun onPageFinished(view: WebView, url: String) {
                            address = url
                            pageTitle = view.title ?: url
                            progress = 100
                            status = "Page chargée"
                            rememberVisited(url)
                            updateNavigation(view)
                        }

                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val target = request.url
                            return when (target.scheme?.lowercase()) {
                                "http", "https", "about" -> false
                                "intent" -> {
                                    try {
                                        val intent = Intent.parseUri(target.toString(), Intent.URI_INTENT_SCHEME)
                                        ctx.startActivity(intent)
                                    } catch (_: Exception) { status = "Lien externe non disponible" }
                                    true
                                }
                                else -> true
                            }
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) {
                            progress = newProgress
                        }
                        override fun onReceivedTitle(view: WebView, title: String?) {
                            if (!title.isNullOrBlank()) pageTitle = title
                        }
                    }
                    setDownloadListener(DownloadListener { url, _, contentDisposition, mimeType, _ ->
                        try {
                            val request = DownloadManager.Request(Uri.parse(url))
                                .setMimeType(mimeType)
                                .setTitle(android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType))
                                .setDescription("Téléchargement depuis APTV")
                                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                .setAllowedOverMetered(true)
                                .setAllowedOverRoaming(false)
                                .setDestinationInExternalFilesDir(ctx, android.os.Environment.DIRECTORY_DOWNLOADS,
                                    "web-" + System.currentTimeMillis() + "-" +
                                        android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType))
                            (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                            status = "Téléchargement ajouté"
                        } catch (_: Exception) {
                            status = "Téléchargement impossible"
                        }
                    })
                    loadUrl(WEB_HOME)
                }
            },
            update = { view ->
                webView = view
                applyBrowserMode(view, desktopMode)
            }
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(status, color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(if (desktopMode) "Affichage ordinateur" else "Affichage mobile", color = Color(0xFF42D6A4), fontSize = 12.sp)
        }
    }
}

private fun applyBrowserMode(view: WebView, desktop: Boolean) {
    view.settings.useWideViewPort = desktop
    view.settings.loadWithOverviewMode = desktop
    view.settings.userAgentString = if (desktop) {
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    } else {
        WebSettings.getDefaultUserAgent(view.context)
    }
}
