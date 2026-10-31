package com.aptv.app.settings

import android.content.Context

enum class PlaybackProfile {
    STABLE,
    DIRECT,
    ECONOMY
}

data class APTVSettings(
    val profile: PlaybackProfile = PlaybackProfile.STABLE,
    val autoplay: Boolean = false,
    val saveHistory: Boolean = true,
    val hardwareAcceleration: Boolean = true,
    val keepScreenOn: Boolean = true
)

object SettingsRepository {

    private const val PREFS = "aptv_settings"

    fun load(context: Context): APTVSettings {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        val profile = try {
            PlaybackProfile.valueOf(
                prefs.getString("profile", "STABLE") ?: "STABLE"
            )
        } catch (_: Exception) {
            PlaybackProfile.STABLE
        }

        return APTVSettings(
            profile = profile,
            autoplay = prefs.getBoolean("autoplay", false),
            saveHistory = prefs.getBoolean("save_history", true),
            hardwareAcceleration = prefs.getBoolean("hardware", true),
            keepScreenOn = prefs.getBoolean("keep_screen_on", true)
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
            .apply()
    }
}
