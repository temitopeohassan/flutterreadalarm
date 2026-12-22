package com.readalarm.readalarm.services

import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.readalarm.readalarm.AppState
import com.readalarm.readalarm.data.logEvent
import com.readalarm.readalarm.model.BookInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Importing a book. Runs in the app's own scope, not a screen's, so it
 * keeps going when the import sheet closes or the screen changes (an
 * import was once cancelled that way). The sheet just shows its state.
 */
class BookImport(private val state: AppState) {
    enum class Stage { IDLE, EXTRACTING, DONE, FAILED }

    companion object {
        private const val MAX_BYTES = 100L * 1024 * 1024
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var stage by mutableStateOf(Stage.IDLE)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var book by mutableStateOf<BookInfo?>(null)
        private set
    var error by mutableStateOf("")
        private set

    /** Whether the user is looking at the import (else it tells them when done). */
    var watched = false

    fun start(uri: Uri) {
        if (stage == Stage.EXTRACTING) return
        stage = Stage.EXTRACTING
        progress = 0f
        book = null
        error = ""
        val context = state.context
        scope.launch {
            try {
                val (name, extracted, format) = withContext(Dispatchers.IO) {
                    val resolver = context.contentResolver
                    var name = "Book"
                    var size = -1L
                    resolver.query(uri, null, null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) ?: name }
                            c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { size = c.getLong(it) }
                        }
                    }
                    if (size > MAX_BYTES) throw BookImportException("This file is over 100 MB. Choose a smaller one.")
                    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw BookImportException("This file couldn't be opened.")
                    // By content: the picker's type and the name can be wrong.
                    val format = when {
                        bytes.size > 4 && String(bytes, 0, 4, Charsets.ISO_8859_1) == "%PDF" -> "PDF"
                        bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() -> "EPUB"
                        name.endsWith(".pdf", true) -> "PDF"
                        else -> throw BookImportException("Choose a PDF or EPUB file.")
                    }
                    val result = BookExtractor.extract(context, bytes, format) { p -> scope.launch { progress = p } }
                    Triple(name, result, format)
                }
                val id = withContext(Dispatchers.IO) { state.saveExtracted(extracted) }
                val added = state.addExtractedBook(id, name, format, extracted)
                book = added
                stage = Stage.DONE
                if (!watched) state.notice = "\"${added.title}\" is ready in your library."
            } catch (e: BookImportException) {
                fail(e.message.orEmpty(), "Import failed: ${e.message}")
            } catch (e: Throwable) {
                fail(
                    "Something went wrong reading this file. (${e.javaClass.simpleName})",
                    "ERROR import failed: ${e.javaClass.simpleName} ${e.message}",
                )
            }
        }
    }

    private fun fail(message: String, log: String) {
        error = message
        stage = Stage.FAILED
        logEvent(log)
        if (!watched) state.notice = "A book couldn't be imported: $message"
    }

    /** Back to the start, once the result has been seen. */
    fun reset() {
        if (stage != Stage.EXTRACTING) stage = Stage.IDLE
    }
}
