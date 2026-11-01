package com.aptv.app.player

import androidx.media3.exoplayer.DefaultLoadControl
import com.aptv.app.settings.PlaybackProfile

object BufferProfiles {

    data class Config(
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val startPlaybackMs: Int,
        val afterRebufferMs: Int
    )

    fun configFor(profile: PlaybackProfile): Config = when (profile) {
        PlaybackProfile.STABLE -> Config(20_000, 60_000, 2_500, 5_000)
        PlaybackProfile.DIRECT -> Config(5_000, 15_000, 1_000, 5_000)
        PlaybackProfile.ECONOMY -> Config(10_000, 30_000, 2_500, 5_000)
    }

    fun createLoadControl(profile: PlaybackProfile): DefaultLoadControl {
        val c = configFor(profile)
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
