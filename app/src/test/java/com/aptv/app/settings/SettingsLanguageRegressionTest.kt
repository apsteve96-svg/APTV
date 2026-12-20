package com.aptv.app.settings

import com.aptv.app.i18n.AppLanguage
import com.aptv.app.i18n.AppLanguageRepository
import com.aptv.app.i18n.tr
import com.aptv.app.i18n.isRightToLeft
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsLanguageRegressionTest {
    private val context = RuntimeEnvironment.getApplication()

    @Before fun clearPrefs() {
        context.getSharedPreferences("aptv_settings", 0).edit().clear().commit()
        context.getSharedPreferences("aptv_language", 0).edit().clear().commit()
    }

    @Test fun legacyDirectProfileMigratesToFastStart() {
        context.getSharedPreferences("aptv_settings", 0).edit().putString("profile", "DIRECT").commit()
        assertEquals(PlaybackProfile.FAST_START, SettingsRepository.load(context).profile)
    }

    @Test fun invalidSettingsFallBackSafelyAndLiveOffsetIsClamped() {
        context.getSharedPreferences("aptv_settings", 0).edit()
            .putString("profile", "UNKNOWN_PROFILE")
            .putString("video_enhancement_mode", "UNKNOWN_MODE")
            .putLong("live_target_offset_ms", 999_999L)
            .commit()

        val settings = SettingsRepository.load(context)
        assertEquals(PlaybackProfile.AUTO, settings.profile)
        assertEquals(VideoEnhancementMode.STANDARD, settings.videoEnhancementMode)
        assertEquals(120_000L, settings.liveTargetOffsetMs)
    }

    @Test fun settingsRoundTripPreservesUserChoices() {
        val expected = APTVSettings(
            profile = PlaybackProfile.ECONOMY,
            autoplay = true,
            saveHistory = false,
            hardwareAcceleration = false,
            keepScreenOn = false,
            videoEnhancementMode = VideoEnhancementMode.ENHANCED,
            liveDelayEnabled = false,
            liveTargetOffsetMs = 45_000L,
            automaticReconnect = false
        )
        SettingsRepository.save(context, expected)
        assertEquals(expected, SettingsRepository.load(context))
    }

    @Test fun languageCodesAndTranslationsHaveSafeFallbacks() {
        assertEquals(AppLanguage.FRENCH, AppLanguage.fromCode("xx"))
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromCode("ar"))
        assertEquals("Home", tr(AppLanguage.ENGLISH, "home"))
        assertEquals("unknown_key", tr(AppLanguage.FRENCH, "unknown_key"))

        AppLanguageRepository.save(context, AppLanguage.PORTUGUESE)
        assertEquals(AppLanguage.PORTUGUESE, AppLanguageRepository.load(context))
    }
    @Test fun epgAndSettingsTranslationsExistForAllFiveLanguages() {
        val keys = listOf(
            "epg_title", "epg_intro", "epg_source_name", "epg_url", "epg_add_refresh",
            "epg_sources_saved", "edit", "delete", "epg_current_7days", "epg_all_history",
            "epg_search", "epg_filter_channel", "epg_no_match", "epg_live", "epg_progress",
            "settings_active_profile", "settings_autoplay", "settings_keep_screen",
            "settings_reconnect", "settings_clear_history", "settings_device",
            "settings_github_diagnostics", "show_more_channels", "show_more_programmes",
            "tv_remote_hint", "mobile_hint", "live_intro", "catalogue_intro", "freetv_world_only",
            "country_code_label", "load_world", "add_playlist", "playlist_url", "playlist_name",
            "save_playlist", "saved_playlists", "network_receiver", "receiver_intro",
            "receiver_address", "import_bouquets", "retry_playback", "library_saved_hint",
            "settings_ai_note", "settings_quality_note", "settings_quality", "settings_auto",
            "settings_network_adaptation", "settings_enabled", "settings_buffer_note",
            "settings_profile_note", "settings_github_help", "cast", "epg_download",
            "epg_results_count", "epg_library_count", "settings_disabled", "settings_standard",
            "settings_enhanced_gpu", "settings_profile_auto", "settings_profile_stable",
            "settings_profile_fast", "settings_profile_low_latency", "settings_profile_economy",
            "settings_profile_auto_desc", "settings_profile_stable_desc", "settings_profile_fast_desc",
            "settings_profile_latency_desc", "settings_profile_economy_desc",
            "settings_live_delay_desc", "settings_save_history_desc", "add_favorite",
            "remove_favorite", "play_channel", "availability_label", "available", "offline",
            "protected", "check_status", "availability_probe"
        )
        assertTrue(AppLanguage.ARABIC.isRightToLeft())
        assertFalse(AppLanguage.FRENCH.isRightToLeft())
        assertFalse(AppLanguage.ENGLISH.isRightToLeft())
        AppLanguage.values().forEach { language ->
            keys.forEach { key ->
                assertNotEquals("Missing ${language.code} translation for $key", key, tr(language, key))
            }
        }
    }

}
