package com.readalarm.readalarm.model

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

// The app's data, saved as JSON in the same shape as the Flutter app did
// (state.json, books/<id>.json), so this app installs over it as an update.

data class BookInfo(
    val id: String,
    val title: String,
    val coverColors: List<Int>,
    val author: String = "Unknown author",
    /** "PDF" or "EPUB". */
    val format: String = "EPUB",
    /** Title of the chapter at [position], or "" if the book has none. */
    val chapter: String = "",
    /** Index of the next sentence to read. */
    val position: Int = 0,
    val sentenceCount: Int = 0,
    val lastReadAt: LocalDateTime? = null,
) {
    /** 0.0 – 1.0 */
    val progress: Float
        get() = if (sentenceCount == 0) 0f else (position.toFloat() / sentenceCount).coerceIn(0f, 1f)

    val isFinished: Boolean get() = sentenceCount > 0 && position >= sentenceCount

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("title", title).put("author", author).put("format", format)
        .put("chapter", chapter).put("position", position).put("sentenceCount", sentenceCount)
        .put("lastReadAt", lastReadAt?.toString() ?: JSONObject.NULL)
        .put("coverColors", JSONArray(coverColors.map { it.toLong() and 0xFFFFFFFFL }))

    companion object {
        fun fromJson(o: JSONObject): BookInfo {
            val colors = o.optJSONArray("coverColors")
            return BookInfo(
                id = o.getString("id"),
                title = o.getString("title"),
                author = o.optString("author", "Unknown author"),
                format = o.optString("format", "EPUB"),
                chapter = o.optString("chapter", ""),
                position = o.optInt("position", 0),
                sentenceCount = o.optInt("sentenceCount", 0),
                lastReadAt = parseDateTime(o.opt("lastReadAt")),
                coverColors = if (colors == null) emptyList() else List(colors.length()) { colors.getLong(it).toInt() },
            )
        }
    }
}

/** Cover gradients given to imported books. */
val coverPalette: List<List<Int>> = listOf(
    listOf(0xFF2F4858.toInt(), 0xFF4F7A8C.toInt()),
    listOf(0xFFFCE3CF.toInt(), 0xFFF2A772.toInt()),
    listOf(0xFF3A2E4F.toInt(), 0xFF6A5A8C.toInt()),
    listOf(0xFF1F4D3A.toInt(), 0xFF3E7C5E.toInt()),
    listOf(0xFF1E2F5E.toInt(), 0xFF3B4F86.toInt()),
    listOf(0xFF5E2B2B.toInt(), 0xFF8C4A3E.toInt()),
)

data class ReadingAlarm(
    val id: String,
    val time: LocalTime,
    val book: BookInfo,
    /** One of [ALLOWED_DURATIONS]. */
    val durationMin: Int,
    /** 0 = Monday … 6 = Sunday. Empty = one-off. */
    val repeatDays: Set<Int>,
    val enabled: Boolean = true,
    /** The day a one-off rings; null for repeating alarms (and old one-offs,
     *  which ring at the next occurrence of [time]). */
    val date: LocalDate? = null,
) {
    val isOneOff: Boolean get() = repeatDays.isEmpty()

    /** When a dated one-off rings (which may be in the past). */
    val onceAt: LocalDateTime?
        get() = if (!isOneOff || date == null) null else date.atTime(time.withSecond(0).withNano(0))

    /** The next moment this alarm rings, strictly after [from]. A dated
     *  one-off returns its own moment, even if that has passed. */
    fun nextOccurrence(from: LocalDateTime): LocalDateTime {
        onceAt?.let { return it }
        for (add in 0..7) {
            val at = from.toLocalDate().plusDays(add.toLong()).atTime(time.hour, time.minute)
            if (!at.isAfter(from)) continue
            if (repeatDays.isEmpty() || repeatDays.contains(at.dayOfWeek.value - 1)) return at
        }
        error("unreachable")
    }

    /** "Mon, Wed, Fri", "Every day" or "Once · Sat 10 Oct". */
    val scheduleLabel: String
        get() {
            if (isOneOff) return if (date == null) "Once" else "Once · ${formatDay(date)}"
            if (repeatDays.size == 7) return "Every day"
            return repeatDays.sorted().joinToString(", ") { DAY_NAMES[it] }
        }

    /** Whether this and [other] would ring at the same moment on some day. */
    fun clashesWith(other: ReadingAlarm, now: LocalDateTime = LocalDateTime.now()): Boolean {
        if (other.id == id) return false
        if (time.hour != other.time.hour || time.minute != other.time.minute) return false
        if (isOneOff && other.isOneOff) {
            return nextOccurrence(now).toLocalDate() == other.nextOccurrence(now).toLocalDate()
        }
        fun days(a: ReadingAlarm) = if (a.isOneOff) setOf(a.nextOccurrence(now).dayOfWeek.value - 1) else a.repeatDays
        return days(this).intersect(days(other)).isNotEmpty()
    }

    fun toJson(): JSONObject {
        val o = JSONObject().put("id", id).put("hour", time.hour).put("minute", time.minute)
            .put("bookId", book.id).put("durationMin", durationMin)
            .put("repeatDays", JSONArray(repeatDays.sorted())).put("enabled", enabled)
        if (date != null) o.put("date", date.atStartOfDay().toString())
        return o
    }

    companion object {
        val ALLOWED_DURATIONS = listOf(15, 30, 60)
        val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

        /** Null if the alarm's book no longer exists. */
        fun fromJson(o: JSONObject, findBook: (String) -> BookInfo?): ReadingAlarm? {
            val book = findBook(o.getString("bookId")) ?: return null
            val days = o.optJSONArray("repeatDays") ?: JSONArray()
            return ReadingAlarm(
                id = o.getString("id"),
                time = LocalTime.of(o.getInt("hour"), o.getInt("minute")),
                book = book,
                durationMin = o.getInt("durationMin"),
                repeatDays = (0 until days.length()).map { days.getInt(it) }.toSet(),
                enabled = o.optBoolean("enabled", true),
                date = parseDateTime(o.opt("date"))?.toLocalDate(),
            )
        }
    }
}

