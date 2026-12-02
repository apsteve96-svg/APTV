package com.aptv.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class BrowserEntry(
    val title: String,
    val url: String,
    val timestamp: Long
)

object AppRepository {

    private const val PREFS = "aptv_local_data"
    private const val HISTORY = "browser_history"
    private const val FAVORITES = "browser_favorites"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun isWebUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) ||
            url.startsWith("http://", ignoreCase = true)

    fun addHistory(context: Context, title: String, url: String) {
        if (!isWebUrl(url)) return

        val entries = getHistory(context)
            .filterNot { it.url == url }
            .toMutableList()

        entries.add(
            0,
            BrowserEntry(
                title = title.ifBlank { url },
                url = url,
                timestamp = System.currentTimeMillis()
            )
        )

        val array = JSONArray()

        entries.take(100).forEach {
            array.put(
                JSONObject().apply {
                    put("title", it.title)
                    put("url", it.url)
                    put("timestamp", it.timestamp)
                }
            )
        }

        prefs(context).edit()
            .putString(HISTORY, array.toString())
            .apply()
    }

    fun getHistory(context: Context): List<BrowserEntry> {
        val raw = prefs(context).getString(HISTORY, "[]") ?: "[]"

        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    add(
                        BrowserEntry(
                            item.optString("title"),
                            item.optString("url"),
                            item.optLong("timestamp")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clearHistory(context: Context) {
        prefs(context).edit().remove(HISTORY).apply()
    }

    fun addFavorite(context: Context, title: String, url: String) {
        if (!isWebUrl(url)) return

        val entries = getFavorites(context)
            .filterNot { it.url == url }
            .toMutableList()

        entries.add(
            0,
            BrowserEntry(title.ifBlank { url }, url, System.currentTimeMillis())
        )

        saveEntries(context, FAVORITES, entries)
    }

    fun removeFavorite(context: Context, url: String) {
        saveEntries(
            context,
            FAVORITES,
            getFavorites(context).filterNot { it.url == url }
        )
    }

    fun getFavorites(context: Context): List<BrowserEntry> =
        readEntries(context, FAVORITES)

    private fun saveEntries(
        context: Context,
        key: String,
        entries: List<BrowserEntry>
    ) {
        val array = JSONArray()

        entries.take(200).forEach {
            array.put(
                JSONObject().apply {
                    put("title", it.title)
                    put("url", it.url)
                    put("timestamp", it.timestamp)
                }
            )
        }

        prefs(context).edit().putString(key, array.toString()).apply()
    }

    private fun readEntries(
        context: Context,
        key: String
    ): List<BrowserEntry> {
        val raw = prefs(context).getString(key, "[]") ?: "[]"

        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    add(
                        BrowserEntry(
                            item.optString("title"),
                            item.optString("url"),
                            item.optLong("timestamp")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
