package com.readalarm.readalarm.reading

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.readalarm.readalarm.AppState
import com.readalarm.readalarm.data.logEvent
import com.readalarm.readalarm.model.BookInfo
import com.readalarm.readalarm.model.BookText
import com.readalarm.readalarm.model.ReadingSession
import java.time.LocalDateTime
import kotlin.math.max

/** A finished reading session, for the Session complete screen. */
data class CompletedSession(val bookId: String, val minutes: Int, val progressBefore: Float, val reason: String)

enum class ReadingStart { STARTED, MISSING_TEXT, DAILY_LIMIT }

/**
 * Reads a book aloud, tracks the session clock and saves the position as
 * it goes. Sentences are queued with the speech engine [QUEUE_AHEAD] at a
 * time so reading carries on with the screen locked; time is measured by
 * the clock, so pauses of the app still count.
 */
class Reader(private val state: AppState) {
    companion object {
        const val QUEUE_AHEAD = 40
    }

    private val main = Handler(Looper.getMainLooper())

    var bookId by mutableStateOf<String?>(null)
        private set
    var text by mutableStateOf<BookText?>(null)
        private set
    var index by mutableIntStateOf(0)
        private set
    var playing by mutableStateOf(false)
        private set
    var durationMin by mutableStateOf<Int?>(null)
        private set
    var lastCompleted by mutableStateOf<CompletedSession?>(null)

    /** Bumped every second while active, so the UI's clock updates. */
    var tick by mutableLongStateOf(0L)
        private set

    private var startedAt: LocalDateTime? = null
    private var progressBefore = 0f
    private var banked = 0L
    private var playingSince: Long? = null
    private var countedUntil: Long? = null
    private var queuedUntil = 0
    private var generation = 0
    private var beatMinute = 0L
    private var ending = false

    val active get() = bookId != null
    val book: BookInfo? get() = bookId?.let(state::findBook)

    private fun now() = SystemClock.elapsedRealtime()

    /** Milliseconds read this session. */
    val elapsedMs: Long get() = playingSince?.let { banked + now() - it } ?: banked

    /** Milliseconds left, or null for an open-ended session. */
    val remainingMs: Long? get() = durationMin?.let { it * 60_000L - elapsedMs }

    val currentSentence: String
        get() {
            val t = text ?: return ""
            if (t.sentences.isEmpty()) return ""
            return t.sentences[index.coerceIn(0, t.sentences.size - 1)]
        }

    val progress: Float
        get() {
            val count = text?.sentences?.size ?: 0
            return if (count == 0) 0f else (index.toFloat() / count).coerceIn(0f, 1f)
        }

    val chapter: String get() = text?.chapterAt(index).orEmpty()

    private val ticker = object : Runnable {
        override fun run() {
            if (!active) return
            tickNow()
            main.postDelayed(this, 1000)
        }
    }

    /** Starts reading [book] from its saved position; any other session ends first. */
    fun start(book: BookInfo, durationMin: Int? = null): ReadingStart {
        if (state.dailyLimitReached) {
            logEvent("Reading refused: today's free minutes are used up")
            return ReadingStart.DAILY_LIMIT
        }
        val latest = state.findBook(book.id) ?: book
        if (bookId == latest.id) {
            this.durationMin = durationMin ?: this.durationMin
            if (!playing) resume()
            return ReadingStart.STARTED
        }
        if (active) finish("stop")
        val loaded = state.textFor(latest.id)
        if (loaded == null || loaded.sentences.isEmpty()) {
            logEvent("Reading refused: no text for \"${latest.title}\"")
            return ReadingStart.MISSING_TEXT
        }
        bookId = latest.id
        text = loaded
        index = if (latest.isFinished) 0 else latest.position.coerceIn(0, loaded.sentences.size - 1)
        this.durationMin = durationMin
        banked = 0
        playingSince = null
        lastCompleted = null
        startedAt = LocalDateTime.now()
        progressBefore = if (latest.isFinished) 0f else latest.progress
        beatMinute = 0
        main.removeCallbacks(ticker)
        main.postDelayed(ticker, 1000)
        resume()
        logEvent(
            "Reading started: \"${latest.title}\" at sentence $index of ${loaded.sentences.size}, ${durationMin ?: "no"} min limit",
        )
        return ReadingStart.STARTED
    }

