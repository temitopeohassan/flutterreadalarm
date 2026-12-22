package com.readalarm.readalarm.services

import android.content.Context
import com.readalarm.readalarm.AlarmEngine
import com.readalarm.readalarm.AppState
import com.readalarm.readalarm.AutoStart
import com.readalarm.readalarm.Diagnostics
import com.readalarm.readalarm.data.EventLog
import com.readalarm.readalarm.model.formatTime
import java.time.Duration
import java.time.LocalDateTime

/** Diagnostics reports: what ReadAlarm and the phone say about alarms,
 *  permissions and why the app was closed, plus the activity log. */
object Report {
    const val EMAIL = "temitope.hassan.2@gmail.com"
    const val SUBJECT = "ReadAlarm diagnostics report"

    /** The findings and alarms: short enough to send as message text. */
    fun summary(report: String): String {
        val end = report.indexOf("\nPUSH FROM READALARM.NET")
        val head = if (end > 0) report.substring(0, end) else report.take(3000)
        return head.take(6000).trimEnd() + "\n\n(The full report is in the attached file.)"
    }

    /** Saves [report] as a file other apps may read, for attaching. */
    private fun file(context: Context, report: String): android.net.Uri {
        val dir = java.io.File(context.cacheDir, "reports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val stamp = LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm"))
        val f = java.io.File(dir, "ReadAlarm-report-$stamp.txt")
        f.writeText(report)
        return androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.reports", f)
    }

    private fun sendIntent(context: Context, report: String): android.content.Intent {
        val uri = file(context, report)
        return android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, SUBJECT)
            putExtra(android.content.Intent.EXTRA_TEXT, summary(report))
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            clipData = android.content.ClipData.newRawUri(SUBJECT, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * Opens an email app addressed to [EMAIL], with the summary as text and
     * the full report attached (as text it's too big for Android to pass
     * to another app). Without an email app, the share sheet. Returns
     * "email", "share" or null.
     */
    fun email(context: Context, report: String): String? {
        val send = try {
            sendIntent(context, report).apply {
                putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(EMAIL))
                // Only email apps answer a mailto: link.
                selector = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
            }
        } catch (e: Exception) {
            return null
        }
        if (send.resolveActivity(context.packageManager) != null) {
            try {
                context.startActivity(android.content.Intent.createChooser(send, "Send report by email"))
                return "email"
            } catch (e: Exception) {
                // Fall through to sharing.
            }
        }
        return if (share(context, report)) "share" else null
    }

    /** The share sheet (WhatsApp and so on), with the report as a file. */
    fun share(context: Context, report: String): Boolean = try {
        context.startActivity(android.content.Intent.createChooser(sendIntent(context, report), "Share report"))
        true
    } catch (e: Exception) {
        false
    }

    /** The full report as plain text. Slow (system log): run in the background. */
    fun build(context: Context, state: AppState, autoStart: AutoStart?): String {
        val now = LocalDateTime.now()
        val phone = try {
            Diagnostics.phone(context) + (autoStart?.let { "\n\nAUTO-START ON THIS PHONE\n" + it.report() } ?: "")
        } catch (e: Exception) {
            "Phone details unavailable (${e.javaClass.simpleName})."
        }
        val alarms = state.alarms.toList()
        val alarmLines = mutableListOf<String>()
        val findings = mutableListOf<String>()
        val pending = state.alarmScheduler.pendingAlarmIds()
        for (alarm in alarms) {
            alarmLines += "Alarm ${alarm.id}: ${formatTime(alarm.time)} ${alarm.scheduleLabel}, read ${alarm.durationMin} min, " +
                "\"${alarm.book.title}\", ${if (alarm.enabled) "ON" else "off"}"
            if (alarm.enabled) alarmLines += "  Next ring: ${alarm.nextOccurrence(now)}"
            alarmLines += "  Stored in the alarm engine: ${if (alarm.id in pending) "yes" else "no"}"
        }
        if (alarms.none { it.enabled }) findings += "No alarm is switched on."

        // Rings Android never delivered, as the alarm engine recorded them.
        val fmt = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM HH:mm", java.util.Locale.US)
        val misses = AlarmEngine.missed(context).map { m ->
            val p = com.readalarm.readalarm.model.AlarmPayload.decode(m.payload)
            val at = java.time.Instant.ofEpochMilli(m.due).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
            "${at.format(fmt)} (${p?.alarmId ?: m.id})"
        }
        if (misses.isNotEmpty()) {
            findings += "MISSED: ${misses.size} ring(s) never sounded, because Android didn't deliver the alarm to ReadAlarm " +
                "(the phone had closed it): ${misses.takeLast(10).joinToString("; ")}"
        }

        fun says(label: String, value: String) = phone.contains("$label: $value")
        if (says("Exact alarms allowed", "false")) {
            findings += "Exact alarms are not allowed: alarms can't ring on time. Settings → Apps → ReadAlarm → Alarms & reminders."
        }
        if (says("Background restricted by user", "true")) {
            findings += "ReadAlarm is restricted in the background: Android blocks its alarms. " +
                "Settings → Apps → ReadAlarm → Battery → Unrestricted."
        }
        if (says("Battery optimisation off for ReadAlarm", "false")) findings += "Battery optimisation is on for ReadAlarm."
        if (phone.contains("RESTRICTED (45)")) {
            findings += "Android put ReadAlarm in the RESTRICTED standby group, which holds back its alarms."
        }
        if (says("Notifications allowed", "false")) findings += "Notifications are off for ReadAlarm: the alarm can't ring."
        if ((0..2).any { says("Alarm channel", "importance $it") }) {
            findings += "The \"Reading alarms\" notification category is silenced in the phone's settings."
        }
        if (says("Full-screen alarms allowed", "false")) {
            findings += "Full-screen alarms are not allowed: the alarm only shows as a notification."
        }
        val forceStops = Regex("USER_REQUESTED|OTHER \\(often").findAll(phone).count()
        if (forceStops > 0) {
            findings += "The phone recorded $forceStops time(s) ReadAlarm was force-stopped or closed by the system " +
                "(see \"Why ReadAlarm was last closed\"). While it's closed this way, the phone may not deliver its alarms."
        }
        when (state.autoStartState) {
            com.readalarm.readalarm.AutoStartState.NEEDED -> findings +=
                "Auto-start isn't confirmed on this phone" +
                    (if (state.autoStartScreenOpened) "." else ": ReadAlarm couldn't open the setting (see AUTO-START below).")
            com.readalarm.readalarm.AutoStartState.SELF_REPORTED -> findings +=
                "Auto-start: the user says it's on, but ReadAlarm couldn't open the setting to check."
            else -> {}
        }
        val log = EventLog.lines()
        val logcat = Diagnostics.logcat(300)

        return buildString {
            appendLine("READALARM DIAGNOSTICS REPORT")
            appendLine("Generated $now")
            appendLine()
            appendLine("FINDINGS")
            appendLine(if (findings.isEmpty()) "Nothing found that would stop alarms." else findings.joinToString("\n") { "- $it" })
            appendLine()
            appendLine("ALARMS")
            appendLine(if (alarmLines.isEmpty()) "None." else alarmLines.joinToString("\n"))
            appendLine()
            appendLine("PUSH FROM READALARM.NET")
            appendLine(state.backend.describe())
            appendLine()
            appendLine(phone)
            appendLine()
            appendLine("READALARM'S SETTINGS")
            appendLine("Permissions: ${state.permissions.toMap()}")
            appendLine(
                "Auto-start: ${state.autoStartState} (settings screen opened: ${state.autoStartScreenOpened}; " +
                    "earlier versions' unchecked flag: ${state.autoStartConfirmed})",
            )
            appendLine("Keep alarms ready: ${state.keepAlarmsReady}")
            appendLine(
                "Premium: ${state.isPremium} (bought: ${state.purchased}, trial: " +
                    (if (state.trialEndsAt == 0L) "not started" else "${if (state.trialActive) "on" else "ended"}, until ${java.util.Date(state.trialEndsAt)}") + ")",
            )
            appendLine("Free reading left today: ${state.freeReadingLeft}")
            appendLine("Books: ${state.books.joinToString { "\"${it.title}\" ${"%.1f".format(it.progress * 100)}%" }}")
            appendLine("Last sessions: ${state.sessions.take(10).joinToString("; ") { "${it.startedAt} ${it.minutes} min ${it.endReason}" }}")
            appendLine()
            appendLine("ACTIVITY LOG (${log.size} lines, oldest first)")
            appendLine(log.takeLast(1000).joinToString("\n"))
            appendLine()
            appendLine("SYSTEM LOG (ReadAlarm only, latest)")
            appendLine(logcat)
        }
    }
}
