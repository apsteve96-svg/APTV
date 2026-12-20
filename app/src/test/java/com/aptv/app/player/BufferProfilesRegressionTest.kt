package com.aptv.app.player

import com.aptv.app.settings.PlaybackProfile
import org.junit.Assert.*
import org.junit.Test

class BufferProfilesRegressionTest {
    @Test fun everyPlaybackProfileHasValidBufferOrdering() {
        PlaybackProfile.values().forEach { profile ->
            val config = BufferProfiles.configFor(profile)
            assertTrue("$profile min buffer", config.minBufferMs > 0)
            assertTrue("$profile max buffer", config.maxBufferMs >= config.minBufferMs)
            assertTrue("$profile startup buffer", config.startPlaybackMs in 0..config.maxBufferMs)
            assertTrue("$profile rebuffer", config.afterRebufferMs in 0..config.maxBufferMs)
        }
    }

    @Test fun automaticProfileWithoutContextUsesStableFallback() {
        assertEquals(
            BufferProfiles.configFor(PlaybackProfile.STABLE),
            BufferProfiles.configFor(PlaybackProfile.AUTO, null)
        )
    }

    @Test fun namedProfilesKeepTheirExpectedTradeoffs() {
        val stable = BufferProfiles.configFor(PlaybackProfile.STABLE)
        val fast = BufferProfiles.configFor(PlaybackProfile.FAST_START)
        val lowLatency = BufferProfiles.configFor(PlaybackProfile.LOW_LATENCY)
        val economy = BufferProfiles.configFor(PlaybackProfile.ECONOMY)

        assertTrue(fast.startPlaybackMs < stable.startPlaybackMs)
        assertTrue(lowLatency.startPlaybackMs < fast.startPlaybackMs)
        assertTrue(economy.maxBufferMs < stable.maxBufferMs)
    }
}
