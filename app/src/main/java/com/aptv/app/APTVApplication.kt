package com.aptv.app

import android.app.Application
import androidx.media3.cast.Cast
import com.yinnho.upnpcast.DLNACast

@kotlin.OptIn(androidx.media3.common.util.UnstableApi::class, androidx.media3.common.util.ExperimentalApi::class)
class APTVApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Initialize Google Cast on the main process before player or route UI creation.
        runCatching { Cast.getSingletonInstance(this).initialize() }
        // Initialize the UPnP engine once; discovery itself remains on-demand.
        DLNACast.init(this)
    }
}
