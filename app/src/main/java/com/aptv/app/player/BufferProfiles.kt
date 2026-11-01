package com.aptv.app.player

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import androidx.media3.exoplayer.DefaultLoadControl
import com.aptv.app.settings.PlaybackProfile

object BufferProfiles {

    data class Config(
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val startPlaybackMs: Int,
        val afterRebufferMs: Int
    )

    private val STABLE = Config(20_000, 60_000, 2_500, 5_000)
    private val FAST = Config(5_000, 15_000, 1_000, 3_000)
    private val LOW_LATENCY = Config(3_000, 10_000, 500, 1_500)
    private val ECONOMY = Config(10_000, 30_000, 2_500, 5_000)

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
            if (am.isLowRamDevice) {
                ECONOMY
            } else {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val network = cm.activeNetwork
                val caps = if (network != null) cm.getNetworkCapabilities(network) else null
                val downKbps = caps?.linkDownstreamBandwidthKbps ?: 0
                if (downKbps >= 30_000) FAST else STABLE
            }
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
