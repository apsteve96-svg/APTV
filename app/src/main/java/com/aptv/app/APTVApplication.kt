package com.aptv.app

import android.app.Application
import com.aptv.app.player.DiagnosticsExport
import androidx.media3.cast.Cast

@kotlin.OptIn(androidx.media3.common.util.UnstableApi::class, androidx.media3.common.util.ExperimentalApi::class)
object CastRuntime {
    @Volatile var isInitialized: Boolean = false
        private set

    fun initialize(context: android.content.Context) {
        isInitialized = runCatching {
            Cast.getSingletonInstance(context).initialize()
            true
        }.getOrDefault(false)
    }
}

class APTVApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DiagnosticsExport.initialize(this)
        CastRuntime.initialize(this)
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { DiagnosticsExport.recordFatal(this, thread, throwable) }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }
}
