package com.readalarm.readalarm.reading

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.readalarm.readalarm.data.logEvent
import org.json.JSONObject
import java.util.Locale

/** A text-to-speech voice. Saved as {"name", "locale"}, as before. */
data class VoiceOption(val name: String, val locale: String) {
    /** "English (US) · iob". */
    val label: String
        get() {
            val parts = locale.replace('_', '-').split('-')
            val language = Locale(parts.first()).getDisplayLanguage(Locale.ENGLISH).ifEmpty { parts.first() }
            val region = if (parts.size > 1) " (${parts[1].uppercase()})" else ""
            // Android names look like "en-us-x-iob-local"; keep the distinctive bit.
            val variant = Regex("-x-([a-z0-9]+)").find(name)?.groupValues?.get(1) ?: name
            return "$language$region · $variant"
        }

    fun toJson(): JSONObject = JSONObject().put("name", name).put("locale", locale)

    companion object {
        fun fromJson(o: Any?): VoiceOption? {
            if (o !is JSONObject) return null
            val name = o.optString("name"); val locale = o.optString("locale")
            return if (name.isEmpty() || locale.isEmpty()) null else VoiceOption(name, locale)
        }
    }
}

/**
 * Android's text-to-speech. Sentences are queued with ids "generation:index"
 * so the reader can ignore callbacks from a queue it has replaced.
 * Callbacks arrive on the main thread.
 */
class Speech(context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var ready = false
    private val whenReady = mutableListOf<() -> Unit>()

    /** (generation, index) of a sentence finished. */
    var onDone: ((Int, Int) -> Unit)? = null
    var onError: ((Int) -> Unit)? = null

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        main.post {
            ready = status == TextToSpeech.SUCCESS
            if (!ready) logEvent("ERROR text-to-speech couldn't start ($status)")
            whenReady.toList().forEach { it() }
            whenReady.clear()
        }
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                val (g, i) = parse(utteranceId) ?: return
                main.post { onDone?.invoke(g, i) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val (g, _) = parse(utteranceId) ?: return
                main.post { onError?.invoke(g) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                logEvent("ERROR text-to-speech error $errorCode")
                val (g, _) = parse(utteranceId) ?: return
                main.post { onError?.invoke(g) }
            }
        })
    }

    private fun parse(id: String?): Pair<Int, Int>? {
        val parts = id?.split(':') ?: return null
        if (parts.size != 2) return null
        return (parts[0].toIntOrNull() ?: return null) to (parts[1].toIntOrNull() ?: return null)
    }

    /** Runs [action] once the engine has started. */
    fun whenReady(action: () -> Unit) {
        if (ready) action() else whenReady += action
    }

    fun voices(): List<VoiceOption> = try {
        tts.voices.orEmpty()
            .filter { !it.isNetworkConnectionRequired }
            .map { VoiceOption(it.name, it.locale.toLanguageTag()) }
            .sortedBy { it.label }
    } catch (e: Exception) {
        emptyList()
    }

    fun configure(speed: Float, pitch: Float, voice: VoiceOption?) {
        tts.setSpeechRate(speed)
        tts.setPitch(pitch)
        try {
            val v = voice?.let { wanted -> tts.voices?.firstOrNull { it.name == wanted.name } }
            tts.voice = v ?: tts.defaultVoice ?: return
        } catch (_: Exception) {
        }
    }

    /** Replaces the queue with [sentences], numbered from [first]. */
    fun play(generation: Int, first: Int, sentences: List<String>) {
        whenReady {
            sentences.forEachIndexed { i, s ->
                speak(s, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, "$generation:${first + i}")
            }
        }
    }

    /** Adds [sentences], numbered from [first], to the queue. */
    fun enqueue(generation: Int, first: Int, sentences: List<String>) {
        sentences.forEachIndexed { i, s -> speak(s, TextToSpeech.QUEUE_ADD, "$generation:${first + i}") }
    }

    /** A one-off line (voice preview). */
    fun say(text: String) = whenReady { speak(text, TextToSpeech.QUEUE_FLUSH, "preview") }

    private fun speak(text: String, mode: Int, id: String) {
        tts.speak(text, mode, Bundle(), id)
    }

    fun stop() {
        tts.stop()
    }
}
