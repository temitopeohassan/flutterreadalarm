package com.readalarm.readalarm

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.readalarm.readalarm.data.Storage
import com.readalarm.readalarm.data.logEvent
import com.readalarm.readalarm.model.AlarmPayload
import com.readalarm.readalarm.model.BookInfo
import com.readalarm.readalarm.model.BookText
import com.readalarm.readalarm.model.ReadingAlarm
import com.readalarm.readalarm.model.ReadingSession
import com.readalarm.readalarm.model.coverPalette
import com.readalarm.readalarm.model.formatTime
import com.readalarm.readalarm.reading.Reader
import com.readalarm.readalarm.reading.Speech
import com.readalarm.readalarm.reading.VoiceOption
import com.readalarm.readalarm.services.Billing
import com.readalarm.readalarm.services.BillingEvent
import com.readalarm.readalarm.services.BillingEventKind
import com.readalarm.readalarm.services.BuyResult
import com.readalarm.readalarm.services.ExtractedBook
import com.readalarm.readalarm.services.Permissions
import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** An alarm the user opened: "open" (show the reminder) or "start" (read now). */
data class AlarmLaunch(val payload: AlarmPayload, val action: String)

enum class AlarmSaveStatus { SAVED, LIMIT_REACHED, IN_PAST, CLASH }

data class AlarmSaveResult(val status: AlarmSaveStatus, val clash: ReadingAlarm? = null)

/** A ring Android never delivered, for the warning on Home. */
data class MissedRing(val alarmId: String, val bookTitle: String, val due: LocalDateTime)

/** Auto-start, as far as ReadAlarm can tell. */
enum class AutoStartState {
    /** The phone has no auto-start setting (Pixel and most others). */
    NOT_NEEDED,

    /** The setting's screen opened and the user said it's on. */
    CONFIRMED,

    /** The phone wouldn't let ReadAlarm open the screen; the user says they turned it on there. */
    SELF_REPORTED,

    /** Not done yet, or an alarm was missed since. */
    NEEDED,
}

/**
 * The app's state, saved to state.json (the Flutter app's format) after
 * every change. Compose reads it directly: fields are snapshot state.
 * Used on the main thread.
 */
class AppState(val context: Context) {
    companion object {
        const val FREE_BOOK_LIMIT = 3
        const val FREE_ALARM_LIMIT = 1
        const val MAX_STORED_SESSIONS = 1000
        val FREE_DAILY_READING: Duration = Duration.ofMinutes(15)
        val SNOOZE: Duration = Duration.ofMinutes(10)

        /** How often returning to the app checks every alarm again. */
        val RESYNC_COOLDOWN: Duration = Duration.ofMinutes(1)

        /** Brands known to close apps for memory and drop their alarms. */
        private val STRICT_BRANDS = listOf(
            "tecno", "infinix", "itel", "transsion", "xiaomi", "redmi", "poco", "oppo", "realme", "oneplus",
            "vivo", "iqoo", "huawei", "honor",
        )
        val PERMISSION_KEYS = listOf("notifications", "exactAlarm", "battery", "autoStart")

        /** Phones with a maker's auto-start or background-launch setting. */
        private val AUTO_START_BRANDS = STRICT_BRANDS + listOf("samsung", "asus", "meizu", "letv", "leeco", "nokia", "hmd")
    }

    private val main = Handler(Looper.getMainLooper())
    val storage = Storage(context)
    val backend = Backend(context)
    val alarmScheduler = AlarmScheduler(context)
    val speech = Speech(context)
    val billing = Billing(context) { e -> main.post { onBilling(e) } }
    val reader = Reader(this)
    val bookImport = com.readalarm.readalarm.services.BookImport(this)

    /** The screen in front, for permission requests and purchases. */
    var activity: Activity? = null

    var onboardingDone by mutableStateOf(false)
        private set
    var purchased by mutableStateOf(false)
        private set
    var storePrices by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    /** A short message for the UI to show (a purchase, a finished import). */
    var notice by mutableStateOf<String?>(null)

    /** Premium: bought, or during the free trial. */
    val isPremium: Boolean get() = purchased || trialActive

    /** When the free Premium trial ends (ms); 0 before it has started. */
    var trialEndsAt by mutableStateOf(0L)
        private set
    var trialActive by mutableStateOf(false)
        private set

    /** The trial's end has been handled (alarms trimmed), once. */
    private var trialEndHandled = false

