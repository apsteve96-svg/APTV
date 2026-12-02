package com.aptv.app.player

import android.app.ActivityManager
import android.content.Context
import androidx.media3.exoplayer.DefaultLoadControl
import com.aptv.app.settings.PlaybackProfile

object BufferProfiles {

    data class Config(
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val startPlaybackMs: Int,
        val afterRebufferMs: Int
    )

    // Conservative defaults favor uninterrupted playback over aggressive startup.
    private val STABLE = Config(25_000, 90_000, 2_500, 6_000)
    private val FAST = Config(8_000, 30_000, 1_500, 4_000)
    private val LOW_LATENCY = Config(3_000, 12_000, 750, 2_000)
    private val ECONOMY = Config(12_000, 45_000, 3_000, 6_000)

    fun configFor(profile: PlaybackProfile, context: Context? = null): Config =
        when (profile) {
            PlaybackProfile.AUTO -> autoConfig(context)
            PlaybackProfile.STABLE -> STABLE
            PlaybackProfile.FAST_START -> FAST
            PlaybackProfile.LOW_LATENCY -> LOW_LATENCY
            PlaybackProfile.ECONOMY -> ECONOMY
        }

    private fun autoConfig(context: Context?): Config {
        if (context == null) return STABLE
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            if (am.isLowRamDevice) ECONOMY else STABLE
        } catch (_: Exception) {
            STABLE
        }
    }

    fun createLoadControl(
        profile: PlaybackProfile,
        context: Context? = null
    ): DefaultLoadControl {
        val c = configFor(profile, context)
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                c.minBufferMs,
                c.maxBufferMs,
                c.startPlaybackMs,
                c.afterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
    }
}
