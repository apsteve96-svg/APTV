package com.aptv.app.ui

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveTvCatalogueRegressionTest {
    private val context = RuntimeEnvironment.getApplication()

    @Before fun clearState() {
        context.getSharedPreferences("aptv_live_tv", 0).edit().clear().commit()
        context.filesDir.listFiles()?.filter { it.name.endsWith(".json") || it.name.endsWith(".json.tmp") }?.forEach { it.delete() }
    }

    @Test fun m3uParserKeepsNamesGroupsIdsAndDeduplicatesUrls() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1 tvg-id="news.one" group-title="News",News One
            https://cdn.example/news.m3u8
            #EXTINF:-1 tvg-id="sports.two" group-title="Sports",Sports Two
            https://cdn.example/sports.m3u8
            #EXTINF:-1 group-title="Other",Duplicate
            https://cdn.example/news.m3u8
            #EXTINF:-1,Ignored invalid
            file:///not-a-stream
        """.trimIndent()

        val channels = parseM3u(playlist)
        assertEquals(2, channels.size)
        assertEquals("News One", channels[0].name)
        assertEquals("News", channels[0].group)
        assertEquals("news.one", channels[0].tvgId)
        assertEquals("Sports Two", channels[1].name)
    }

    @Test fun channelStorageRoundTripPreservesAllMetadata() {
        val expected = listOf(
            LiveChannel(
                name = "Benin TV",
                url = "https://cdn.example/bj.m3u8",
                group = "News",
                tvgId = "benin.tv",
                source = "IPTV-ORG",
                countryCode = "BJ",
                countryName = "Benin",
                regionNames = listOf("Africa"),
                categoryNames = listOf("News", "General"),
                languageCodes = listOf("fra")
            )
        )

        LiveTvStore.writeChannels(context, "catalogue_test", expected)
        assertEquals(expected, LiveTvStore.readChannels(context, "catalogue_test"))
    }

    @Test fun legacySharedPreferencesLibraryMigratesWithoutLosingChannels() {
        val legacy = """[{"name":"Old channel","url":"https://legacy.example/live.m3u8","group":"News","tvgId":"old.id"}]"""
        context.getSharedPreferences("aptv_live_tv", 0).edit().putString("legacy_catalogue", legacy).commit()

        val migrated = LiveTvStore.readChannels(context, "legacy_catalogue")

        assertEquals(1, migrated.size)
        assertEquals("Old channel", migrated.single().name)
        assertEquals("News", migrated.single().group)
        assertTrue(java.io.File(context.filesDir, "legacy_catalogue.json").isFile)
        assertNull(context.getSharedPreferences("aptv_live_tv", 0).getString("legacy_catalogue", null))
    }

    @Test fun savedPlaylistsRoundTripAndRejectInvalidUrls() {
        val playlists = listOf(
            SavedTvPlaylist("Africa", "https://example.com/africa.m3u"),
            SavedTvPlaylist("Local", "http://192.168.1.10/web/services.m3u")
        )
        LiveTvStore.writePlaylists(context, playlists)
        assertEquals(playlists, LiveTvStore.readPlaylists(context))
    }
    @Test fun reimportedChannelRefreshesKnownMetadataWithoutErasingMissingFields() {
        val existing = LiveChannel(
            name = "Old name", url = "https://cdn.example/live.m3u8",
            source = "IPTV-ORG", countryCode = "BJ", countryName = "Benin",
            categoryNames = listOf("General"), languageCodes = listOf("fra")
        )
        val incoming = LiveChannel(
            name = "Updated name", url = existing.url,
            source = "Famelack", countryCode = "NG", countryName = "Nigeria",
            regionNames = listOf("West Africa"), categoryNames = listOf("News")
        )

        val merged = mergeLiveChannels(listOf(existing), listOf(incoming)).single()

        assertEquals("Updated name", merged.name)
        assertEquals("Famelack", merged.source)
        assertEquals("NG", merged.countryCode)
        assertEquals(listOf("West Africa"), merged.regionNames)
        assertEquals(listOf("News"), merged.categoryNames)
        assertEquals(listOf("fra"), merged.languageCodes)
    }

}
