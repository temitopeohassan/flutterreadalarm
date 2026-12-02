package com.readalarm.readalarm.services

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.readalarm.readalarm.data.logEvent

/**
 * The permissions the alarm needs, as shown in onboarding and in Settings
 * → Alarm health. "autoStart" has no Android API: the app records the
 * user's confirmation (AppState).
 */
object Permissions {
    fun status(context: Context): Map<String, Boolean> {
        val nm = context.getSystemService(NotificationManager::class.java)
        val am = context.getSystemService(AlarmManager::class.java)
        val pm = context.getSystemService(PowerManager::class.java)
        return mapOf(
            "notifications" to nm.areNotificationsEnabled(),
            "exactAlarm" to (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()),
            "battery" to pm.isIgnoringBatteryOptimizations(context.packageName),
        )
    }

    fun fullScreenAllowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    /** Asks for [key]: a system prompt or settings page. Check again on resume. */
    @SuppressLint("BatteryLife")
    fun request(activity: Activity, key: String) {
        val pkg = Uri.parse("package:${activity.packageName}")
        when (key) {
            "notifications" -> {
                if (Build.VERSION.SDK_INT >= 33 &&
                    activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                    !askedNotifications(activity)
                ) {
                    activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
                } else {
                    open(
                        activity,
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName),
                    )
                }
            }
            "exactAlarm" -> {
                val am = activity.getSystemService(AlarmManager::class.java)
                if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                    open(activity, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg))
                } else if (!fullScreenAllowed(activity) && Build.VERSION.SDK_INT >= 34) {
                    // Android 14+: showing the alarm over the lock screen.
                    open(activity, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg))
                }
            }
            "battery" -> {
                if (!open(activity, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg))) {
                    open(activity, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
        }
    }

    /** Android shows the notification prompt twice at most; then settings. */
    private fun askedNotifications(activity: Activity): Boolean {
        val prefs = activity.getSharedPreferences("readalarm_permissions", Context.MODE_PRIVATE)
        val asked = prefs.getInt("notifications_asked", 0)
        prefs.edit().putInt("notifications_asked", asked + 1).apply()
        return asked >= 2
    }

    fun openAppSettings(activity: Activity) =
        open(activity, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}")))

    private fun open(activity: Activity, intent: Intent): Boolean = try {
        activity.startActivity(intent)
        true
    } catch (e: Exception) {
        logEvent("Couldn't open ${intent.action}: ${e.javaClass.simpleName}")
        false
    }
}
