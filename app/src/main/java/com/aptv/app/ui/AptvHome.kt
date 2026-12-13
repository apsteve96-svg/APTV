package com.aptv.app.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aptv.app.browser.DetectedVideo
import com.aptv.app.data.AppRepository
import com.aptv.app.data.VideoHistory
import com.aptv.app.i18n.AppLanguage
import com.aptv.app.i18n.tr

private data class SiteShortcut(
    val name: String,
    val url: String,
    val color: Color
)

private val PRIORITY_SITE = SiteShortcut("FawaNews", "http://fawanews.sc", Color(0xFFE53935))

private val FREE_STREAMING_SITES = listOf(
    SiteShortcut("Plex", "https://watch.plex.tv/on-demand", Color(0xFFE5A00D)),
    SiteShortcut("Filmzie", "https://filmzie.com/home", Color(0xFF00A99D)),
    SiteShortcut("Films classiques", "https://archive.org/details/feature_films", Color(0xFF526B9B))
)

private val DEFAULT_SITES = listOf(
    PRIORITY_SITE,
    SiteShortcut("YouTube", "https://www.youtube.com", Color(0xFFE62117)),
    SiteShortcut("Twitch", "https://www.twitch.tv", Color(0xFF9146FF)),
    SiteShortcut("Facebook", "https://www.facebook.com", Color(0xFF1877F2)),
    SiteShortcut("Netflix", "https://www.netflix.com", Color(0xFFB20710)),
    SiteShortcut("Spotify", "https://open.spotify.com", Color(0xFF1DB954))
)

private fun hostOf(url: String): String = Uri.parse(url).host ?: url

