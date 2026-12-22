package com.readalarm.readalarm

import com.readalarm.readalarm.model.AlarmPayload
import com.readalarm.readalarm.model.BookInfo
import com.readalarm.readalarm.model.BookText
import com.readalarm.readalarm.model.ChapterMark
import com.readalarm.readalarm.model.ReadingAlarm
import com.readalarm.readalarm.model.ReadingSession
import com.readalarm.readalarm.model.alarmEntryId
import com.readalarm.readalarm.model.alarmEntryIds
import com.readalarm.readalarm.model.formatClock
import com.readalarm.readalarm.model.formatTime
import com.readalarm.readalarm.model.parseDateTime
import com.readalarm.readalarm.model.splitSentences
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class ModelTest {
    private val book = BookInfo("b1", "Dune", listOf(0xFF2F4858.toInt(), 0xFF4F7A8C.toInt()), sentenceCount = 100, position = 25)

    @Test
    fun entryIdsMatchTheFlutterApp() {
        // Values from the Dart/engine FNV-1a: alarms set by the Flutter build
        // keep the same ids, so they're replaced, not doubled.
        assertEquals(692879320, alarmEntryId("1732000000000000", 0))
        assertEquals(692879327, alarmEntryId("1732000000000000", 7))
        assertEquals(409203318, alarmEntryId("abc", 8))
        assertEquals(AlarmEngine.notificationId("abc", 3), alarmEntryId("abc", 3))
    }

    @Test
    fun entryIdsByDay() {
        val alarm = ReadingAlarm("a", LocalTime.of(7, 0), book, 30, setOf(0, 2))
        assertEquals(listOf("Mon", "Wed", "Snooze"), alarmEntryIds(alarm).keys.toList())
    }

    @Test
    fun nextOccurrenceOfWeeklyAlarm() {
        val alarm = ReadingAlarm("a", LocalTime.of(7, 0), book, 30, setOf(0)) // Mondays
        val from = LocalDateTime.of(2026, 12, 2, 8, 0) // A Wednesday.
        assertEquals(LocalDateTime.of(2026, 12, 7, 7, 0), alarm.nextOccurrence(from))
        // Same day, earlier: today.
        assertEquals(LocalDateTime.of(2026, 12, 7, 7, 0), alarm.nextOccurrence(LocalDateTime.of(2026, 12, 7, 6, 59)))
    }

    @Test
    fun datedOneOff() {
        val alarm = ReadingAlarm("a", LocalTime.of(21, 30), book, 15, emptySet(), date = LocalDate.of(2026, 12, 24))
        assertEquals(LocalDateTime.of(2026, 12, 24, 21, 30), alarm.onceAt)
        assertEquals("Once · Thu 24 Dec", alarm.scheduleLabel)
    }

    @Test
    fun clashes() {
        val a = ReadingAlarm("a", LocalTime.of(7, 0), book, 30, setOf(0, 2))
        val b = ReadingAlarm("b", LocalTime.of(7, 0), book, 15, setOf(2, 4))
        val c = ReadingAlarm("c", LocalTime.of(7, 0), book, 15, setOf(4))
        assertTrue(a.clashesWith(b))
        assertFalse(a.clashesWith(c))
        assertFalse(a.clashesWith(a))
    }

    @Test
    fun alarmJsonRoundTripInFlutterFormat() {
        // As the Flutter app saved it.
        val saved = JSONObject(
            """{"id":"1732","hour":19,"minute":0,"bookId":"b1","durationMin":30,"repeatDays":[0,1,2,3,4,5,6],"enabled":true}""",
        )
        val alarm = ReadingAlarm.fromJson(saved) { if (it == "b1") book else null }!!
        assertEquals(LocalTime.of(19, 0), alarm.time)
        assertEquals("Every day", alarm.scheduleLabel)
        val again = ReadingAlarm.fromJson(alarm.toJson()) { book }
        assertEquals(alarm, again)
        assertNull(ReadingAlarm.fromJson(saved) { null })
    }

    @Test
    fun bookJsonRoundTrip() {
        val again = BookInfo.fromJson(book.copy(lastReadAt = LocalDateTime.of(2026, 11, 24, 16, 56, 15)).toJson())
        assertEquals(book.coverColors, again.coverColors)
        assertEquals(25, again.position)
        assertEquals(0.25f, again.progress, 0.0001f)
        assertEquals(LocalDateTime.of(2026, 11, 24, 16, 56, 15), again.lastReadAt)
    }

    @Test
    fun flutterDates() {
        assertEquals(LocalDateTime.of(2026, 11, 24, 16, 56, 15, 479446000), parseDateTime("2026-11-24T16:56:15.479446"))
        assertEquals(LocalDateTime.of(2026, 11, 24, 0, 0), parseDateTime("2026-11-24T00:00:00.000"))
        assertNull(parseDateTime(null))
        val s = ReadingSession.fromJson(JSONObject("""{"bookTitle":"Dune","startedAt":"2026-11-24T07:00:00.000","minutes":30}"""))
        assertEquals("stop", s.endReason)
    }

    @Test
    fun payloadRoundTrip() {
        val alarm = ReadingAlarm("a", LocalTime.of(6, 5), book, 15, setOf(1))
        val p = AlarmPayload.forAlarm(alarm)
        assertEquals("Dune · Read 15 min", p.body)
        assertEquals(p, AlarmPayload.decode(p.encode()))
        assertNull(AlarmPayload.decode("not json"))
    }

    @Test
    fun formatting() {
        assertEquals("12:05 AM", formatTime(LocalTime.of(0, 5)))
        assertEquals("7:30 PM", formatTime(LocalTime.of(19, 30)))
        assertEquals("04:59", formatClock(299))
        assertEquals("1:00:01", formatClock(3601))
    }

    @Test
    fun sentences() {
        assertEquals(
            listOf("Hello there.", "\"How are you?\" she asked.", "Fine!"),
            splitSentences("Hello there. \"How are you?\" she asked.\n\nFine!"),
        )
        // Abbreviation-like lower case after a full stop stays joined.
        assertEquals(listOf("See e.g. this one."), splitSentences("See e.g. this one."))
        val long = (1..120).joinToString(" ") { "word$it," }
        assertTrue(splitSentences(long).all { it.length <= 280 })
        assertTrue(splitSentences("   ").isEmpty())
    }

    @Test
    fun bookTextChapters() {
        val text = BookText(listOf("a", "b", "c", "d"), listOf(ChapterMark("One", 0), ChapterMark("Two", 2)))
        assertEquals("One", text.chapterAt(1))
        assertEquals("Two", text.chapterAt(3))
        assertEquals(text, BookText.fromJson(text.toJson()))
        assertNotNull(text.toJson().optJSONArray("sentences"))
    }
}
