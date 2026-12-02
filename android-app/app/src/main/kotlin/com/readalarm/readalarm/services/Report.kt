package com.readalarm.readalarm.services

import android.content.Context
import com.readalarm.readalarm.AlarmEngine
import com.readalarm.readalarm.AppState
import com.readalarm.readalarm.AutoStart
import com.readalarm.readalarm.Diagnostics
import com.readalarm.readalarm.data.EventLog
import com.readalarm.readalarm.model.alarmEntryIds
import com.readalarm.readalarm.model.formatTime
import java.time.Duration
import java.time.LocalDateTime

/** Diagnostics reports: what ReadAlarm and the phone say about alarms,
 *  permissions and why the app was closed, plus the activity log. */
object Report {
    const val EMAIL = "temitope.hassan.2@gmail.com"
    const val SUBJECT = "ReadAlarm diagnostics report"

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
            val missing = mutableListOf<String>()
            for ((label, id) in alarmEntryIds(alarm)) {
                val held = AlarmEngine.isRegistered(context, id)
                alarmLines += "  $label ring held by Android: ${if (held) "yes" else "no"}"
                if (alarm.enabled && label != "Snooze" && !held) missing += label
            }
            if (missing.isNotEmpty()) {
                findings += "Alarm ${alarm.id} (${formatTime(alarm.time)}) is ON in ReadAlarm, but Android no longer holds its " +
                    "ring for ${missing.joinToString()}. The phone removed it, which happens when it force-stops ReadAlarm. " +
                    "Opening ReadAlarm puts it back; locking ReadAlarm in recent apps and allowing auto-start stop it happening."
            }
        }
        if (alarms.none { it.enabled }) findings += "No alarm is switched on."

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
                "(see \"Why ReadAlarm was last closed\"). Each force stop removes its alarms until it's opened again."
        }
        if (!state.autoStartConfirmed) findings += "Auto-start hasn't been confirmed in ReadAlarm."
        val log = EventLog.lines()
        val missed = unopenedRings(state, log, now)
        if (missed.isNotEmpty()) {
            findings += "No record of these alarms being opened (they may not have rung, or nobody tapped them): ${missed.joinToString("; ")}"
        }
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
            appendLine("ALARM ENGINE")
            appendLine(AlarmEngine.describe(context))
            appendLine()
            appendLine("PUSH FROM READALARM.NET")
            appendLine(state.backend.describe())
            appendLine()
            appendLine(phone)
            appendLine()
            appendLine("READALARM'S SETTINGS")
            appendLine("Permissions: ${state.permissions.toMap()}")
            appendLine("Auto-start confirmed: ${state.autoStartConfirmed}")
            appendLine("Keep alarms ready: ${state.keepAlarmsReady}")
            appendLine("Premium: ${state.isPremium}")
            appendLine("Free reading left today: ${state.freeReadingLeft}")
            appendLine("Books: ${state.books.joinToString { "\"${it.title}\" ${"%.1f".format(it.progress * 100)}%" }}")
            appendLine("Last sessions: ${state.sessions.take(10).joinToString("; ") { "${it.startedAt} ${it.minutes} min ${it.endReason}" }}")
            appendLine()
            appendLine("ALARM ENGINE LOG")
            appendLine(AlarmEngine.logText(context))
            appendLine()
            appendLine("ACTIVITY LOG (${log.size} lines, oldest first)")
            appendLine(log.takeLast(1500).joinToString("\n"))
            appendLine()
            appendLine("SYSTEM LOG (ReadAlarm only, latest)")
            appendLine(logcat)
        }
    }

    /** Repeating alarms' ring times in the last 7 days, after logging began,
     *  with no "opened" record within 30 minutes. */
    private fun unopenedRings(state: AppState, log: List<String>, now: LocalDateTime): List<String> {
        fun parse(line: String): LocalDateTime? =
            if (line.length < 19) null else runCatching { LocalDateTime.parse(line.substring(0, 19).replace(' ', 'T')) }.getOrNull()
        val first = log.firstNotNullOfOrNull(::parse) ?: return emptyList()
        val opened = HashMap<String, MutableList<LocalDateTime>>()
        val pattern = Regex("Alarm (\\S+) opened")
        for (line in log) {
            val m = pattern.find(line) ?: continue
            val at = parse(line) ?: continue
            opened.getOrPut(m.groupValues[1]) { mutableListOf() } += at
        }
        val weekAgo = now.minusDays(7)
        val from = if (weekAgo.isAfter(first)) weekAgo else first
        val out = mutableListOf<String>()
        for (alarm in state.alarms.filter { it.enabled && it.repeatDays.isNotEmpty() }) {
            var t = alarm.nextOccurrence(from)
            while (t.isBefore(now.minusMinutes(30))) {
                val hit = opened[alarm.id].orEmpty().any { !it.isBefore(t) && it.isBefore(t.plus(Duration.ofMinutes(30))) }
                if (!hit) out += "${alarm.id} at $t"
                t = alarm.nextOccurrence(t)
            }
        }
        return out
    }
}