    val books = mutableStateListOf<BookInfo>()
    val alarms = mutableStateListOf<ReadingAlarm>()
    val sessions = mutableStateListOf<ReadingSession>()

    var voice by mutableStateOf<VoiceOption?>(null)
        private set
    var voices by mutableStateOf<List<VoiceOption>>(emptyList())
        private set
    var speed by mutableStateOf(1.0f)
        private set
    var pitch by mutableStateOf(1.0f)
        private set

    private var freeReadDay by mutableStateOf("")
    private var freeReadSeconds by mutableStateOf(0L)

    /** Flutter-era "confirmed" flag: set even when no screen opened, so not trusted. */
    var autoStartConfirmed by mutableStateOf(false)
        private set

    /** A maker's settings screen really opened (or the user launched it). */
    var autoStartScreenOpened by mutableStateOf(false)
        private set
    var autoStartConfirmedAt by mutableStateOf(0L)
        private set
    var autoStartSelfReportedAt by mutableStateOf(0L)
        private set

    /** Rings Android never delivered, not yet dismissed on Home. */
    var missedRings by mutableStateOf<List<MissedRing>>(emptyList())
        private set
    private var missedSeenUntil = 0L
    var keepAlarmsReadyChoice by mutableStateOf<Boolean?>(null)
        private set

    val permissions = mutableStateMapOf<String, Boolean>().apply { PERMISSION_KEYS.forEach { put(it, false) } }

    /** An alarm the user opened, waiting for the UI. */
    var pendingAlarm by mutableStateOf<Pair<ReadingAlarm, String>?>(null)

    private val texts = HashMap<String, BookText>()
    private var saveQueued = false

    // ---- Start-up ----------------------------------------------------------

    fun load() {
        storage.loadState()?.let(::restore)
        alarmScheduler.setStandby(keepAlarmsReady)
        refreshPurchases()
        loadPrices()
        refreshPermissions()
        speech.whenReady { loadVoices() }
        checkTrial()
        applyFreeAlarmLimit()
        resyncAlarms()
        refreshMissed()
        logEvent(
            "App started (Kotlin ${BuildConfig.VERSION_NAME}). ${alarms.count { it.enabled }} alarm(s) on, Premium: $isPremium",
        )
    }

    // ---- Persistence -------------------------------------------------------

    fun toJson(): JSONObject = JSONObject()
        .put("version", 1)
        .put("onboardingDone", onboardingDone)
        .put("isPremium", purchased)
        .put("trialEndsAt", trialEndsAt)
        .put("trialEndHandled", trialEndHandled)
        .put("freeReadDay", freeReadDay)
        .put("freeReadSeconds", freeReadSeconds)
        .put("autoStartConfirmed", autoStartConfirmed)
        .put("autoStartScreenOpened", autoStartScreenOpened)
        .put("autoStartConfirmedAt", autoStartConfirmedAt)
        .put("autoStartSelfReportedAt", autoStartSelfReportedAt)
        .put("missedSeenUntil", missedSeenUntil)
        .put("keepAlarmsReady", keepAlarmsReadyChoice ?: JSONObject.NULL)
        .put("voice", voice?.toJson() ?: JSONObject.NULL)
        .put("speed", speed.toDouble())
        .put("pitch", pitch.toDouble())
        .put("books", JSONArray(books.map { it.toJson() }))
        .put("alarms", JSONArray(alarms.map { it.toJson() }))
        .put("sessions", JSONArray(sessions.map { it.toJson() }))

    private fun restore(o: JSONObject) {
        onboardingDone = o.optBoolean("onboardingDone")
        purchased = o.optBoolean("isPremium")
        trialEndsAt = o.optLong("trialEndsAt")
        trialEndHandled = o.optBoolean("trialEndHandled")
        freeReadDay = o.optString("freeReadDay")
        freeReadSeconds = o.optLong("freeReadSeconds")
        autoStartConfirmed = o.optBoolean("autoStartConfirmed")
        autoStartScreenOpened = o.optBoolean("autoStartScreenOpened")
        autoStartConfirmedAt = o.optLong("autoStartConfirmedAt")
        autoStartSelfReportedAt = o.optLong("autoStartSelfReportedAt")
        missedSeenUntil = o.optLong("missedSeenUntil")
        keepAlarmsReadyChoice = if (o.isNull("keepAlarmsReady") || !o.has("keepAlarmsReady")) null else o.optBoolean("keepAlarmsReady")
        voice = VoiceOption.fromJson(o.opt("voice"))
        speed = o.optDouble("speed", 1.0).toFloat()
        pitch = o.optDouble("pitch", 1.0).toFloat()
        fun list(key: String) = o.optJSONArray(key)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
        books.clear()
        books.addAll(list("books").mapNotNull { runCatching { BookInfo.fromJson(it) }.getOrNull() })
        alarms.clear()
        alarms.addAll(list("alarms").mapNotNull { runCatching { ReadingAlarm.fromJson(it, ::findBook) }.getOrNull() })
        sessions.clear()
        sessions.addAll(list("sessions").mapNotNull { runCatching { ReadingSession.fromJson(it) }.getOrNull() })
    }

