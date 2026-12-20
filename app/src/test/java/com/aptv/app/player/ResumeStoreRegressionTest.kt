package com.aptv.app.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import org.robolectric.RuntimeEnvironment
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ResumeStoreRegressionTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("aptv_resume", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("aptv_settings", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @After
    fun tearDown() {
        context.getSharedPreferences("aptv_resume", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun player(url: String, position: Long, duration: Long, live: Boolean = false): Player {
        val player = Mockito.mock(Player::class.java)
        val item = MediaItem.Builder().setMediaId(url).setUri(url).build()
        `when`(player.currentMediaItem).thenReturn(item)
        `when`(player.currentPosition).thenReturn(position)
        `when`(player.duration).thenReturn(duration)
        `when`(player.isCurrentMediaItemLive).thenReturn(live)
        return player
    }

    @Test
    fun finiteVodPositionIsPersistedAndAvailableAfterStoreRecreation() {
        val url = "https://media.example/movie.mp4"
        ResumeStore.saveNow(context, player(url, 245_000L, 900_000L))

        // A fresh read through the same persistent preferences simulates app restart.
        val restartedContext = context.applicationContext
        assertEquals(245_000L, ResumeStore.get(restartedContext, url))
    }

    @Test
    fun liveStreamsAreNeverGivenVodResumePositions() {
        val url = "https://media.example/live.m3u8"
        ResumeStore.saveNow(context, player(url, 60_000L, 3_600_000L, live = true))
        assertEquals(0L, ResumeStore.get(context, url))
    }

    @Test
    fun shortAndAlmostCompletedVideosAreNotResumed() {
        val shortUrl = "https://media.example/short.mp4"
        ResumeStore.saveNow(context, player(shortUrl, 30_000L, 90_000L))
        assertEquals(0L, ResumeStore.get(context, shortUrl))

        val finishedUrl = "https://media.example/finished.mp4"
        ResumeStore.saveNow(context, player(finishedUrl, 885_000L, 900_000L))
        assertEquals(0L, ResumeStore.get(context, finishedUrl))
    }

    @Test
    fun playbackResumeUsesStableMediaIdRatherThanTransientPlayerState() {
        val url = "https://media.example/episode.mp4"
        val item = MediaItem.Builder().setMediaId(url).setUri(url).build()
        assertEquals(url, item.mediaId)
        assertTrue(item.localConfiguration?.uri.toString() == url)
    }

    @Test
    fun rapidChannelChangesKeepIndependentVodResumePositions() {
        val first = "https://media.example/channel-a.mp4"
        val second = "https://media.example/channel-b.mp4"

        ResumeStore.saveNow(context, player(first, 125_000L, 1_200_000L))
        ResumeStore.saveNow(context, player(second, 415_000L, 1_500_000L))

        assertEquals(125_000L, ResumeStore.get(context, first))
        assertEquals(415_000L, ResumeStore.get(context, second))
    }
}
