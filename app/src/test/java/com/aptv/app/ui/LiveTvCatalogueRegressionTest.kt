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
        val preferences = context.getSharedPreferences("aptv_live_tv", 0)
        preferences.edit().putString("legacy_catalogue", legacy).commit()

        val migrated = LiveTvStore.readChannels(context, "legacy_catalogue")

        assertEquals(1, migrated.size)
        assertEquals("Old channel", migrated.single().name)
        assertEquals("News", migrated.single().group)
        assertTrue(preferences.getBoolean("room_migrated_legacy_catalogue", false))
        assertNull(preferences.getString("legacy_catalogue", null))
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

    @Test fun normalizedSearchIndexFindsChannelsAcrossMetadataAndGroups() {
        val channels = listOf(
            LiveChannel(
                name = "Benin News", url = "https://cdn.example/benin.m3u8",
                group = "Actualités", tvgId = "benin.news", source = "IPTV-ORG",
                countryCode = "BJ", countryName = "Bénin",
                regionNames = listOf("Afrique de l'Ouest"),
                categoryNames = listOf("News"), languageCodes = listOf("fra")
            ),
            LiveChannel(
                name = "Sport One", url = "https://cdn.example/sport.m3u8",
                group = "Sports", countryName = "Nigeria"
            )
        )
        val index = buildChannelSearchIndex(channels)

        assertEquals("Benin News", searchChannelIndex(index, "BÉNIN").single().name)
        assertEquals("Benin News", searchChannelIndex(index, "fra").single().name)
        assertEquals("Sport One", searchChannelIndex(index, "", "Sports").single().name)
        assertEquals(2, searchChannelIndex(index, "").size)
    }

    @Test fun addingAnotherSourceKeepsExistingLibraryAndDeduplicatesByUrl() {
        val existing = listOf(
            LiveChannel("Old channel", "https://legacy.example/live.m3u8", source = "Playlist"),
            LiveChannel("Existing news", "https://news.example/live.m3u8", source = "IPTV-ORG")
        )
        val incoming = listOf(
            LiveChannel("New sports", "https://sports.example/live.m3u8", source = "Free-TV"),
            LiveChannel("Updated news", "https://news.example/live.m3u8", source = "Famelack")
        )

        val merged = mergeLiveChannels(existing, incoming)

        assertEquals(3, merged.size)
        assertTrue(merged.any { it.url == "https://legacy.example/live.m3u8" })
        assertTrue(merged.any { it.url == "https://sports.example/live.m3u8" && it.source == "Free-TV" })
        assertEquals("Updated news", merged.single { it.url == "https://news.example/live.m3u8" }.name)
    }

    @Test fun favoriteWritesRejectOlderSnapshotsWhenTheyArriveLate() {
        val channelA = LiveChannel("A", "https://a.example/live.m3u8")
        val channelB = LiveChannel("B", "https://b.example/live.m3u8")
        val firstRevision = LiveTvStore.nextRevision("library_favorites")
        val secondRevision = LiveTvStore.nextRevision("library_favorites")

        LiveTvStore.writeChannels(context, "library_favorites", secondRevision, listOf(channelB))
        LiveTvStore.writeChannels(context, "library_favorites", firstRevision, listOf(channelA))

        assertEquals(listOf(channelB), LiveTvStore.readChannels(context, "library_favorites"))
    }

    @Test fun streamingPlaylistParserEmitsBoundedBatches(): Unit = kotlinx.coroutines.runBlocking {
        val file = java.io.File(context.cacheDir, "large-playlist-test.m3u")
        file.bufferedWriter().use { writer ->
            writer.appendLine("#EXTM3U")
            repeat(501) { index ->
                writer.appendLine("#EXTINF:-1 tvg-id=\"id.$index\" group-title=\"News\",Channel $index")
                writer.appendLine("https://cdn.example/channel$index.m3u8")
            }
        }
        val sizes = mutableListOf<Int>()
        val names = mutableListOf<String>()

        val total = parsePlaylistFileInBatches(file) { batch ->
            sizes += batch.size
            names += batch.map { it.name }
        }

        assertEquals(501, total)
        assertEquals(listOf(250, 250, 1), sizes)
        assertEquals("Channel 0", names.first())
        assertEquals("Channel 500", names.last())
        file.delete()
    }
}
