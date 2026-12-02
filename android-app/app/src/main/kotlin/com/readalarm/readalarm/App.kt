package com.readalarm.readalarm

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.readalarm.readalarm.data.EventLog
import com.readalarm.readalarm.data.logEvent

/** Starts the app's state once per process. */
class App : Application() {
    companion object {
        lateinit var state: AppState
            private set
    }

    override fun onCreate() {
        super.onCreate()
        EventLog.open(filesDir)
        state = AppState(this)
        state.load()
        AlarmWatchdog.schedule(this)
        startPush()
    }

    /** Push backup from readalarm.net: only in builds with the Firebase settings. */
    private fun startPush() {
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                logEvent("Push: off in this build (no Firebase settings)")
                state.backend.setPushToken(null)
                return
            }
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    state.backend.setPushToken(task.result)
                } else {
                    logEvent("Push: no token (${task.exception?.javaClass?.simpleName})")
                }
            }
        } catch (e: Exception) {
            logEvent("Push: couldn't start (${e.javaClass.simpleName})")
        }
    }
}
