package com.aptv.tv

import android.app.Application
import com.google.android.gms.cast.tv.CastReceiverContext

class TvApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CastReceiverContext.initInstance(this)
    }
}
