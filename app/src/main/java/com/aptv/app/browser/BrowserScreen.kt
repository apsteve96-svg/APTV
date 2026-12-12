package com.aptv.app.browser

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.aptv.app.data.AppRepository
import com.aptv.app.data.BrowserEntry
import com.aptv.app.settings.SettingsRepository

private val BrowserBackground = Color(0xFF07121B)
private val BrowserSurface = Color(0xFF121D32)
private val BrowserAccent = Color(0xFF1685FF)
private val BrowserText = Color(0xFFEAF4F7)
private val BrowserMuted = Color(0xFF91A7B2)

private enum class BrowserLibrary {
    HISTORY,
    FAVORITES
}

@Composable
fun BrowserScreen(
    active: Boolean = true,
    pendingUrl: String? = null,
    onPendingConsumed: () -> Unit = {},
    onOpenVideo: (DetectedVideo) -> Unit
) {
    val context = LocalContext.current

    var address by remember { mutableStateOf("") }
    var pageTitle by remember { mutableStateOf("Bienvenue sur APTV") }
    var pageUrl by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var canBack by remember { mutableStateOf(false) }
    var canForward by remember { mutableStateOf(false) }
    var popupWindows by remember { mutableStateOf<List<BrowserWindowInfo>>(emptyList()) }
    var activePopupId by remember { mutableStateOf<Int?>(null) }

    var showLibrary by remember { mutableStateOf(false) }
    var libraryMode by remember {
        mutableStateOf(BrowserLibrary.HISTORY)
    }

    var libraryEntries by remember {
        mutableStateOf<List<BrowserEntry>>(emptyList())
    }

    val detectedVideos = remember {
        mutableStateListOf<DetectedVideo>()
    }

    val latestOpenVideo by rememberUpdatedState(onOpenVideo)

    var lastSavedUrl by remember {
        mutableStateOf("")
    }

    fun refreshLibrary() {
        libraryEntries = when (libraryMode) {
            BrowserLibrary.HISTORY ->
                AppRepository.getHistory(context)

            BrowserLibrary.FAVORITES ->
                AppRepository.getFavorites(context)
        }
    }

    val engine = remember(context) {
        BrowserEngine(
            context = context,
            onVideoDetected = { video ->
                if (detectedVideos.none { it.url == video.url }) {
                    detectedVideos.add(0, video)
                }
            },
            onPageChanged = { title, url ->
                pageTitle = title.ifBlank { "Page Web" }
                pageUrl = url

                if (url.startsWith("http")) {
                    address = url

                    val settings = SettingsRepository.load(context)

                    if (
                        settings.saveHistory &&
                        url != lastSavedUrl
                    ) {
                        AppRepository.addHistory(
                            context,
                            title.ifBlank { url },
                            url
                        )
                        lastSavedUrl = url
                    }
                }

            },
            onLoadingChanged = { isLoading ->
                loading = isLoading
            },
                onNavigationChanged = { back, forward ->
                    canBack = back
                    canForward = forward
                },
            onWindowsChanged = { windows, activeId ->
                popupWindows = windows
                activePopupId = activeId
            }
        )
    }

    DisposableEffect(engine) {
        onDispose {
            engine.destroy()
        }
    }

    LaunchedEffect(Unit) {
        if (pendingUrl.isNullOrBlank() && engine.currentUrl().isEmpty()) {
            engine.loadHome(LocalHome.build(context))
        }
    }

    LaunchedEffect(pendingUrl) {
        val target = pendingUrl
        if (!target.isNullOrBlank()) {
            engine.search(target)
            onPendingConsumed()
        }
    }

    // Back closes the in-app library first; otherwise it navigates the WebView.
    BackHandler(enabled = active && showLibrary) {
        showLibrary = false
    }

    BackHandler(
        enabled = active && !showLibrary && (canBack || popupWindows.isNotEmpty())
    ) {
        engine.handleBack()
    }

    LaunchedEffect(showLibrary, libraryMode) {
        if (showLibrary) refreshLibrary()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BrowserBackground)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    "APTV NAVIGATEUR",
                    color = BrowserAccent,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Navigation et détection vidéo",
                    color = BrowserMuted,
                    fontSize = 11.sp
                )
            }

            TextButton(
                onClick = {
                    showLibrary = !showLibrary
                }
            ) {
                Text(
                    if (showLibrary) "NAVIGATEUR" else "MA BIBLIOTHÈQUE",
                    color = BrowserAccent,
                    fontSize = 11.sp
                )
            }
        }

        if (popupWindows.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { engine.selectWindow(null) }) {
                    Text(if (activePopupId == null) "● Principal" else "Principal", color = BrowserAccent, fontSize = 11.sp)
                }
                popupWindows.forEach { popup ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { engine.selectWindow(popup.id) }) {
                            Text(
                                (if (activePopupId == popup.id) "● " else "") + popup.title.take(18),
                                color = if (activePopupId == popup.id) BrowserAccent else BrowserText,
                                fontSize = 11.sp
                            )
                        }
                        TextButton(onClick = { engine.closePopupWindow(popup.id) }) {
                            Text("×", color = Color(0xFFFF8A80), fontSize = 15.sp)
                        }
                    }
                }
                TextButton(onClick = { engine.closeAllPopups() }) {
                    Text("Tout fermer", color = Color(0xFFFF8A80), fontSize = 11.sp)
                }
            }
        }

        if (!showLibrary) {

            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = {
                    Text(
                        "Adresse web ou recherche...",
                        color = BrowserMuted
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = BrowserText,
                    unfocusedTextColor = BrowserText,
                    focusedBorderColor = BrowserAccent,
                    unfocusedBorderColor = BrowserMuted,
                    cursorColor = BrowserAccent
                ),
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Go
                ),
                keyboardActions = KeyboardActions(
                    onGo = {
                        engine.search(address)
                    }
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrowserTool("‹", canBack || activePopupId != null) {
                    engine.handleBack()
                }

                BrowserTool("›", canForward) {
                    engine.goForward()
                }

                BrowserTool("↻", true) {
                    engine.reload()
                }

                BrowserTool("⌂", true) {
                    engine.loadHome(LocalHome.build(context))
                }

                Spacer(Modifier.weight(1f))

                Button(
                    onClick = {
                        engine.search(address)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrowserAccent,
                        contentColor = Color.Black
                    ),
                    contentPadding = PaddingValues(
                        horizontal = 15.dp,
                        vertical = 8.dp
                    )
                ) {
                    Text("Ouvrir", fontWeight = FontWeight.Bold)
                }
            }

            if (loading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = BrowserAccent,
                    trackColor = BrowserSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        pageTitle,
                        color = BrowserText,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                    Text(
                        pageUrl,
                        color = BrowserMuted,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }

                TextButton(
                    onClick = {
                        if (pageUrl.startsWith("http")) {
                            AppRepository.addFavorite(
                                context,
                                pageTitle,
                                pageUrl
                            )
                            libraryMode = BrowserLibrary.FAVORITES
                            refreshLibrary()
                        }
                    },
                    enabled = pageUrl.startsWith("http")
                ) {
                    Text(
                        "★",
                        color = BrowserAccent,
                        fontSize = 21.sp
                    )
                }
            }

            key(activePopupId) {
                AndroidView(
                    factory = { engine.activeWebView() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    update = { view ->
                        if (view !== engine.activeWebView()) {
                            view.visibility = android.view.View.GONE
                        } else {
                            view.visibility = android.view.View.VISIBLE
                        }
                    }
                )
            }

            if (detectedVideos.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            BrowserSurface,
                            RoundedCornerShape(12.dp)
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "VIDÉOS DÉTECTÉES",
                            color = BrowserAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${detectedVideos.size} flux",
                            color = BrowserMuted,
                            fontSize = 11.sp
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            detectedVideos,
                            key = { it.url }
                        ) { video ->
                            Column(
                                modifier = Modifier
                                    .width(190.dp)
                                    .background(
                                        BrowserBackground,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(9.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    video.format,
                                    color = BrowserAccent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )

                                Text(
                                    video.title,
                                    color = BrowserText,
                                    fontSize = 12.sp,
                                    maxLines = 2
                                )

                                Button(
                                    onClick = {
                                        latestOpenVideo(video)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = BrowserAccent,
                                        contentColor = Color.Black
                                    )
                                ) {
                                    Text(
                                        "OUVRIR DANS APTV",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

        } else {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = libraryMode == BrowserLibrary.HISTORY,
                    onClick = {
                        libraryMode = BrowserLibrary.HISTORY
                    },
                    label = { Text("Historique") }
                )

                FilterChip(
                    selected = libraryMode == BrowserLibrary.FAVORITES,
                    onClick = {
                        libraryMode = BrowserLibrary.FAVORITES
                    },
                    label = { Text("Favoris") }
                )

                Spacer(Modifier.weight(1f))

                TextButton(
                    onClick = {
                        if (libraryMode == BrowserLibrary.HISTORY) {
                            AppRepository.clearHistory(context)
                        } else {
                            libraryEntries.forEach {
                                AppRepository.removeFavorite(
                                    context,
                                    it.url
                                )
                            }
                        }
                        refreshLibrary()
                    }
                ) {
                    Text("VIDER", color = BrowserAccent)
                }
            }

            if (libraryEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Aucun élément enregistré.",
                        color = BrowserMuted
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        libraryEntries,
                        key = { it.url }
                    ) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    BrowserSurface,
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    entry.title,
                                    color = BrowserText,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    entry.url,
                                    color = BrowserMuted,
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }

                            TextButton(
                                onClick = {
                                    showLibrary = false
                                    address = entry.url
                                    engine.load(entry.url)
                                }
                            ) {
                                Text("OUVRIR", color = BrowserAccent)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserTool(
    symbol: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .clip(shape)
            .background(if (focused) Color(0xFF1B2A47) else Color.Transparent)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) Color(0xFF19D4C5) else Color.Transparent,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            symbol,
            color = if (enabled) BrowserAccent else BrowserMuted,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
