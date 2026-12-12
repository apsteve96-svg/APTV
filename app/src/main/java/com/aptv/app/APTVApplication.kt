package com.aptv.app

import android.app.Application
import androidx.media3.cast.Cast

class APTVApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Initialize Google Cast on the main process before player or route UI creation.
        runCatching { Cast.getSingletonInstance(this).initialize() }
        // UPnP discovery is initialized lazily when the user opens the DLNA picker.
    }
}
