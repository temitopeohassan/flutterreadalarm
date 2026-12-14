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
        // The ":alarms" process (receiver, ringing, standby) stays small:
        // none of the app's state, speech, billing or ads.
        if (!Proc.isMain(this)) return
        EventLog.open(filesDir)
        // First: an alarm due in the last 15 minutes that never rang (the
        // phone had closed ReadAlarm) rings now, before the app re-sets
        // the alarms for their next time.
        AlarmEngine.watchdog(this, "ReadAlarm started")
        state = AppState(this)
        state.load()
        AlarmWatchdog.schedule(this)
        startPush()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // In the background and memory is short: let the ads go first.
        if (Proc.isMain(this) && level >= TRIM_MEMORY_BACKGROUND) com.readalarm.readalarm.services.Ads.release()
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
