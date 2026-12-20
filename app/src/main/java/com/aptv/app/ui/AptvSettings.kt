package com.aptv.app.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.aptv.app.data.AppRepository
import com.aptv.app.player.BufferProfiles
import com.aptv.app.player.VideoEnhancementEngine
import com.aptv.app.player.GitHubDiagnosticsReporter
import com.aptv.app.settings.APTVSettings
import com.aptv.app.settings.PlaybackProfile
import com.aptv.app.settings.SettingsRepository
import com.aptv.app.settings.VideoEnhancementMode
import com.aptv.app.settings.profileDescription
import com.aptv.app.settings.profileLabel
import com.aptv.app.i18n.AppLanguage
import com.aptv.app.i18n.tr

private enum class SettingsCategory(val label: String) {
    PLAYBACK("Lecture"),
    BUFFER("Buffer & Réseau"),
    BROWSER("Navigateur"),
    APP("Application")
}

private fun categoryTitle(category: SettingsCategory, language: AppLanguage): String = when (category) {
    SettingsCategory.PLAYBACK -> tr(language, "playback")
    SettingsCategory.BUFFER -> tr(language, "buffer_network")
    SettingsCategory.BROWSER -> tr(language, "browser_settings")
    SettingsCategory.APP -> tr(language, "app")
}

@Composable
fun AptvSettings(
    language: AppLanguage = AppLanguage.FRENCH,
    onLanguageChange: (AppLanguage) -> Unit = {}
) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(SettingsRepository.load(context)) }
    var category by remember { mutableStateOf(SettingsCategory.PLAYBACK) }

    val update: (APTVSettings) -> Unit = { value ->
        settings = value
        SettingsRepository.save(context, value)
    }

    val config = LocalConfiguration.current
    val wide = config.screenWidthDp >= 600 && config.fontScale < 1.3f

    if (wide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(AptvColors.Background)
        ) {
            Column(
                modifier = Modifier
                    .width(230.dp)
                    .fillMaxHeight()
                    .background(AptvColors.BackgroundAlt)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = tr(language, "app_settings_title"),
                    color = AptvColors.TextMain,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                SettingsCategory.values().forEach { item ->
                    CategoryItem(
                        label = categoryTitle(item, language),
                        selected = item == category,
                        modifier = Modifier.fillMaxWidth()
                    ) { category = item }
                }
            }
            SettingsContent(
                category = category,
                settings = settings,
                language = language,
                onLanguageChange = onLanguageChange,
                update = update,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AptvColors.Background)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AptvColors.BackgroundAlt)
                    .horizontalScroll(rememberScrollState())
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SettingsCategory.values().forEach { item ->
                    CategoryItem(
                        label = categoryTitle(item, language),
                        selected = item == category,
                        modifier = Modifier
                    ) { category = item }
                }
            }
            SettingsContent(
                category = category,
                settings = settings,
                language = language,
                onLanguageChange = onLanguageChange,
                update = update,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }
    }
}

private fun profileLabelLocalized(profile: PlaybackProfile, language: AppLanguage): String = tr(language, when (profile) {
    PlaybackProfile.AUTO -> "settings_profile_auto"
    PlaybackProfile.STABLE -> "settings_profile_stable"
    PlaybackProfile.FAST_START -> "settings_profile_fast"
    PlaybackProfile.LOW_LATENCY -> "settings_profile_low_latency"
    PlaybackProfile.ECONOMY -> "settings_profile_economy"
})

private fun profileDescriptionLocalized(profile: PlaybackProfile, language: AppLanguage): String = tr(language, when (profile) {
    PlaybackProfile.AUTO -> "settings_profile_auto_desc"
    PlaybackProfile.STABLE -> "settings_profile_stable_desc"
    PlaybackProfile.FAST_START -> "settings_profile_fast_desc"
    PlaybackProfile.LOW_LATENCY -> "settings_profile_latency_desc"
    PlaybackProfile.ECONOMY -> "settings_profile_economy_desc"
})

private fun seconds(ms: Int): String = "%.1f s".format(ms / 1000.0)

