package com.aptv.app

import android.app.Application
import com.aptv.app.player.DiagnosticsExport

/**
 * Cast is temporarily disabled while investigating a device-specific crash.
 * Keep the flag false so no Cast UI or CastPlayer is created.
 */
object CastRuntime {
    @Volatile
    var isInitialized: Boolean = false
        private set

    fun initialize(context: android.content.Context) {
        // Deliberately disabled for the stability diagnostic build.
        isInitialized = false
    }
}

class APTVApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DiagnosticsExport.initialize(this)
        // Do not initialize Google Cast or the third-party DLNA runtime here.
        // A failure in either SDK must not prevent the app from opening.
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { DiagnosticsExport.recordFatal(this, thread, throwable) }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }
}