    /** Saves once per main-loop turn, however many changes were made. */
    private fun changed() {
        if (saveQueued) return
        saveQueued = true
        main.post {
            saveQueued = false
            storage.saveState(toJson())
        }
    }

    // ---- Derived -----------------------------------------------------------

    val canAddBook get() = isPremium || books.size < FREE_BOOK_LIMIT
    val canAddAlarm get() = isPremium || alarms.size < FREE_ALARM_LIMIT
    val has60MinAccess get() = isPremium
    val allPermissionsGranted get() = permissions.values.all { it }

    fun minutesOnDay(day: LocalDate): Int = sessions.filter { it.startedAt.toLocalDate() == day }.sumOf { it.minutes }

    val minutesThisWeek: Int
        get() = (0 until 7).sumOf { minutesOnDay(LocalDate.now().minusDays(it.toLong())) }

    val streakDays: Int
        get() {
            var streak = 0
            for (i in 0 until 365) {
                if (minutesOnDay(LocalDate.now().minusDays(i.toLong())) > 0) streak++ else if (i > 0) break
            }
            return streak
        }

    val nextAlarm: ReadingAlarm?
        get() {
            val now = LocalDateTime.now()
            return alarms.filter { it.enabled }.minByOrNull { it.nextOccurrence(now) }
        }

    fun findBook(id: String): BookInfo? = books.firstOrNull { it.id == id }

    /** Whether the alarm standby runs: on by default on strict brands. */
    val keepAlarmsReady: Boolean
        get() = keepAlarmsReadyChoice ?: STRICT_BRANDS.any { Build.BRAND.lowercase().contains(it) || Build.MANUFACTURER.lowercase().contains(it) }

    fun setKeepAlarmsReady(on: Boolean) {
        keepAlarmsReadyChoice = on
        changed()
        logEvent("Keep alarms ready: ${if (on) "on" else "off"}")
        alarmScheduler.setStandby(on)
    }

    // ---- Onboarding, Premium, permissions ----------------------------------

    fun completeOnboarding() {
        onboardingDone = true
        changed()
    }

    fun setPremium(value: Boolean) {
        if (purchased == value) return
        purchased = value
        changed()
        if (!value) applyFreeAlarmLimit()
    }

    fun loadPrices() = billing.prices { p -> main.post { if (p.isNotEmpty()) storePrices = p } }

    /** Asks Google Play which subscriptions are active: [then] gets whether
     *  Premium is owned, or null if Play couldn't be reached. */
    fun refreshPurchases(then: (Boolean?) -> Unit = {}) = billing.ownedPremium { owned ->
        main.post {
            if (owned != null) setPremium(owned.isNotEmpty())
            then(owned?.isNotEmpty())
        }
    }

    fun buyPremium(productId: String, then: (BuyResult) -> Unit) {
        val a = activity ?: return then(BuyResult.UNAVAILABLE)
        billing.buy(a, productId) { r -> main.post { then(r) } }
    }

    private fun onBilling(e: BillingEvent) {
        logEvent("Purchase ${e.kind.name.lowercase()} ${e.productId.orEmpty()} ${e.message.orEmpty()}")
        when (e.kind) {
            BillingEventKind.PURCHASED -> {
                if (!purchased) notice = "Welcome to Premium!"
                setPremium(true)
            }
            BillingEventKind.PENDING -> notice = "Payment pending. Premium starts as soon as Google Play confirms it."
            BillingEventKind.FAILED -> notice = "The purchase didn't go through. ${e.message ?: "Please try again."}"
            BillingEventKind.CANCELLED -> {}
        }
    }

    // ---- Free Premium trial ------------------------------------------------

