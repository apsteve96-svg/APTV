package com.aptv.app.data

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppRepositoryRegressionTest {
    private val context = RuntimeEnvironment.getApplication()

    @Before fun clearPrefs() {
        context.getSharedPreferences("aptv_local_data", 0).edit().clear().commit()
    }

    @After fun cleanUp() = clearPrefs()

    @Test fun historyRejectsNonWebUrlsAndKeepsNewestUniqueEntries() {
        AppRepository.addHistory(context, "Bad", "file:///movie.mp4")
        assertTrue(AppRepository.getHistory(context).isEmpty())

        AppRepository.addHistory(context, "First", "https://example.com/one")
        AppRepository.addHistory(context, "Second", "https://example.com/two")
        AppRepository.addHistory(context, "Updated first", "https://example.com/one")

        val history = AppRepository.getHistory(context)
        assertEquals(2, history.size)
        assertEquals("https://example.com/one", history.first().url)
        assertEquals("Updated first", history.first().title)
    }

    @Test fun historyIsCappedAtOneHundredAndCanBeCleared() {
        repeat(125) { index ->
            AppRepository.addHistory(context, "Video $index", "https://example.com/$index")
        }
        assertEquals(100, AppRepository.getHistory(context).size)
        AppRepository.clearHistory(context)
        assertTrue(AppRepository.getHistory(context).isEmpty())
    }

    @Test fun favoritesAreUniqueAndCanBeRemoved() {
        AppRepository.addFavorite(context, "Bad", "javascript:alert(1)")
        assertTrue(AppRepository.getFavorites(context).isEmpty())

        AppRepository.addFavorite(context, "One", "https://example.com")
        AppRepository.addFavorite(context, "Updated", "https://example.com")
        assertEquals(1, AppRepository.getFavorites(context).size)
        assertEquals("Updated", AppRepository.getFavorites(context).single().title)

        AppRepository.removeFavorite(context, "https://example.com")
        assertTrue(AppRepository.getFavorites(context).isEmpty())
    }
}
