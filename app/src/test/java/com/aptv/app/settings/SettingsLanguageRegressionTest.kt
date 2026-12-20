package com.aptv.app.settings

import com.aptv.app.i18n.AppLanguage
import com.aptv.app.i18n.AppLanguageRepository
import com.aptv.app.i18n.tr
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
}