    /** Whole days left in the trial (at least 1 while it's on). */
    val trialDaysLeft: Int
        get() = if (!trialActive) 0 else
            ((trialEndsAt - System.currentTimeMillis() + 86_399_999L) / 86_400_000L).toInt().coerceAtLeast(1)

    private val trialCheck = Runnable { checkTrial() }

    /**
     * Starts the trial the first time this build opens, keeps [trialActive]
     * current, and handles its end once: without a purchase, only the
     * first alarm set is kept. Run at start-up, on return to the app, and
     * at the trial's end if the app is open then.
     */
    fun checkTrial() {
        val now = System.currentTimeMillis()
        val days = BuildConfig.TRIAL_DAYS
        if (days > 0 && trialEndsAt == 0L && !purchased) {
            trialEndsAt = now + days * 86_400_000L
            changed()
            logEvent("Premium trial started: $days days, until ${java.util.Date(trialEndsAt)}")
        }
        trialActive = trialEndsAt > now
        main.removeCallbacks(trialCheck)
        if (trialActive && trialEndsAt - now < 86_400_000L) main.postDelayed(trialCheck, trialEndsAt - now + 1_000L)
        if (!trialActive && trialEndsAt > 0L && !trialEndHandled) {
            trialEndHandled = true
            changed()
            logEvent("Premium trial ended${if (purchased) " (Premium bought)" else ""}")
            if (!purchased) endTrial()
        }
    }

    /** The trial ended without a purchase: only the first alarm set stays. */
    private fun endTrial() {
        val first = alarms.firstOrNull()
        val extra = alarms.drop(1).toList()
        extra.forEach(::deleteAlarm)
        // 60-minute sessions are Premium: the kept alarm reads for 30.
        if (first != null && first.durationMin > 30) upsertAlarm(first.copy(durationMin = 30))
        logEvent("Trial end: kept alarm ${first?.id ?: "none"}, deleted ${extra.size}: ${extra.joinToString { it.id }}")
        notice = "Your free Premium trial has ended." +
            if (first != null) " Your first alarm (${formatTime(first.time)}) is kept" +
                (if (extra.isEmpty()) "." else "; the other ${extra.size} ${if (extra.size == 1) "was" else "were"} deleted.")
            else ""
    }

    /** Without Premium, alarms beyond the free limit are switched off
     *  (the earliest-added stay on) and cancelled. */
    private fun applyFreeAlarmLimit() {
        if (isPremium) return
        var on = 0
        for (i in alarms.indices) {
            if (!alarms[i].enabled) continue
            if (++on > FREE_ALARM_LIMIT) {
                alarms[i] = alarms[i].copy(enabled = false)
                schedule(alarms[i])
                changed()
            }
        }
    }

    private var lastMissing: String? = null

    fun refreshPermissions() {
        permissions.putAll(Permissions.status(context))
        permissions["autoStart"] = autoStartState != AutoStartState.NEEDED
        val missing = permissions.filterValues { !it }.keys.sorted()
        if (missing.joinToString() != lastMissing) {
            lastMissing = missing.joinToString()
            logEvent("Permissions: ${if (missing.isEmpty()) "all OK" else "missing ${missing.joinToString()}"}")
        }
    }

    fun requestPermission(key: String) {
        if (key == "autoStart") return // See confirmAutoStart.
        activity?.let { Permissions.request(it, key) }
        refreshPermissions()
    }

    /** Whether this phone's maker has an auto-start setting to turn on. */
    val needsAutoStart: Boolean
        get() {
            val b = "${Build.BRAND} ${Build.MANUFACTURER}".lowercase()
            return AUTO_START_BRANDS.any { b.contains(it) }
        }

    val autoStartState: AutoStartState
        get() {
            if (!needsAutoStart) return AutoStartState.NOT_NEEDED
            // A ring missed since the user's confirmation: it isn't working.
            val lastMiss = alarmScheduler.missed().maxOfOrNull { it.due } ?: 0L
            return when {
                autoStartConfirmedAt > 0 && lastMiss < autoStartConfirmedAt -> AutoStartState.CONFIRMED
                autoStartSelfReportedAt > 0 && lastMiss < autoStartSelfReportedAt -> AutoStartState.SELF_REPORTED
                else -> AutoStartState.NEEDED
            }
        }

