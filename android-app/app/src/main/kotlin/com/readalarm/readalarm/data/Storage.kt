package com.readalarm.readalarm.data

import android.content.Context
import android.util.Log
import com.readalarm.readalarm.model.BookText
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/**
 * The app's files, in the same place and format as the Flutter app's
 * (path_provider's support directory is the app's files directory):
 * state.json, books/<id>.json and events.log. So this app, installed over
 * the Flutter one, keeps the user's books, alarms and history.
 */
class Storage(private val dir: File) {
    constructor(context: Context) : this(context.filesDir)

    /** Writes run one at a time, off the main thread. */
    private val writer = Executors.newSingleThreadExecutor()

    private val stateFile get() = File(dir, "state.json")
    private fun bookFile(id: String) = File(dir, "books/$id.json")

    fun loadState(): JSONObject? = try {
        if (stateFile.exists()) JSONObject(stateFile.readText()) else null
    } catch (e: Exception) {
        Log.w("ReadAlarm", "state.json unreadable", e)
        null // Start fresh rather than crash.
    }

    fun saveState(state: JSONObject) {
        val text = state.toString()
        writer.execute { writeAtomically(stateFile, text) }
    }

    fun loadBookText(id: String): BookText? = try {
        val f = bookFile(id)
        if (f.exists()) BookText.fromJson(JSONObject(f.readText())) else null
    } catch (e: Exception) {
        null
    }

    /** Saves the text now (on the calling thread: imports run in the background). */
    fun saveBookText(id: String, text: BookText) = writeAtomically(bookFile(id), text.toJson().toString())

    fun deleteBook(id: String) {
        writer.execute { bookFile(id).delete() }
    }

    /** Waits for queued writes (tests). */
    fun flush() {
        writer.submit {}.get()
    }

    /** A temp file renamed into place: a crash never leaves half a file. */
    private fun writeAtomically(file: File, text: String) {
        try {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        } catch (e: Exception) {
            Log.w("ReadAlarm", "Saving ${file.name} failed", e)
        }
    }
}

/** The app's activity log (events.log), for problem reports. */
object EventLog {
    const val MAX_LINES = 3000
    private val lines = ArrayList<String>()
    private var file: File? = null
    private var sinceTrim = 0
    private val writer = Executors.newSingleThreadExecutor()
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    @Synchronized
    fun open(dir: File) {
        if (file != null) return
        val f = File(dir, "events.log")
        file = f
        try {
            if (f.exists()) lines.addAll(f.readLines().takeLast(MAX_LINES))
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun add(event: String) {
        val line = "${LocalDateTime.now().format(stamp)} $event"
        lines += line
        if (lines.size > MAX_LINES) lines.subList(0, lines.size - MAX_LINES).clear()
        val f = file ?: return
        val snapshot = if (++sinceTrim >= 500) {
            sinceTrim = 0
            lines.joinToString("\n")
        } else {
            null
        }
        writer.execute {
            try {
                if (snapshot != null) f.writeText(snapshot + "\n") else f.appendText(line + "\n")
            } catch (_: Exception) {
            }
        }
    }

    @Synchronized
    fun lines(): List<String> = ArrayList(lines)
}

fun logEvent(event: String) = EventLog.add(event)
