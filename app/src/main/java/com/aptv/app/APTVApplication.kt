package com.aptv.app

import android.app.Application
import com.aptv.app.player.DiagnosticsExport
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import androidx.media3.cast.Cast
import com.yinnho.upnpcast.DLNACast

@kotlin.OptIn(androidx.media3.common.util.UnstableApi::class, androidx.media3.common.util.ExperimentalApi::class)
object CastRuntime {
    @Volatile var isInitialized: Boolean = false
        private set

    private var sessionListener: SessionManagerListener<CastSession>? = null

    fun initialize(context: android.content.Context) {
        val app = context.applicationContext
        isInitialized = runCatching {
            val cast = Cast.getSingletonInstance(app)
            cast.initialize()
            if (sessionListener == null) {
                sessionListener = object : SessionManagerListener<CastSession> {
                    override fun onSessionStarting(session: CastSession) {
                        DiagnosticsExport.recordCastEvent(app, "Session Cast en démarrage")
                    }
                    override fun onSessionStarted(session: CastSession, sessionId: String) {
                        DiagnosticsExport.recordCastEvent(app, "Session Cast établie")
                    }
                    override fun onSessionStartFailed(session: CastSession, error: Int) {
                        DiagnosticsExport.recordCastEvent(app, "Échec démarrage session Cast; code=$error")
                    }
                    override fun onSessionEnding(session: CastSession) {
                        DiagnosticsExport.recordCastEvent(app, "Fin de session Cast demandée")
                    }
                    override fun onSessionEnded(session: CastSession, error: Int) {
                        DiagnosticsExport.recordCastEvent(app, "Session Cast terminée; code=$error")
                    }
                    override fun onSessionResuming(session: CastSession, sessionId: String) {
                        DiagnosticsExport.recordCastEvent(app, "Reprise session Cast")
                    }
                    override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
                        DiagnosticsExport.recordCastEvent(app, "Session Cast reprise")
                    }
                    override fun onSessionResumeFailed(session: CastSession, error: Int) {
                        DiagnosticsExport.recordCastEvent(app, "Échec reprise session Cast; code=$error")
                    }
                    override fun onSessionSuspended(session: CastSession, reason: Int) {
                        DiagnosticsExport.recordCastEvent(app, "Session Cast suspendue; raison=$reason")
                    }
                }.also(cast::addSessionManagerListener)
            }
            DiagnosticsExport.recordCastEvent(app, "Initialisation Cast demandée")
            true
        }.onFailure {
            DiagnosticsExport.recordThrowable(app, "Initialisation du framework Cast", it)
        }.getOrDefault(false)
    }
}

class APTVApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DiagnosticsExport.initialize(this)
        CastRuntime.initialize(this)
        DLNACast.init(this)
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { DiagnosticsExport.recordFatal(this, thread, throwable) }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }
}
