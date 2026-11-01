package com.aptv.app.player

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Player
import com.aptv.app.settings.SettingsRepository

object ResumeStore {

    private const val PREFS = "aptv_resume"
    private const val MIN_DURATION_MS = 120_000L
    private const val MIN_POSITION_MS = 10_000L
    private const val END_MARGIN_MS = 20_000L

    private var lastSave = 0L

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun get(context: Context, url: String): Long =
        prefs(context).getLong(url, 0L)

    fun track(context: Context, player: Player) {
        if (!player.isPlaying) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastSave < 5_000L) return

        val url = player.currentMediaItem?.mediaId ?: return
        if (!url.startsWith("http")) return

        val duration = player.duration
        if (duration == C.TIME_UNSET || duration < MIN_DURATION_MS) return
        if (player.isCurrentMediaItemLive) return
        if (!SettingsRepository.load(context).saveHistory) return

        val position = player.currentPosition
        lastSave = now

        val p = prefs(context)
        val editor = p.edit()
        when {
            position < MIN_POSITION_MS -> Unit
            position > duration - END_MARGIN_MS -> editor.remove(url)
            else -> {
                if (p.all.size > 60) editor.clear()
                editor.putLong(url, position)
            }
        }
        editor.apply()
    }
}