    private fun tickNow() {
        if (!active || ending) return
        countReading()
        val limit = durationMin
        if (limit != null && elapsedMs >= limit * 60_000L) return endOnTimer("duration")
        if (state.dailyLimitReached) {
            // An alarm session whose time is (all but) up as the free minutes
            // run out simply ends: it's complete, not cut short.
            val left = remainingMs
            return endOnTimer(if (left != null && left <= 5_000L) "duration" else "limit")
        }
        val minute = elapsedMs / 60_000
        if (minute > beatMinute) {
            beatMinute = minute
            // A heartbeat for diagnostics: if these stop while reading, the phone paused the app.
            logEvent("Still reading: sentence $index, $minute min, ${if (playing) "playing" else "paused"}")
            updateNotification()
        }
        tick++
    }

    private fun countReading() {
        val n = now()
        val from = countedUntil
        countedUntil = if (playing) n else null
        if (playing && from != null) state.countFreeReading(n - from)
    }

    fun resume() {
        if (!active || playing) return
        playing = true
        playingSince = now()
        countedUntil = playingSince
        updateNotification()
        speakFromHere()
    }

    fun pause() {
        if (!active || !playing) return
        countReading()
        banked = elapsedMs
        playingSince = null
        playing = false
        countedUntil = null
        generation++
        updateNotification()
        state.speech.stop()
        savePosition()
    }

    fun toggle() = if (playing) pause() else resume()

    /** Moves [delta] sentences back or forward. */
    fun skip(delta: Int) {
        val count = text?.sentences?.size ?: 0
        if (!active || count == 0) return
        index = (index + delta).coerceIn(0, count - 1)
        savePosition()
        if (playing) speakFromHere()
    }

    /** Re-applies voice, speed and pitch from the current sentence. */
    fun applyVoiceSettings() {
        if (active && playing) speakFromHere()
    }

    private fun speakFromHere() {
        val g = ++generation
        val speech = state.speech
        speech.onDone = { gen, i -> onSentenceDone(gen, i) }
        speech.onError = { gen -> onSpeechError(gen) }
        speech.configure(state.speed, state.effectivePitch, state.effectiveVoice)
        queuedUntil = index
        speech.play(g, index, nextBatch())
    }

    private fun nextBatch(): List<String> {
        val sentences = text?.sentences ?: return emptyList()
        val start = queuedUntil
        val end = (index + QUEUE_AHEAD).coerceAtMost(sentences.size)
        if (start >= end) return emptyList()
        queuedUntil = end
        return sentences.subList(start, end).toList()
    }

    private fun onSentenceDone(g: Int, i: Int) {
        if (g != generation || !active || !playing) return
        index = i + 1
        savePosition()
        if (index >= (text?.sentences?.size ?: 0)) {
            finish("finished")
            return
        }
        // Keep the engine's queue topped up.
        if (queuedUntil - index < QUEUE_AHEAD / 2) {
            val first = queuedUntil
            val batch = nextBatch()
            if (batch.isNotEmpty()) state.speech.enqueue(g, first, batch)
        }
    }

    private fun onSpeechError(g: Int) {
        logEvent("ERROR text-to-speech reported an error at sentence $index")
        if (g == generation) pause()
    }

    private fun savePosition() {
        bookId?.let { state.updatePosition(it, index) }
    }

    private fun updateNotification() {
        val b = book ?: return
        val left = remainingMs
        val text = listOfNotNull(
            if (playing) "Reading aloud" else "Paused",
            left?.let { "${it / 60_000 + 1} min left" },
        ).joinToString(" · ")
        ReadingService.show(state.context, b.title, text, playing)
    }

    /** Ends a session whose time is up, after letting queued "sentence done"
     *  callbacks arrive so the saved position matches what was read. */
    private fun endOnTimer(reason: String) {
        ending = true
        main.postDelayed({
            ending = false
            if (active) finish(reason)
        }, 300)
    }

    /** Ends the session, saves progress and records it. reason: duration | stop | finished | limit. */
    fun finish(reason: String): CompletedSession? {
        val id = bookId ?: return null
        countReading()
        banked = elapsedMs
        playingSince = null
        countedUntil = null
        generation++
        main.removeCallbacks(ticker)
        playing = false
        savePosition()
        state.speech.onDone = null
        state.speech.onError = null
        state.speech.stop()
        ReadingService.hide(state.context)

        val readMs = banked
        // To the nearest minute: 901 s is 15 min, not 16.
        val minutes = max(1, ((readMs + 30_000L) / 60_000L).toInt())
        logEvent("Reading ended ($reason) after ${readMs / 1000}s at sentence $index")
        val b = state.findBook(id)
        if (b != null && readMs > 0) {
            state.addSession(ReadingSession(b.title, startedAt ?: LocalDateTime.now(), minutes, reason))
        }
        val completed = CompletedSession(id, minutes, progressBefore, reason)
        lastCompleted = completed
        bookId = null
        text = null
        durationMin = null
        return completed
    }
}
