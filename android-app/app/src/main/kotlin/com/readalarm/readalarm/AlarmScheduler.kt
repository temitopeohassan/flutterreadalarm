package com.readalarm.readalarm

import android.content.Context
import com.readalarm.readalarm.data.logEvent
import com.readalarm.readalarm.model.AlarmPayload
import com.readalarm.readalarm.model.ONCE_SLOT
import com.readalarm.readalarm.model.ReadingAlarm
import com.readalarm.readalarm.model.SNOOZE_SLOT
import com.readalarm.readalarm.model.alarmEntryId
import com.readalarm.readalarm.model.alarmEntryIds
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The app's reading alarms in the native alarm engine ([AlarmEngine]):
 * one alarm clock per weekday (Monday = 1 … Sunday = 7), or one for a
 * one-off, each with the alarm's payload.
 */
class AlarmScheduler(private val context: Context) {
    private fun entry(id: Int, p: AlarmPayload, weekday: Int = 0, hour: Int = 0, minute: Int = 0, at: Long = 0) =
        AlarmEngine.Entry(id, weekday, hour, minute, at, p.encode(), p.title, p.body)

    /** (Re)sets [alarm], or cancels it if it's off. A ring going off isn't stopped. */
    fun schedule(alarm: ReadingAlarm) {
        if (!alarm.enabled) return cancel(alarm.id)
        val payload = AlarmPayload.forAlarm(alarm)
        val slots = if (alarm.repeatDays.isEmpty()) setOf(ONCE_SLOT) else alarm.repeatDays
        // Only the slots this alarm no longer uses.
        for (slot in 0 until SNOOZE_SLOT) {
            if (slot !in slots) AlarmEngine.cancel(context, alarmEntryId(alarm.id, slot))
        }
        val now = LocalDateTime.now()
        if (alarm.repeatDays.isEmpty()) {
            val at = alarm.nextOccurrence(now)
            if (!at.isAfter(now)) return // A dated one-off whose day has passed.
            val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            AlarmEngine.set(context, entry(alarmEntryId(alarm.id, ONCE_SLOT), payload, at = ms))
        } else {
            for (day in alarm.repeatDays) {
                AlarmEngine.set(
                    context,
                    entry(alarmEntryId(alarm.id, day), payload, weekday = day + 1, hour = alarm.time.hour, minute = alarm.time.minute),
                )
            }
        }
    }

    private fun allIds(alarmId: String) = (0..SNOOZE_SLOT).map { alarmEntryId(alarmId, it) }

    fun cancel(alarmId: String) {
        for (id in allIds(alarmId)) AlarmEngine.cancel(context, id)
    }

    /** Rings once at [at] (snoozes). */
    fun scheduleOnce(payload: AlarmPayload, at: LocalDateTime) {
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        AlarmEngine.set(context, entry(alarmEntryId(payload.alarmId, SNOOZE_SLOT), payload, at = ms))
    }

    /** Stops [alarmId]'s ringing, keeping its future rings. */
    fun dismiss(alarmId: String) {
        markHandled(alarmId)
        AlarmEngine.dismiss(context, allIds(alarmId))
    }

    /** Ids of alarms with a ring stored in the engine. */
    fun pendingAlarmIds(): Set<String> =
        AlarmEngine.stored(context).mapNotNull { AlarmPayload.decode(it.payload)?.alarmId }.toSet()

    /** Whether Android holds each of [alarm]'s rings, by day label. */
    fun heldByAndroid(alarm: ReadingAlarm): Map<String, Boolean> =
        alarmEntryIds(alarm).filterKeys { it != "Snooze" }.mapValues { AlarmEngine.isRegistered(context, it.value) }

    fun setStandby(on: Boolean) = AlarmKeeper.setEnabled(context, on)

    /**
     * The user opened, silenced or snoozed [alarmId]'s ring: a push for it
     * arriving soon after mustn't ring it again (read by the engine).
     */
    fun markHandled(alarmId: String) {
        try {
            val file = File(context.filesDir, "alarms_handled.json")
            val o = if (file.exists()) JSONObject(file.readText()) else JSONObject()
            val now = System.currentTimeMillis()
            o.put(alarmId, now)
            val keys = o.keys().asSequence().toList()
            for (k in keys) if (now - o.optLong(k) > 86_400_000L) o.remove(k)
            file.writeText(o.toString())
        } catch (e: Exception) {
            logEvent("Recording a handled alarm failed: ${e.javaClass.simpleName}")
        }
    }
}
