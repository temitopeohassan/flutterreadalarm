package com.readalarm.readalarm.reading

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import com.readalarm.readalarm.App
import com.readalarm.readalarm.MainActivity
import com.readalarm.readalarm.R
import com.readalarm.readalarm.data.logEvent

/**
 * Keeps a reading session going with the screen off: a foreground service
 * (media playback) with a notification showing the book, time left and
 * Pause/Play and Stop, and a wake lock while it reads.
 */
class ReadingService : Service() {
    companion object {
        private const val CHANNEL = "reading"
        private const val NOTIFICATION_ID = 7_200_001
        private const val ACTION_SHOW = "show"
        const val ACTION_TOGGLE = "toggle"
        const val ACTION_STOP = "stop"

        /** Why background reading couldn't start, if it couldn't. */
        @Volatile
        var problem: String? = null

        fun show(context: Context, title: String, text: String, playing: Boolean) {
            val intent = Intent(context, ReadingService::class.java).setAction(ACTION_SHOW)
                .putExtra("title", title).putExtra("text", text).putExtra("playing", playing)
            try {
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
                problem = null
            } catch (e: Exception) {
                problem = e.javaClass.simpleName
                logEvent("ERROR background reading couldn't start: $problem")
            }
        }

        fun hide(context: Context) {
            context.stopService(Intent(context, ReadingService::class.java))
        }
    }

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> App.state.reader.toggle()
            ACTION_STOP -> App.state.reader.finish("stop")
        }
        val title = intent?.getStringExtra("title") ?: App.state.reader.book?.title ?: "ReadAlarm"
        val text = intent?.getStringExtra("text") ?: ""
        val playing = intent?.getBooleanExtra("playing", true) ?: true
        val n = notification(title, text, playing)
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIFICATION_ID, n)
            }
        } catch (e: Exception) {
            problem = e.javaClass.simpleName
            logEvent("ERROR background reading refused: $problem")
        }
        if (intent?.action == ACTION_SHOW) setAwake(playing)
        if (!App.state.reader.active) stopSelf()
        return START_NOT_STICKY
    }

    /** Keeps the CPU on while reading, so the next sentence is queued in time. */
    private fun setAwake(on: Boolean) {
        if (on && wakeLock?.isHeld != true) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "readalarm:reading")
                .apply { acquire(65 * 60_000L) }
        } else if (!on) {
            wakeLock?.takeIf { it.isHeld }?.release()
        }
    }

    @Suppress("DEPRECATION")
    private fun notification(title: String, text: String, playing: Boolean): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            val channel = NotificationChannel(CHANNEL, "Reading", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Controls for the book being read aloud"
            channel.setShowBadge(false)
            nm.createNotificationChannel(channel)
        }
        fun action(action: String, code: Int) = PendingIntent.getService(
            this, code, Intent(this, ReadingService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            this, NOTIFICATION_ID, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val icon = Icon.createWithResource(this, R.drawable.ic_stat_readalarm)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else Notification.Builder(this)
        return builder
            .setSmallIcon(R.drawable.ic_stat_readalarm)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(icon, if (playing) "Pause" else "Play", action(ACTION_TOGGLE, 1)).build())
            .addAction(Notification.Action.Builder(icon, "Stop", action(ACTION_STOP, 2)).build())
            .build()
    }

    override fun onDestroy() {
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }
}