    /** The maker's settings screen really showed ([AutoStart.open]). */
    fun autoStartOpened() {
        if (autoStartScreenOpened) return
        autoStartScreenOpened = true
        changed()
    }

    /**
     * The user says auto-start is on. Recorded as confirmed only if the
     * settings screen really opened; otherwise as the user's own report
     * (ReadAlarm couldn't open the screen to check). A missed ring later
     * undoes either.
     */
    fun confirmAutoStart() {
        val now = System.currentTimeMillis()
        if (autoStartScreenOpened) {
            autoStartConfirmedAt = now
            logEvent("Auto-start: confirmed by the user after the settings screen opened")
        } else {
            autoStartSelfReportedAt = now
            logEvent("Auto-start: user says it's on (ReadAlarm couldn't open the setting to check)")
        }
        changed()
        refreshPermissions()
    }

    // ---- Missed rings -------------------------------------------------------

    /** Reads the alarm engine's missed rings (both processes record them). */
    fun refreshMissed() {
        val all = alarmScheduler.missed()
        val fresh = all.filter { it.due > missedSeenUntil }.mapNotNull { m ->
            val p = AlarmPayload.decode(m.payload) ?: return@mapNotNull null
            MissedRing(
                p.alarmId,
                findBook(p.bookId)?.title ?: p.body.substringBefore(" · "),
                java.time.Instant.ofEpochMilli(m.due).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime(),
            )
        }
        missedRings = fresh
        refreshPermissions()
    }

    /** The user read the warning on Home. */
    fun dismissMissed() {
        missedSeenUntil = alarmScheduler.missed().maxOfOrNull { it.due } ?: System.currentTimeMillis()
        missedRings = emptyList()
        changed()
    }

    // ---- Books -------------------------------------------------------------

    /** Text of [bookId], loaded from storage on first use. */
    fun textFor(bookId: String): BookText? = texts[bookId] ?: storage.loadBookText(bookId)?.also { texts[bookId] = it }

    /** Adds an extracted book whose text is already saved ([saveExtracted]). */
    fun addExtractedBook(id: String, fileName: String, format: String, extracted: ExtractedBook): BookInfo {
        val title = extracted.title.ifEmpty { fileName.replace(Regex("\\.[^.]+$"), "") }
        val book = BookInfo(
            id = id,
            title = title,
            author = extracted.author.ifEmpty { "Unknown author" },
            format = format,
            chapter = extracted.text.chapterAt(0),
            sentenceCount = extracted.text.sentences.size,
            coverColors = coverPalette[Math.floorMod(title.hashCode(), coverPalette.size)],
        )
        texts[id] = extracted.text
        books += book
        changed()
        logEvent("Book added: \"$title\" ($format, ${extracted.text.sentences.size} sentences)")
        return book
    }

    /** Saves the text (call in the background); returns the new book id. */
    fun saveExtracted(extracted: ExtractedBook): String {
        val id = "b${System.currentTimeMillis() * 1000}"
        storage.saveBookText(id, extracted.text)
        return id
    }

    fun renameBook(book: BookInfo, title: String) {
        findBook(book.id)?.let { replaceBook(it.copy(title = title)) }
    }

    fun deleteBook(book: BookInfo) {
        if (reader.bookId == book.id) reader.finish("stop")
        books.removeAll { it.id == book.id }
        texts.remove(book.id)
        alarms.filter { it.book.id == book.id }.forEach(::deleteAlarm)
        storage.deleteBook(book.id)
        changed()
    }

    fun updatePosition(bookId: String, position: Int) {
        val book = findBook(bookId) ?: return
        val text = textFor(bookId)
        replaceBook(book.copy(position = position, chapter = text?.chapterAt(position) ?: book.chapter, lastReadAt = LocalDateTime.now()))
    }

    private fun replaceBook(updated: BookInfo) {
        val i = books.indexOfFirst { it.id == updated.id }
        if (i < 0) return
        books[i] = updated
        for (j in alarms.indices) if (alarms[j].book.id == updated.id) alarms[j] = alarms[j].copy(book = updated)
        changed()
    }

    // ---- Alarms ------------------------------------------------------------

    fun upsertAlarm(alarm: ReadingAlarm) {
        val i = alarms.indexOfFirst { it.id == alarm.id }
        if (i >= 0) alarms[i] = alarm else alarms += alarm
        changed()
        schedule(alarm)
        backend.saveAlarm(alarm)
    }

