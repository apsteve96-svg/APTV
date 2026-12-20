package com.aptv.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.withTransaction
import com.aptv.app.ui.LiveChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

@Entity(tableName = "tv_channels", primaryKeys = ["libraryKey", "url"])
internal data class TvChannelEntity(
    val libraryKey: String,
    val url: String,
    val name: String,
    val groupName: String,
    val tvgId: String,
    val source: String,
    val countryCode: String,
    val countryName: String,
    val regionNames: List<String>,
    val categoryNames: List<String>,
    val languageCodes: List<String>
) {
    fun toChannel() = LiveChannel(
        name, url, groupName, tvgId, source, countryCode, countryName,
        regionNames, categoryNames, languageCodes
    )

    companion object {
        fun from(key: String, channel: LiveChannel) = TvChannelEntity(
            key, channel.url, channel.name, channel.group, channel.tvgId, channel.source,
            channel.countryCode, channel.countryName, channel.regionNames,
            channel.categoryNames, channel.languageCodes
        )
    }
}

internal class TvListConverters {
    @TypeConverter fun encode(values: List<String>): String = JSONArray(values).toString()
    @TypeConverter fun decode(raw: String): List<String> = runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).map { array.optString(it) }
    }.getOrDefault(emptyList())
}

@Entity(tableName = "tv_playlists", primaryKeys = ["url"])
internal data class TvPlaylistEntity(val url: String, val name: String)

@Dao
internal interface TvChannelDao {
    @Query("SELECT * FROM tv_channels WHERE libraryKey = :key ORDER BY name COLLATE NOCASE, url")
    suspend fun getAll(key: String): List<TvChannelEntity>

    @Query("SELECT COUNT(*) FROM tv_channels WHERE libraryKey = :key")
    suspend fun count(key: String): Int

    @Query("DELETE FROM tv_channels WHERE libraryKey = :key")
    suspend fun deleteLibrary(key: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(channels: List<TvChannelEntity>)

    @androidx.room.Transaction
    suspend fun replaceLibrary(key: String, channels: List<TvChannelEntity>) {
        deleteLibrary(key)
        if (channels.isNotEmpty()) insertAll(channels)
    }

    @Query("SELECT * FROM tv_playlists ORDER BY name COLLATE NOCASE, url")
    suspend fun getPlaylists(): List<TvPlaylistEntity>

    @Query("DELETE FROM tv_playlists")
    suspend fun deletePlaylists()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylists(playlists: List<TvPlaylistEntity>)

    @androidx.room.Transaction
    suspend fun replacePlaylists(playlists: List<TvPlaylistEntity>) {
        deletePlaylists()
        if (playlists.isNotEmpty()) insertPlaylists(playlists)
    }
}

@Database(entities = [TvChannelEntity::class, TvPlaylistEntity::class], version = 1, exportSchema = true)
@TypeConverters(TvListConverters::class)
internal abstract class TvDatabase : RoomDatabase() {
    abstract fun channels(): TvChannelDao

    companion object {
        @Volatile private var instance: TvDatabase? = null
        fun get(context: Context): TvDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, TvDatabase::class.java, "aptv_tv_catalogue.db"
            ).build().also { instance = it }
        }
    }
}

/**
 * Blocking compatibility facade for the existing UI. All database work is moved
 * to IO; Room transactions make each library replacement atomic.
 */
internal object TvCatalogueRepository {
    private val lock = Any()

    fun read(context: Context, key: String): List<LiveChannel> = runBlocking {
        withContext(Dispatchers.IO) {
            val dao = TvDatabase.get(context).channels()
            val preferences = context.getSharedPreferences("aptv_live_tv", Context.MODE_PRIVATE)
            val marker = "room_migrated_$key"
            if (!preferences.getBoolean(marker, false)) {
                val legacy = readLegacy(context, key)
                dao.replaceLibrary(key, legacy.map { TvChannelEntity.from(key, it) })
                preferences.edit().putBoolean(marker, true).commit()
            }
            dao.getAll(key).map { it.toChannel() }
        }
    }

    fun readPlaylists(context: Context): List<com.aptv.app.ui.SavedTvPlaylist> = runBlocking {
        withContext(Dispatchers.IO) {
            val db = TvDatabase.get(context)
            val prefs = context.getSharedPreferences("aptv_live_tv", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("room_playlists_migrated", false)) {
                val legacy = runCatching {
                    val array = JSONArray(prefs.getString("library_playlists", "[]"))
                    (0 until array.length()).mapNotNull { i ->
                        val item = array.optJSONObject(i) ?: return@mapNotNull null
                        val url = item.optString("url")
                        if (!url.startsWith("http://") && !url.startsWith("https://")) return@mapNotNull null
                        TvPlaylistEntity(url, item.optString("name", "Ma playlist"))
                    }
                }.getOrDefault(emptyList())
                db.channels().replacePlaylists(legacy)
                prefs.edit().putBoolean("room_playlists_migrated", true).commit()
            }
            db.channels().getPlaylists().map { com.aptv.app.ui.SavedTvPlaylist(it.name, it.url) }
        }
    }

    fun writePlaylists(context: Context, playlists: List<com.aptv.app.ui.SavedTvPlaylist>) {
        synchronized(lock) {
            runBlocking {
                withContext(Dispatchers.IO) {
                    TvDatabase.get(context).channels().replacePlaylists(
                        playlists.distinctBy { it.url }.map { TvPlaylistEntity(it.url, it.name) }
                    )
                    context.getSharedPreferences("aptv_live_tv", Context.MODE_PRIVATE)
                        .edit().putBoolean("room_playlists_migrated", true).commit()
                }
            }
        }
    }