@Composable
private fun SettingsContent(
    category: SettingsCategory,
    settings: APTVSettings,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    update: (APTVSettings) -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    var historyCleared by remember { mutableStateOf(false) }
    var githubToken by remember { mutableStateOf("") }
    var githubReportStatus by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = categoryTitle(category, language),
            color = AptvColors.TextMain,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        when (category) {
            SettingsCategory.PLAYBACK -> {
                InfoLine(tr(language, "settings_active_profile"), profileLabel(settings.profile))
                SwitchRow(
                    title = tr(language, "settings_autoplay"),
                    description = tr(language, "settings_autoplay_desc"),
                    checked = settings.autoplay,
                    language = language
                ) { update(settings.copy(autoplay = it)) }
                SwitchRow(
                    title = tr(language, "settings_keep_screen"),
                    description = tr(language, "settings_keep_screen_desc"),
                    checked = settings.keepScreenOn,
                    language = language
                ) { update(settings.copy(keepScreenOn = it)) }
                Text(tr(language, "settings_image"), color = AptvColors.Turquoise, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                val deviceProfile = remember { VideoEnhancementEngine.detectDevice(context) }
                ChoiceRow(
                    selected = settings.videoEnhancementMode == VideoEnhancementMode.STANDARD,
                    title = tr(language, "settings_standard"),
                    description = tr(language, "settings_standard_desc")
                ) {
                    val next = settings.copy(videoEnhancementMode = VideoEnhancementMode.STANDARD)
                    update(next)
                    VideoEnhancementEngine.apply(context, VideoEnhancementMode.STANDARD)
                }
                ChoiceRow(
                    selected = settings.videoEnhancementMode == VideoEnhancementMode.ENHANCED,
                    title = tr(language, "settings_enhanced_gpu"),
                    description = tr(language, "settings_gpu_desc")
                ) {
                    if (deviceProfile.supportsGpuEffects) {
                        val next = settings.copy(videoEnhancementMode = VideoEnhancementMode.ENHANCED)
                        update(next)
                        if (!VideoEnhancementEngine.apply(context, VideoEnhancementMode.ENHANCED)) {
                            val fallback = next.copy(videoEnhancementMode = VideoEnhancementMode.STANDARD)
                            update(fallback)
                        }
                    }
                }
                InfoLine(tr(language, "settings_gpu_compat"), if (deviceProfile.supportsGpuEffects) tr(language, "settings_compatible") else tr(language, "settings_limited"))
                Note(deviceProfile.reason)
                Note(tr(language, "settings_ai_note"))
                Note(tr(language, "settings_quality_note"))
            }

            SettingsCategory.BUFFER -> {
                PlaybackProfile.values().forEach { profile ->
                    ChoiceRow(
                        selected = settings.profile == profile,
                        title = profileLabelLocalized(profile, language),
                        description = profileDescriptionLocalized(profile, language)
                    ) { update(settings.copy(profile = profile)) }
                }
                val config = remember(settings.profile) {
                    BufferProfiles.configFor(settings.profile, context)
                }
                InfoLine(tr(language, "settings_buffer_min"), seconds(config.minBufferMs))
                InfoLine(tr(language, "settings_buffer_max"), seconds(config.maxBufferMs))
                InfoLine(tr(language, "settings_before_start"), seconds(config.startPlaybackMs))
                InfoLine(tr(language, "settings_after_interrupt"), seconds(config.afterRebufferMs))
                SwitchRow(
                    title = tr(language, "settings_live_delay"),
                    description = tr(language, "settings_live_delay_desc"),
                    checked = settings.liveDelayEnabled,
                    language = language
                ) { update(settings.copy(liveDelayEnabled = it)) }
                SwitchRow(
                    title = tr(language, "settings_reconnect"),
                    description = tr(language, "settings_reconnect_desc"),
                    checked = settings.automaticReconnect,
                    language = language
                ) { update(settings.copy(automaticReconnect = it)) }
                InfoLine(tr(language, "settings_quality"), tr(language, "settings_auto"))
                InfoLine(tr(language, "settings_network_adaptation"), tr(language, "settings_enabled"))
                Note(tr(language, "settings_buffer_note"))
                Note(tr(language, "settings_profile_note"))
            }

            SettingsCategory.BROWSER -> {
                SwitchRow(
                    title = tr(language, "settings_save_history"),
                    description = tr(language, "settings_save_history_desc"),
                    checked = settings.saveHistory,
                    language = language
                ) { update(settings.copy(saveHistory = it)) }
                Button(
                    onClick = {
                        AppRepository.clearHistory(context)
                        historyCleared = true
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AptvColors.Blue,
                        contentColor = AptvColors.TextMain
                    )
                ) {
                    Text(tr(language, "settings_clear_history"))
                }
                if (historyCleared) {
                    Note(tr(language, "settings_history_cleared"))
                }
                Note(tr(language, "settings_favorites_hint"))
            }

            SettingsCategory.APP -> {
                Text(tr(language, "language"), color = AptvColors.Turquoise, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Note(tr(language, "language_help"))
                AppLanguage.values().forEach { option ->
                    ChoiceRow(
                        selected = language == option,
                        title = option.nativeName,
                        description = if (language == option) tr(language, "language_saved") else option.code.uppercase()
                    ) { onLanguageChange(option) }
                }
                val version = remember {
                    try {
                        context.packageManager
                            .getPackageInfo(context.packageName, 0)
                            .versionName ?: "?"
                    } catch (_: Exception) {
                        "?"
                    }
                }
                InfoLine("APTV — Ultimate Personal Edition", version)
                InfoLine(tr(language, "settings_device"), Build.MANUFACTURER + " " + Build.MODEL)
                InfoLine(tr(language, "settings_android"), Build.VERSION.RELEASE)
                Text(tr(language, "settings_github_diagnostics"), color = AptvColors.Turquoise, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    tr(language, "settings_github_help"),
                    color = AptvColors.TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
                OutlinedTextField(
                    value = githubToken,
                    onValueChange = { githubToken = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr(language, "settings_github_token")) },
                    placeholder = { Text("github_pat_…") },
                    singleLine = true
                )
                Button(
                    onClick = {
                        githubReportStatus = if (GitHubDiagnosticsReporter.saveToken(context, githubToken.trim())) {
                            githubToken = ""
                            "Jeton enregistré de manière chiffrée. Les rapports en attente sont envoyés automatiquement."
                        } else {
                            "Enregistrement impossible. Vérifie le jeton et réessaie."
                        }
                    },
                    enabled = githubToken.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AptvColors.Blue,
                        contentColor = AptvColors.TextMain
                    )
                ) { Text(tr(language, "settings_save_enable")) }
                if (githubReportStatus.isNotBlank()) Note(githubReportStatus)
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        color = AptvColors.TextMuted,
        fontSize = 12.sp,
        lineHeight = 18.sp
    )
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AptvColors.Card)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), color = AptvColors.TextMuted, fontSize = 13.sp, softWrap = true)
        Text(
            value,
            modifier = Modifier.weight(1f),
            color = AptvColors.TextMain,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            softWrap = true
        )
    }
}