    /** Saves an alarm from the editor, enforcing the free limit, one alarm
     *  per moment, and one-offs being in the future. */
    fun saveAlarm(alarm: ReadingAlarm): AlarmSaveResult {
        val isNew = alarms.none { it.id == alarm.id }
        if (isNew && !canAddAlarm) return AlarmSaveResult(AlarmSaveStatus.LIMIT_REACHED)
        val once = alarm.onceAt
        if (once != null && !once.isAfter(LocalDateTime.now())) return AlarmSaveResult(AlarmSaveStatus.IN_PAST)
        clashFor(alarm)?.let { return AlarmSaveResult(AlarmSaveStatus.CLASH, it) }
        upsertAlarm(alarm)
        logEvent("Alarm ${alarm.id} saved: ${formatTime(alarm.time)} ${alarm.scheduleLabel}, \"${alarm.book.title}\" ${alarm.durationMin} min")
        return AlarmSaveResult(AlarmSaveStatus.SAVED)
    }

    fun clashFor(alarm: ReadingAlarm): ReadingAlarm? = alarms.firstOrNull { alarm.clashesWith(it) }

    fun toggleAlarm(alarm: ReadingAlarm, enabled: Boolean): AlarmSaveStatus {
        if (enabled && !isPremium && alarms.count { it.enabled && it.id != alarm.id } >= FREE_ALARM_LIMIT) {
            return AlarmSaveStatus.LIMIT_REACHED
        }
        var updated = alarm.copy(enabled = enabled)
        val once = updated.onceAt
        // A dated one-off switched back on after its day rings next time.
        if (enabled && once != null && !once.isAfter(LocalDateTime.now())) {
            updated = updated.copy(date = updated.copy(date = null).nextOccurrence(LocalDateTime.now()).toLocalDate())
        }
        upsertAlarm(updated)
        return AlarmSaveStatus.SAVED
    }

    fun deleteAlarm(alarm: ReadingAlarm) {
        alarms.removeAll { it.id == alarm.id }
        changed()
        try {
            alarmScheduler.cancel(alarm.id)
        } catch (e: Exception) {
            logEvent("ERROR cancelling alarm ${alarm.id}: ${e.javaClass.simpleName}")
        }
        backend.deleteAlarm(alarm.id)
    }

    private fun schedule(alarm: ReadingAlarm) {
        try {
            alarmScheduler.schedule(alarm)
        } catch (e: Exception) {
            logEvent("ERROR scheduling alarm ${alarm.id}: ${e.javaClass.simpleName} ${e.message}")
        }
    }

    private var lastResync: LocalDateTime? = null

    /**
     * One-offs that already rang are switched off, and every enabled alarm
     * is set again: some phones drop alarms when they stop an app in the
     * background. Run at start-up and when the app comes back.
     */
    fun resyncAlarms() {
        lastResync = LocalDateTime.now()
        val pending = alarmScheduler.pendingAlarmIds()
        val now = LocalDateTime.now()
        for (i in alarms.indices) {
            val a = alarms[i]
            if (!a.enabled || a.repeatDays.isNotEmpty()) continue
            val once = a.onceAt
            val rang = if (once != null) !once.isAfter(now) else a.id !in pending
            if (rang) {
                alarms[i] = a.copy(enabled = false)
                logEvent("One-off alarm ${a.id} has passed: switched off")
            }
        }
        for (alarm in alarms.filter { it.enabled }) {
            schedule(alarm)
            logEvent("Alarm ${alarm.id} set: ${formatTime(alarm.time)} ${alarm.scheduleLabel}, next ${alarm.nextOccurrence(now)}")
        }
        changed()
        backend.syncAlarms(alarms.toList())
    }

    fun resyncOnResume() {
        checkTrial()
        refreshMissed()
        val last = lastResync
        if (last != null && Duration.between(last, LocalDateTime.now()) < RESYNC_COOLDOWN) return
        resyncAlarms()
    }

    /** Handles a ringing alarm the user opened or acted on. */
    /** The last alarm opened and when, to drop the same ring opened twice. */
    private var lastOpened: Pair<String, Long>? = null

