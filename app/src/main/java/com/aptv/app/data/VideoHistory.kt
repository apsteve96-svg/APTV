package com.aptv.app.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

object VideoHistory {

    private const val PREFS = "aptv_video_history"
    private const val KEY = "videos"

    fun add(context: Context, url: String) {
        if (!url.startsWith("http")) return

        val uri = Uri.parse(url)
        val name = uri.lastPathSegment?.takeIf { it.isNotBlank() }
            ?: uri.host
            ?: url

        val entries = get(context)
            .filterNot { it.url == url }
            .toMutableList()
        entries.add(0, BrowserEntry(name, url, System.currentTimeMillis()))

        val array = JSONArray()
        entries.take(30).forEach {
            array.put(
                JSONObject().apply {
                    put("title", it.title)
                    put("url", it.url)
                    put("timestamp", it.timestamp)
                }
            )
        }

        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, array.toString())
            .apply()
    }

    fun get(context: Context): List<BrowserEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "[]") ?: "[]"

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