@Composable
private fun FocusRow(
    selected: Boolean,
    onClick: () -> Unit,
    semanticRole: Role = Role.Button,
    semanticDescription: String? = null,
    stateLabel: String? = null,
    content: @Composable RowScope.() -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused || selected) AptvColors.CardHigh else AptvColors.Card)
            .border(
                width = if (focused || selected) 2.dp else 0.dp,
                color = when {
                    focused -> AptvColors.Turquoise
                    selected -> AptvColors.Blue
                    else -> Color.Transparent
                },
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .semantics {
                role = semanticRole
                if (semanticDescription != null) contentDescription = semanticDescription
                if (semanticRole == Role.Switch && stateLabel != null) stateDescription = stateLabel
            }
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun ChoiceRow(
    selected: Boolean,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    FocusRow(selected = selected, onClick = onClick) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(title, color = AptvColors.TextMain, fontWeight = FontWeight.Medium)
            Text(description, color = AptvColors.TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    language: AppLanguage,
    onChange: (Boolean) -> Unit
) {
    FocusRow(
        selected = checked,
        onClick = { onChange(!checked) },
        semanticRole = Role.Switch,
        semanticDescription = title,
        stateLabel = if (checked) tr(language, "settings_enabled") else tr(language, "settings_disabled")
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = AptvColors.TextMain, fontWeight = FontWeight.Medium)
            Text(description, color = AptvColors.TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun CategoryItem(
    label: String,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                when {
                    selected -> AptvColors.Blue
                    focused -> AptvColors.CardHigh
                    else -> Color.Transparent
                }
            )
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) AptvColors.Turquoise else Color.Transparent,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = label; role = Role.Button; stateDescription = if (selected) "Selected" else "Not selected" }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Text(
            text = label,
            color = if (selected) AptvColors.TextMain else AptvColors.TextMuted,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
