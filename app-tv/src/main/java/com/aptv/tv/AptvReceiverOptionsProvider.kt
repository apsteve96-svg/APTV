package com.aptv.tv

import android.content.Context
import com.google.android.gms.cast.tv.CastReceiverOptions
import com.google.android.gms.cast.tv.ReceiverOptionsProvider

class AptvReceiverOptionsProvider : ReceiverOptionsProvider {
    override fun getOptions(context: Context?): CastReceiverOptions {
        return CastReceiverOptions.Builder(context)
            .setStatusText("APTV Ultimate TV")
            .build()
    }
}