    fun openAlarm(launch: AlarmLaunch) {
        val p = launch.payload
        // The ringing service, its full-screen alert and a tap on the
        // notification can each open the same ring: handle it once.
        val now = System.currentTimeMillis()
        val last = lastOpened
        if (launch.action == "open" && last != null && last.first == p.alarmId && now - last.second < 2 * 60_000L) {
            logEvent("Alarm ${p.alarmId} opened again: already showing")
            return
        }
        lastOpened = p.alarmId to now
        logEvent("Alarm ${p.alarmId} opened (${launch.action})")
        // Its push from the server, if still to come, mustn't ring it again.
        alarmScheduler.markHandled(p.alarmId)
        val book = findBook(p.bookId)
        if (book == null) {
            logEvent("Alarm ${p.alarmId}: its book is no longer in the library")
            return
        }
        val known = alarms.firstOrNull { it.id == p.alarmId }
        val alarm = known ?: ReadingAlarm(
            id = p.alarmId,
            time = if (p.hour != null && p.minute != null) LocalTime.of(p.hour, p.minute) else LocalTime.now(),
            book = book,
            durationMin = p.durationMin,
            repeatDays = emptySet(),
        )
        // A one-off alarm is done once it has rung.
        if (known != null && known.repeatDays.isEmpty() && known.enabled) {
            alarms[alarms.indexOf(known)] = known.copy(enabled = false)
            changed()
        }
        pendingAlarm = alarm to launch.action
    }

    /** Stops a ringing alarm, keeping its future rings. */
    fun silenceAlarm(alarm: ReadingAlarm) {
        logEvent("Alarm ${alarm.id} silenced")
        try {
            alarmScheduler.dismiss(alarm.id)
        } catch (e: Exception) {
            logEvent("ERROR silencing alarm ${alarm.id}: ${e.javaClass.simpleName}")
        }
        val saved = alarms.firstOrNull { it.id == alarm.id }
        if (saved != null && saved.enabled && saved.repeatDays.isNotEmpty()) schedule(saved)
    }

    fun snoozeAlarm(alarm: ReadingAlarm) {
        logEvent("Alarm ${alarm.id} snoozed")
        silenceAlarm(alarm)
        alarmScheduler.scheduleOnce(AlarmPayload.forAlarm(alarm), LocalDateTime.now().plus(SNOOZE))
    }

    // ---- Sessions ----------------------------------------------------------

    fun addSession(s: ReadingSession) {
        sessions.add(0, s)
        if (sessions.size > MAX_STORED_SESSIONS) sessions.removeAt(sessions.size - 1)
        changed()
    }

    // ---- Voice -------------------------------------------------------------

    fun loadVoices() {
        voices = speech.voices()
        if (voice != null && voices.none { it.name == voice?.name }) voice = null
    }

    fun chooseVoice(v: VoiceOption?) {
        voice = v
        changed()
        reader.applyVoiceSettings()
    }

    fun changeSpeed(v: Float) {
        speed = v
        changed()
        reader.applyVoiceSettings()
    }

    fun changePitch(v: Float) {
        pitch = v
        changed()
        reader.applyVoiceSettings()
    }

    /** Premium users get their chosen voice and pitch. */
    val effectiveVoice get() = if (isPremium) voice else null
    val effectivePitch get() = if (isPremium) pitch else 1.0f

    fun previewVoice() {
        if (reader.active) return
        speech.onDone = null
        speech.onError = null
        speech.configure(speed, effectivePitch, effectiveVoice)
        speech.say("Good morning. This is how ReadAlarm will read your book to you.")
    }

    // ---- Free daily reading allowance --------------------------------------

    private fun dayKey(d: LocalDate = LocalDate.now()) = d.toString()

    /** Free reading left today; null for Premium. */
    val freeReadingLeft: Duration?
        get() {
            if (isPremium) return null
            val used = if (freeReadDay == dayKey()) freeReadSeconds else 0L
            return Duration.ofSeconds((FREE_DAILY_READING.seconds - used).coerceAtLeast(0))
        }

    val dailyLimitReached get() = freeReadingLeft == Duration.ZERO

    val untilFreeReset: Duration get() = Duration.between(LocalDateTime.now(), LocalDate.now().plusDays(1).atStartOfDay())

    /** Counts [ms] read against today's allowance; saved with the next change. */
    fun countFreeReading(ms: Long) {
        if (isPremium || ms <= 0) return
        val today = dayKey()
        if (freeReadDay != today) {
            freeReadDay = today
            freeReadSeconds = 0
            freeReadMs = 0
        }
        freeReadMs += ms
        freeReadSeconds += freeReadMs / 1000
        freeReadMs %= 1000
    }

    private var freeReadMs = 0L
}