@Composable
fun AptvHome(
    language: AppLanguage = AppLanguage.FRENCH,
    onOpenUrl: (String) -> Unit,
    onResumeBrowser: () -> Unit,
    onOpenPlayer: () -> Unit,
    onPlayVideo: (DetectedVideo) -> Unit,
    onOpenLiveTv: () -> Unit,
    tvMode: Boolean = false
) {
    val context = LocalContext.current
    var address by remember { mutableStateOf("") }

    val favorites = remember { AppRepository.getFavorites(context) }
    val history = remember { AppRepository.getHistory(context).take(8) }
    val videos = remember { VideoHistory.get(context).take(8) }

    val sites = remember(favorites) {
        DEFAULT_SITES + favorites
            .filter { fav -> DEFAULT_SITES.none { it.url == fav.url } }
            .map { fav ->
                SiteShortcut(
                    name = fav.title.ifBlank { hostOf(fav.url) },
                    url = fav.url,
                    color = AptvColors.Blue
                )
            }
    }

    fun submit() {
        if (address.isNotBlank()) onOpenUrl(address.trim())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AptvColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (tvMode) 44.dp else 22.dp, vertical = if (tvMode) 28.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = AptvColors.TextMain)) {
                            append(tr(language, "welcome").removeSuffix("!").removeSuffix("！"))
                        }

                    },
                    fontSize = if (tvMode) 34.sp else 26.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = tr(language, "tagline"),
                    color = AptvColors.TextMuted,
                    fontSize = 14.sp
                )
            }
            AptvLogo(logoSize = if (tvMode) 104.dp else 84.dp)
        }

        SectionTitle(tr(language, "quick_access"))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(if (tvMode) 16.dp else 10.dp)
        ) {
            val quickActions: List<Triple<String, String, () -> Unit>> = listOf(
                Triple(tr(language, "live_tv").uppercase(), tr(language, "channels_guide"), onOpenLiveTv),
                Triple(tr(language, "free_films").uppercase(), "Plex · Filmzie · Archive", { onOpenUrl(FREE_STREAMING_SITES.first().url) }),
                Triple(tr(language, "browser").uppercase(), tr(language, "explore_web"), onResumeBrowser),
                Triple(tr(language, "player").uppercase(), tr(language, "play_video"), onOpenPlayer)
            )
            quickActions.forEach { (title, subtitle, action) ->
                FocusCard(
                    onClick = action,
                    modifier = Modifier
                        .width(if (tvMode) 238.dp else 164.dp)
                        .height(if (tvMode) 116.dp else 92.dp)
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(if (tvMode) 18.dp else 12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            title,
                            color = AptvColors.BlueLight,
                            fontSize = if (tvMode) 17.sp else 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                        Text(
                            subtitle,
                            color = AptvColors.TextMuted,
                            fontSize = if (tvMode) 12.sp else 10.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text(tr(language, "enter_web")) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go
                ),
                keyboardActions = KeyboardActions(onGo = { submit() }),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AptvColors.Blue,
                    unfocusedBorderColor = AptvColors.CardHigh
                )
            )
            Button(
                onClick = { submit() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AptvColors.Blue,
                    contentColor = AptvColors.TextMain
                )
            ) {
                Text(tr(language, "open"), fontWeight = FontWeight.Bold)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onResumeBrowser,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AptvColors.Blue,
                    contentColor = AptvColors.TextMain
                )
            ) {
                Text("▶  " + tr(language, "resume_browsing"), fontWeight = FontWeight.Bold)
            }
            FocusCard(onClick = onOpenPlayer) {
                Text(
                    text = tr(language, "open_player"),
                    color = AptvColors.TextMain,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                )
            }
        }

        SectionTitle(tr(language, "free_series"))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FREE_STREAMING_SITES.forEach { site ->
                SiteCard(site, tvMode) { onOpenUrl(site.url) }
            }
        }

        SectionTitle(tr(language, "favorites"))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            sites.forEach { site ->
                SiteCard(site, tvMode) { onOpenUrl(site.url) }
            }
        }

        SectionTitle(tr(language, "recent_sites"))
        if (history.isEmpty()) {
            EmptyHint(tr(language, "no_site_history"))
        } else {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                history.forEach { entry ->
                    EntryCard(
                        title = entry.title.ifBlank { hostOf(entry.url) },
                        subtitle = hostOf(entry.url),
                        tvMode = tvMode
                    ) { onOpenUrl(entry.url) }
                }
            }
        }

        SectionTitle(tr(language, "recent_videos"))
        if (videos.isEmpty()) {
            EmptyHint(tr(language, "no_video_history"))
        } else {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                videos.forEach { entry ->
                    EntryCard(
                        title = entry.title.ifBlank { hostOf(entry.url) },
                        subtitle = hostOf(entry.url),
                        tvMode = tvMode
                    ) {
                        onPlayVideo(
                            DetectedVideo(
                                url = entry.url,
                                title = entry.title,
                                format = ""
                            )
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = AptvColors.TextMain,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun EmptyHint(text: String) {
    Text(text = text, color = AptvColors.TextMuted, fontSize = 13.sp)
}

@Composable
private fun FocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (focused) AptvColors.CardHigh else AptvColors.Card)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) AptvColors.Turquoise else Color.Transparent,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer {
                val scale = if (focused) 1.045f else 1f
                scaleX = scale
                scaleY = scale
            }
            .clickable(onClick = onClick),
        content = content
    )
}

@Composable
private fun SiteCard(site: SiteShortcut, tvMode: Boolean, onClick: () -> Unit) {
    FocusCard(onClick = onClick, modifier = Modifier.width(if (tvMode) 156.dp else 104.dp)) {
        Column(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (tvMode) 72.dp else 56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(site.color),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = site.name.take(1).uppercase(),
                    color = Color.White,
                    fontSize = if (tvMode) 34.sp else 26.sp,
                    fontWeight = FontWeight.Black
                )
            }
            Text(
                text = site.name,
                color = AptvColors.TextMain,
                fontSize = if (tvMode) 15.sp else 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EntryCard(title: String, subtitle: String, tvMode: Boolean, onClick: () -> Unit) {
    FocusCard(onClick = onClick, modifier = Modifier.width(if (tvMode) 260.dp else 190.dp)) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = AptvColors.TextMain,
                fontSize = if (tvMode) 18.sp else 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = AptvColors.TextMuted,
                fontSize = if (tvMode) 14.sp else 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
