package com.readalarm.readalarm

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.readalarm.readalarm.model.AlarmPayload
import com.readalarm.readalarm.services.Ads
import com.readalarm.readalarm.ui.ReadAlarmApp

class MainActivity : ComponentActivity() {
    val autoStart = AutoStart(this)

    /** The last alarm handled, to drop the same one opened twice. */
    private var lastLaunch: Pair<Int, Long>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Alarm clocks the phone dropped while ReadAlarm was closed: back.
        AlarmEngine.watchdog(this, "ReadAlarm opened")
        AlarmWatchdog.schedule(this)
        AlarmKeeper.update(this)
        App.state.activity = this
        handle(intent)
        setContent { ReadAlarmApp(App.state, this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    /** Opens the alarm [intent] is about, if any (AlarmEngine's actions). */
    private fun handle(intent: Intent?) {
        val id = intent?.getIntExtra(AlarmEngine.EXTRA_ID, -1) ?: -1
        if (id < 0) return
        val (payload, action) = when (intent?.action) {
            // The backup alarm clock: rings it if the broadcast didn't.
            AlarmEngine.ACTION_RING_SCREEN -> AlarmEngine.ring(this, id, AlarmEngine.Source.SCREEN) to "open"
            AlarmEngine.ACTION_OPEN -> AlarmEngine.rungPayload(this, id) to "open"
            AlarmEngine.ACTION_START -> {
                AlarmEngine.dismiss(this, listOf(id))
                AlarmEngine.rungPayload(this, id) to "start"
            }
            else -> null to null
        }
        // Handled once: recreating the screen mustn't open it again.
        intent?.removeExtra(AlarmEngine.EXTRA_ID)
        val p = AlarmPayload.decode(payload) ?: return
        // The ringing service and its full-screen alert can both open the
        // screen for the same ring: handle it once.
        val now = System.currentTimeMillis()
        val last = lastLaunch
        if (action == "open" && last != null && last.first == id && now - last.second < 5_000L) return
        lastLaunch = id to now
        App.state.openAlarm(AlarmLaunch(p, action ?: "open"))
    }

    override fun onPause() {
        autoStart.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        App.state.activity = this
        autoStart.onResume()
        App.state.refreshPermissions()
        App.state.resyncOnResume()
    }

    override fun onStart() {
        super.onStart()
        Ads.resume()
    }

    override fun onStop() {
        autoStart.stops++
        Ads.pause()
        super.onStop()
    }

    override fun onDestroy() {
        // The banner holds this screen.
        Ads.release()
        if (App.state.activity === this) App.state.activity = null
        super.onDestroy()
    }
}
