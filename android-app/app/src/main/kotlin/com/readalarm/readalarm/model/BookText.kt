package com.readalarm.readalarm.model

import org.json.JSONArray
import org.json.JSONObject

/** The readable content of an imported book: its sentences in reading
 *  order and where each chapter starts. Saved as books/<id>.json. */
data class BookText(
    val sentences: List<String>,
    /** Chapter starts, sorted by [ChapterMark.start]. */
    val chapters: List<ChapterMark> = emptyList(),
) {
    /** Title of the chapter containing sentence [index], or "" if none. */
    fun chapterAt(index: Int): String {
        var title = ""
        for (c in chapters) {
            if (c.start > index) break
            title = c.title
        }
        return title
    }

    fun toJson(): JSONObject = JSONObject()
        .put("sentences", JSONArray(sentences))
        .put("chapters", JSONArray(chapters.map { JSONObject().put("title", it.title).put("start", it.start) }))

    companion object {
        fun fromJson(o: JSONObject): BookText {
            val s = o.getJSONArray("sentences")
            val c = o.optJSONArray("chapters") ?: JSONArray()
            return BookText(
                sentences = List(s.length()) { s.getString(it) },
                chapters = List(c.length()) {
                    val m = c.getJSONObject(it)
                    ChapterMark(m.getString("title"), m.getInt("start"))
                },
            )
        }
    }
}

data class ChapterMark(val title: String, /** Index of its first sentence. */ val start: Int)

/** Sentences longer than this are split further, so each speech request
 *  stays short and pausing or skipping feels responsive. */
const val MAX_SENTENCE_LENGTH = 280

private val WHITESPACE = Regex("\\s+")

// Java's look-behind must be bounded: up to 3 closing quotes/brackets.
private val SENTENCE_END = Regex("(?<=[.!?…][\"'”’)\\]]{0,3})\\s+(?=[\"“‘'(\\[]*[A-Z0-9À-ÖØ-Þ])")

/** Splits prose into sentences for text-to-speech. */
fun splitSentences(text: String): List<String> {
    val normalized = text.replace(WHITESPACE, " ").trim()
    if (normalized.isEmpty()) return emptyList()
    return normalized.split(SENTENCE_END).flatMap { chunk(it.trim()) }.filter { it.isNotEmpty() }
}

private fun chunk(sentence: String): List<String> {
    val out = mutableListOf<String>()
    var rest = sentence
    while (rest.length > MAX_SENTENCE_LENGTH) {
        // Prefer breaking after punctuation, then at a space.
        var cut = -1
        for (mark in listOf(';', ':', ',', ' ')) {
            cut = rest.lastIndexOf(mark, MAX_SENTENCE_LENGTH)
            if (cut > MAX_SENTENCE_LENGTH / 3) break
        }
        if (cut <= 0) cut = MAX_SENTENCE_LENGTH
        out += rest.substring(0, minOf(cut + 1, rest.length)).trim()
        rest = rest.substring(minOf(cut + 1, rest.length)).trim()
    }
    if (rest.isNotEmpty()) out += rest
    return out
}