    fun write(context: Context, key: String, channels: List<LiveChannel>) {
        // The lock serializes callers before they enter the database transaction.
        synchronized(lock) {
            runBlocking {
                withContext(Dispatchers.IO) {
                    TvDatabase.get(context).channels().replaceLibrary(
                        key, channels.distinctBy { it.url }.map { TvChannelEntity.from(key, it) }
                    )
                    context.getSharedPreferences("aptv_live_tv", Context.MODE_PRIVATE)
                        .edit().putBoolean("room_migrated_$key", true).commit()
                }
            }
        }
    }

    fun exportBackup(context: Context): String {
        listOf("library_channels", "library_favorites", "library_recent").forEach { read(context, it) }
        readPlaylists(context)
        return runBlocking {
        withContext(Dispatchers.IO) {
            val db = TvDatabase.get(context)
            val keys = listOf("library_channels", "library_favorites", "library_recent")
            val root = JSONObject().put("format", "aptv-tv-backup").put("version", 1)
            val libraries = JSONObject()
            keys.forEach { key ->
                val rows = db.channels().getAll(key)
                val array = JSONArray()
                rows.forEach { row ->
                    val c = row.toChannel()
                    array.put(JSONObject().put("name", c.name).put("url", c.url)
                        .put("group", c.group).put("tvgId", c.tvgId).put("source", c.source)
                        .put("countryCode", c.countryCode).put("countryName", c.countryName)
                        .put("regionNames", JSONArray(c.regionNames))
                        .put("categoryNames", JSONArray(c.categoryNames))
                        .put("languageCodes", JSONArray(c.languageCodes)))
                }
                libraries.put(key, array)
            }
            root.put("libraries", libraries)
            val playlistArray = JSONArray()
            db.channels().getPlaylists().forEach { playlist ->
                playlistArray.put(JSONObject().put("name", playlist.name).put("url", playlist.url))
            }
            root.put("playlists", playlistArray.toString())
            root.toString()
        }
        }
    }

    fun restoreBackup(context: Context, raw: String): Int {
        val root = JSONObject(raw)
        require(root.optString("format") == "aptv-tv-backup") { "Fichier de sauvegarde APTV invalide." }
        require(root.optInt("version") == 1) { "Version de sauvegarde non prise en charge." }
        val libraries = root.getJSONObject("libraries")
        val keys = listOf("library_channels", "library_favorites", "library_recent")
        val playlistsRaw = root.optString("playlists", "[]")
        val playlistArray = JSONArray(playlistsRaw)
        val validPlaylists = JSONArray()
        for (i in 0 until playlistArray.length()) {
            val item = playlistArray.optJSONObject(i) ?: continue
            val url = item.optString("url")
            if (url.startsWith("http://") || url.startsWith("https://")) {
                validPlaylists.put(JSONObject().put("name", item.optString("name", "Ma playlist")).put("url", url))
            }
        }
        val parsed = keys.associateWith { key ->
            val array = libraries.optJSONArray(key) ?: JSONArray()
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                val url = item.optString("url")
                if (!url.startsWith("http://") && !url.startsWith("https://")) return@mapNotNull null
                fun strings(name: String) = item.optJSONArray(name)?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
                LiveChannel(item.optString("name", "Chaîne"), url, item.optString("group", "Chaînes"),
                    item.optString("tvgId"), item.optString("source", "Sauvegarde"),
                    item.optString("countryCode"), item.optString("countryName"),
                    strings("regionNames"), strings("categoryNames"), strings("languageCodes"))
            }.distinctBy { it.url }
        }
        synchronized(lock) {
            runBlocking {
                withContext(Dispatchers.IO) {
                    val db = TvDatabase.get(context)
                    val playlistEntities = (0 until validPlaylists.length()).mapNotNull { i ->
                        val item = validPlaylists.optJSONObject(i) ?: return@mapNotNull null
                        TvPlaylistEntity(item.optString("url"), item.optString("name", "Ma playlist"))
                    }
                    db.withTransaction {
                        parsed.forEach { (key, channels) ->
                            db.channels().replaceLibrary(key, channels.map { TvChannelEntity.from(key, it) })
                        }
                        db.channels().replacePlaylists(playlistEntities)
                    }
                    val prefs = context.getSharedPreferences("aptv_live_tv", Context.MODE_PRIVATE)
                    val editor = prefs.edit()
                    keys.forEach { editor.putBoolean("room_migrated_$it", true) }
                    editor.putBoolean("room_playlists_migrated", true).commit()
                }
            }
        }
        return parsed.values.sumOf { it.size }
    }

    private fun readLegacy(context: Context, key: String): List<LiveChannel> {
        val file = File(context.filesDir, "$key.json")
        val raw = runCatching {
            if (file.isFile) file.readText(Charsets.UTF_8)
            else context.getSharedPreferences("aptv_live_tv", Context.MODE_PRIVATE).getString(key, "").orEmpty()
        }.getOrDefault("")
        if (raw.isBlank()) return emptyList()
        val channels = runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                val url = item.optString("url")
                if (!url.startsWith("http://") && !url.startsWith("https://")) return@mapNotNull null
                fun strings(name: String) = item.optJSONArray(name)?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
                LiveChannel(item.optString("name", "Chaîne"), url, item.optString("group", "Chaînes"),
                    item.optString("tvgId"), item.optString("source", "Playlist"),
                    item.optString("countryCode"), item.optString("countryName"),
                    strings("regionNames"), strings("categoryNames"), strings("languageCodes"))
            }.distinctBy { it.url }
        }.getOrDefault(emptyList())
        if (channels.isNotEmpty()) {
            context.getSharedPreferences("aptv_live_tv", Context.MODE_PRIVATE).edit().remove(key).apply()
            // Keep the old file as a recovery copy until the database migration is confirmed.
        }
        return channels
    }
}
