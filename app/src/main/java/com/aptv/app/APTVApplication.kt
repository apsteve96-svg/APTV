package com.aptv.app

import android.app.Application
import com.aptv.app.player.DiagnosticsExport
import androidx.media3.cast.Cast
import com.yinnho.upnpcast.DLNACast

@kotlin.OptIn(androidx.media3.common.util.UnstableApi::class, androidx.media3.common.util.ExperimentalApi::class)
class APTVApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DiagnosticsExport.initialize(this)
        // Initialize discovery services defensively; local playback remains on ExoPlayer.
        runCatching { Cast.getSingletonInstance(this).initialize() }
        runCatching { DLNACast.init(this) }
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { DiagnosticsExport.recordFatal(this, thread, throwable) }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }
}
