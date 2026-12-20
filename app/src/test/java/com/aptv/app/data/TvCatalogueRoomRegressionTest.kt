package com.aptv.app.data

import com.aptv.app.ui.LiveChannel
import com.aptv.app.ui.LiveTvStore
import com.aptv.app.ui.SavedTvPlaylist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlinx.coroutines.runBlocking

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TvCatalogueRoomRegressionTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test fun roomTransactionsReplaceLibrariesAndBackupRestoresAllMetadata() {
        val prefs = context.getSharedPreferences("aptv_live_tv", 0)
        prefs.edit().clear().commit()
        TvCatalogueRepository.writePlaylists(context, emptyList())
        val channel = LiveChannel(
            name = "Benin TV", url = "https://cdn.example/bj.m3u8",
            group = "Actualités", tvgId = "benin.tv", source = "IPTV-ORG",
            countryCode = "BJ", countryName = "Bénin", regionNames = listOf("Afrique"),
            categoryNames = listOf("News"), languageCodes = listOf("fra")
        )
        TvCatalogueRepository.write(context, "library_channels", listOf(channel))
        TvCatalogueRepository.write(context, "library_favorites", listOf(channel))
        prefs.edit().putString("library_playlists", """[{"name":"Afrique","url":"https://example.org/list.m3u"}]""").putBoolean("room_playlists_migrated", false).commit()

        val backup = TvCatalogueRepository.exportBackup(context)
        assertTrue(backup.contains("aptv-tv-backup"))

        TvCatalogueRepository.write(context, "library_channels", emptyList())
        TvCatalogueRepository.write(context, "library_favorites", emptyList())
        assertTrue(TvCatalogueRepository.read(context, "library_channels").isEmpty())

        val restored = TvCatalogueRepository.restoreBackup(context, backup)
        assertEquals(2, restored)
        assertEquals(listOf(channel), TvCatalogueRepository.read(context, "library_channels"))
        assertEquals(listOf(channel), TvCatalogueRepository.read(context, "library_favorites"))
        assertEquals(listOf(SavedTvPlaylist("Afrique", "https://example.org/list.m3u")), TvCatalogueRepository.readPlaylists(context))
    }
}