data class ReadingSession(
    val bookTitle: String,
    val startedAt: LocalDateTime,
    val minutes: Int,
    /** duration | stop | limit | finished | error */
    val endReason: String = "duration",
) {
    fun toJson(): JSONObject = JSONObject().put("bookTitle", bookTitle)
        .put("startedAt", startedAt.toString()).put("minutes", minutes).put("endReason", endReason)

    companion object {
        fun fromJson(o: JSONObject) = ReadingSession(
            bookTitle = o.getString("bookTitle"),
            startedAt = parseDateTime(o.get("startedAt")) ?: LocalDateTime.now(),
            minutes = o.getInt("minutes"),
            endReason = o.optString("endReason", "stop"),
        )
    }
}

/** What a ringing alarm needs to know, carried with it so it also works
 *  after the app was closed. Same JSON as the Flutter app's. */
data class AlarmPayload(
    val alarmId: String,
    val bookId: String,
    val durationMin: Int,
    val title: String,
    val body: String,
    val hour: Int? = null,
    val minute: Int? = null,
) {
    fun encode(): String = JSONObject().put("alarmId", alarmId).put("bookId", bookId)
        .put("durationMin", durationMin).put("title", title).put("body", body)
        .put("hour", hour ?: JSONObject.NULL).put("minute", minute ?: JSONObject.NULL).toString()

    companion object {
        fun forAlarm(a: ReadingAlarm) = AlarmPayload(
            alarmId = a.id, bookId = a.book.id, durationMin = a.durationMin,
            title = "Time to read", body = "${a.book.title} · Read ${a.durationMin} min",
            hour = a.time.hour, minute = a.time.minute,
        )

        fun decode(s: String?): AlarmPayload? = try {
            val o = JSONObject(s ?: return null)
            AlarmPayload(
                alarmId = o.getString("alarmId"),
                bookId = o.getString("bookId"),
                durationMin = o.getInt("durationMin"),
                title = o.optString("title", "Time to read"),
                body = o.optString("body", ""),
                hour = if (o.isNull("hour")) null else o.optInt("hour"),
                minute = if (o.isNull("minute")) null else o.optInt("minute"),
            )
        } catch (e: Exception) {
            null
        }
    }
}

// ---- Alarm ids, shared with the native alarm engine and the server ----

/** Notification slots: 0–6 weekly Monday–Sunday, 7 one-off, 8 snooze. */
const val ONCE_SLOT = 7
const val SNOOZE_SLOT = 8

/** The alarm engine's id for [alarmId]'s ring in [slot] (FNV-1a, as before). */
fun alarmEntryId(alarmId: String, slot: Int): Int {
    var hash = 0x811c9dc5L
    for (c in alarmId) hash = ((hash xor c.code.toLong()) * 0x01000193L) and 0x7fffffffL
    return ((hash % 200_000_000L) * 10 + slot).toInt()
}

/** The ids [alarm] rings under, by label ("Mon", "Once", "Snooze"). */
fun alarmEntryIds(alarm: ReadingAlarm): Map<String, Int> {
    val slots = if (alarm.repeatDays.isEmpty()) mapOf("Once" to ONCE_SLOT)
    else alarm.repeatDays.sorted().associate { ReadingAlarm.DAY_NAMES[it] to it }
    return slots.mapValues { alarmEntryId(alarm.id, it.value) } + ("Snooze" to alarmEntryId(alarm.id, SNOOZE_SLOT))
}

// ---- Formatting -------------------------------------------------------

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "Sat 10 Oct". */
fun formatDay(d: LocalDate): String = "${ReadingAlarm.DAY_NAMES[d.dayOfWeek.value - 1]} ${d.dayOfMonth} ${MONTHS[d.monthValue - 1]}"

/** "7:05 AM". */
fun formatTime(t: LocalTime): String {
    val h = t.hour % 12
    return "${if (h == 0) 12 else h}:${t.minute.toString().padStart(2, '0')} ${if (t.hour < 12) "AM" else "PM"}"
}

fun relativeDay(d: LocalDateTime, now: LocalDateTime = LocalDateTime.now()): String {
    val diff = ChronoUnit.DAYS.between(d.toLocalDate(), now.toLocalDate())
    return when (diff) {
        0L -> "Today"
        1L -> "Yesterday"
        else -> "$diff days ago"
    }
}

/** "04:59" or "1:04:59". */
fun formatClock(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val m = (s / 60 % 60).toString().padStart(2, '0')
    val sec = (s % 60).toString().padStart(2, '0')
    return if (s >= 3600) "${s / 3600}:$m:$sec" else "$m:$sec"
}

/** Dates as the Flutter app wrote them ("2026-11-24T16:56:15.479446"). */
fun parseDateTime(v: Any?): LocalDateTime? {
    if (v !is String || v.isEmpty()) return null
    return try {
        LocalDateTime.parse(v.removeSuffix("Z"))
    } catch (e: Exception) {
        try {
            LocalDate.parse(v.take(10)).atStartOfDay()
        } catch (e2: Exception) {
            null
        }
    }
}

val DayOfWeek.mondayIndex: Int get() = value - 1
