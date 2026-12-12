package com.aptv.app.settings

import android.content.Context

enum class VideoEnhancementMode { STANDARD, ENHANCED, AI_EXPERIMENTAL }

enum class PlaybackProfile {
    AUTO,
    STABLE,
    FAST_START,
    LOW_LATENCY,
    ECONOMY
}

data class APTVSettings(
    val profile: PlaybackProfile = PlaybackProfile.AUTO,
    val autoplay: Boolean = false,
    val saveHistory: Boolean = true,
    val hardwareAcceleration: Boolean = true,
    val keepScreenOn: Boolean = true,
    val videoEnhancementMode: VideoEnhancementMode = VideoEnhancementMode.STANDARD,
    val liveDelayEnabled: Boolean = true,
    val liveTargetOffsetMs: Long = 30_000L,
    val automaticQuality: Boolean = true,
    val adaptiveNetwork: Boolean = true,
    val automaticReconnect: Boolean = true
)

fun profileLabel(profile: PlaybackProfile): String = when (profile) {
    PlaybackProfile.AUTO -> "Auto (recommandé)"
    PlaybackProfile.STABLE -> "Stable Buffer"
    PlaybackProfile.FAST_START -> "Fast Start"
    PlaybackProfile.LOW_LATENCY -> "Low Latency"
    PlaybackProfile.ECONOMY -> "Économie"
}

fun profileDescription(profile: PlaybackProfile): String = when (profile) {
    PlaybackProfile.AUTO ->
        "Choisit au démarrage selon la mémoire de l'appareil et le débit estimé par Android."
    PlaybackProfile.STABLE ->
        "Grande réserve de données pour réduire les interruptions."
    PlaybackProfile.FAST_START ->
        "Démarrage rapide, réseau stable recommandé."
    PlaybackProfile.LOW_LATENCY ->
        "Délai réduit sur les flux en direct compatibles, plus sensible aux coupures."
    PlaybackProfile.ECONOMY ->
        "Tampon léger pour les appareils modestes."
}

object SettingsRepository {

    private const val PREFS = "aptv_settings"

    fun load(context: Context): APTVSettings {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        val raw = prefs.getString("profile", "AUTO") ?: "AUTO"
        val profile = if (raw == "DIRECT") {
            PlaybackProfile.FAST_START
        } else {
            try {
                PlaybackProfile.valueOf(raw)
            } catch (_: Exception) {
                PlaybackProfile.AUTO
            }
        }

        return APTVSettings(
            profile = profile,
            autoplay = prefs.getBoolean("autoplay", false),
            saveHistory = prefs.getBoolean("save_history", true),
            hardwareAcceleration = prefs.getBoolean("hardware", true),
            keepScreenOn = prefs.getBoolean("keep_screen_on", true),
            videoEnhancementMode = try {
                VideoEnhancementMode.valueOf(prefs.getString("video_enhancement_mode", "STANDARD") ?: "STANDARD")
            } catch (_: Exception) {
                VideoEnhancementMode.STANDARD
            },
            liveDelayEnabled = prefs.getBoolean("live_delay_enabled", true),
            liveTargetOffsetMs = prefs.getLong("live_target_offset_ms", 30_000L).coerceIn(0L, 120_000L),
            automaticQuality = prefs.getBoolean("automatic_quality", true),
            adaptiveNetwork = prefs.getBoolean("adaptive_network", true),
            automaticReconnect = prefs.getBoolean("automatic_reconnect", true)
        )
    }

    fun save(context: Context, settings: APTVSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("profile", settings.profile.name)
            .putBoolean("autoplay", settings.autoplay)
            .putBoolean("save_history", settings.saveHistory)
            .putBoolean("hardware", settings.hardwareAcceleration)
            .putBoolean("keep_screen_on", settings.keepScreenOn)
            .putString("video_enhancement_mode", settings.videoEnhancementMode.name)
            .putBoolean("live_delay_enabled", settings.liveDelayEnabled)
            .putLong("live_target_offset_ms", settings.liveTargetOffsetMs)
            .putBoolean("automatic_quality", settings.automaticQuality)
            .putBoolean("adaptive_network", settings.adaptiveNetwork)
            .putBoolean("automatic_reconnect", settings.automaticReconnect)
            .apply()
    }
}
