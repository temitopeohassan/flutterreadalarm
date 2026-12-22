package com.readalarm.readalarm

import android.content.Context
import com.readalarm.readalarm.data.logEvent
import com.readalarm.readalarm.model.AlarmPayload
import com.readalarm.readalarm.model.ReadingAlarm
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.Executors

/**
 * readalarm.net (server/): it keeps the phone's alarms and sends a push
 * when one is due, a backup for phones that hold back or drop alarms.
 *
 * Each phone has a random id and secret (server_device.json, as the
 * Flutter app wrote it): no account or name is sent. Requests run in the
 * background; one that fails is retried natively once online
 * ([ServerSync]).
 */
class Backend(private val context: Context) {
    private val file = File(context.filesDir, "server_device.json")
    private val io = Executors.newSingleThreadExecutor()
    private val identity: JSONObject = load()

    @Volatile
    var status = "Not contacted yet"
        private set

    private var lastSynced: String? = null
    private var lastSyncedAt = 0L

    private fun load(): JSONObject {
        val o = try {
            if (file.exists()) JSONObject(file.readText()) else JSONObject()
        } catch (e: Exception) {
            JSONObject()
        }
        if (o.optString("id").isEmpty() || o.optString("secret").isEmpty()) {
            val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
            o.put("id", UUID.randomUUID().toString()).put("secret", bytes.joinToString("") { "%02x".format(it) })
        }
        // For the native retry (ServerSync).
        o.put("url", BuildConfig.API_URL).put("api_key", BuildConfig.API_KEY).put("app_version", BuildConfig.VERSION_NAME)
        save(o)
        return o
    }

    @Synchronized
    private fun save(o: JSONObject = identity) {
        try {
            file.writeText(o.toString())
        } catch (_: Exception) {
        }
    }

    val pushToken: String? get() = identity.optString("push_token").ifEmpty { null }

    fun describe(): String =
        "${BuildConfig.API_URL}, device ${identity.optString("id").take(8)}…, push ${if (pushToken == null) "off" else "on"}: $status"

    private fun device(): JSONObject = JSONObject()
        .put("id", identity.optString("id")).put("secret", identity.optString("secret"))
        .put("platform", "android").put("timezone", TimeZone.getDefault().id)
        .put("app_version", BuildConfig.VERSION_NAME)
        .put("push_token", pushToken ?: JSONObject.NULL)

    /** POSTs [body] (plus the device) to [endpoint]: the answer, or null. */
    private fun post(endpoint: String, body: JSONObject): JSONObject? {
        val what = endpoint.removeSuffix(".php")
        body.put("device", device())
        return try {
            val conn = URL("${BuildConfig.API_URL}/api/v1/$endpoint").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 30_000
            conn.readTimeout = 30_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            // A named app client, not Java's default "Dalvik/…", which bot
            // checks on shared hosting often block.
            conn.setRequestProperty("User-Agent", "ReadAlarm/${BuildConfig.VERSION_NAME} (Android ${android.os.Build.VERSION.RELEASE})")
            conn.setRequestProperty("Accept", "application/json")
            if (BuildConfig.API_KEY.isNotEmpty()) conn.setRequestProperty("X-ReadAlarm-Key", BuildConfig.API_KEY)
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val type = conn.contentType ?: ""
            val text = (if (code < 400) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText() ?: ""
            conn.disconnect()
            // The API always answers JSON. Anything else (a hosting error or
            // firewall page) means the request never reached it.
            val answer = if (type.contains("json")) runCatching { JSONObject(text) }.getOrNull() else null
            if (answer == null) {
                val title = Regex("<title>([^<]{0,80})", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.trim()
                status = "$what: server answered $code with " +
                    if (text.trimStart().startsWith("<")) "a web page${title?.let { " \"$it\"" } ?: ""}" else "something other than the API"
                logEvent("Server: $status. Retrying when online")
                retryLater()
                return null
            }
            if (code != 200 || !answer.optBoolean("ok")) {
                status = "$what refused ($code ${answer.optString("error")})"
                logEvent("Server: $status")
                if (code >= 500) retryLater()
                return null
            }
            status = "$what OK at ${LocalDateTime.now()}"
            answer
        } catch (e: Exception) {
            status = "$what failed (${e.javaClass.simpleName})"
            logEvent("Server: $status. Retrying when online")
            retryLater()
            null
        }
    }

    private fun retryLater() {
        setDirty(true)
        ServerSync.later(context)
    }

    @Synchronized
    private fun setDirty(dirty: Boolean) {
        if (identity.optBoolean("dirty") == dirty) return
        identity.put("dirty", dirty)
        save()
    }

    fun saveAlarm(alarm: ReadingAlarm) {
        val json = alarmForServer(alarm, LocalDateTime.now())
        io.execute {
            val answer = post("alarm-save.php", JSONObject().put("alarm", json)) ?: return@execute
            val next = answer.optJSONObject("alarm")?.opt("next_due_at")
            logEvent("Server: alarm ${alarm.id} saved, next push ${if (next is Number) java.util.Date(next.toLong()) else "none"}")
        }
    }

    fun deleteAlarm(alarmId: String) {
        io.execute {
            if (post("alarm-delete.php", JSONObject().put("alarm_id", alarmId)) != null) logEvent("Server: alarm $alarmId deleted")
        }
    }

    /** Sends all alarms (at start-up and on return), unless the server has
     *  these already from the last 30 minutes. */
    fun syncAlarms(alarms: List<ReadingAlarm>) {
        val now = LocalDateTime.now()
        val list = JSONArray(alarms.map { alarmForServer(it, now) })
        val body = list.toString()
        io.execute {
            if (body == lastSynced && !identity.optBoolean("dirty") && System.currentTimeMillis() - lastSyncedAt < 30 * 60_000L) {
                return@execute
            }
            if (post("alarms-sync.php", JSONObject().put("alarms", list)) != null) {
                lastSynced = body
                lastSyncedAt = System.currentTimeMillis()
                setDirty(false)
                logEvent("Server: ${alarms.size} alarms in step")
            }
        }
    }

    fun setPushToken(token: String?) {
        io.execute {
            if (token == pushToken && status.contains("OK")) return@execute
            synchronized(this) {
                identity.put("push_token", token ?: JSONObject.NULL)
                save()
            }
            if (post("register.php", JSONObject()) != null) logEvent("Server: push ${if (token == null) "off" else "on"} for this phone")
        }
    }

    companion object {
        /** What the server gets for an alarm (server/README.md). */
        fun alarmForServer(alarm: ReadingAlarm, now: LocalDateTime): JSONObject {
            val payload = AlarmPayload.forAlarm(alarm)
            val once = if (alarm.repeatDays.isEmpty()) {
                alarm.nextOccurrence(now).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            } else {
                null
            }
            return JSONObject().put("id", alarm.id).put("enabled", alarm.enabled)
                .put("hour", alarm.time.hour).put("minute", alarm.time.minute)
                .put("days", JSONArray(alarm.repeatDays.sorted()))
                .put("once_at", once ?: JSONObject.NULL)
                .put("title", payload.title).put("body", payload.body).put("payload", payload.encode())
        }
    }
}
