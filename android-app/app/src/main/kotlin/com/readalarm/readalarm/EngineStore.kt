package com.readalarm.readalarm

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Key-value storage shared by ReadAlarm's two processes: the app, and the
 * small ":alarms" process that holds the alarm receiver, the ringing
 * service and the standby (so the phone's memory manager closes the big
 * app process first and the alarm part stays alive).
 *
 * SharedPreferences caches per process and goes stale when the other
 * process writes, so this reads the file every time and writes under a
 * file lock. On first use it takes over what the earlier versions saved in
 * SharedPreferences of the same name.
 */
class EngineStore private constructor(private val context: Context, private val name: String) {
    companion object {
        private val stores = ConcurrentHashMap<String, EngineStore>()
        private val locks = ConcurrentHashMap<String, ReentrantLock>()

        fun get(context: Context, name: String): EngineStore =
            stores.getOrPut(name) { EngineStore(context.applicationContext ?: context, name) }
    }

    private val dir get() = File(context.filesDir, "engine").apply { mkdirs() }
    private val file get() = File(dir, "$name.json")
    private val lockFile get() = File(dir, "$name.lock")
    private val threadLock = locks.getOrPut(name) { ReentrantLock() }

    /** Runs [block] holding this store's lock in this process and across processes. */
    private fun <T> locked(block: () -> T): T = threadLock.withLock {
        RandomAccessFile(lockFile, "rw").use { raf ->
            raf.channel.lock().use { block() }
        }
    }

    private fun readUnlocked(): JSONObject {
        val f = file
        if (f.exists()) {
            return try {
                JSONObject(f.readText())
            } catch (e: Exception) {
                JSONObject()
            }
        }
        // First use: what the earlier versions kept in SharedPreferences.
        val o = JSONObject()
        try {
            @Suppress("DEPRECATION")
            val old = context.getSharedPreferences(name, Context.MODE_MULTI_PROCESS).all
            for ((k, v) in old) if (v != null) o.put(k, v)
        } catch (_: Exception) {
        }
        writeUnlocked(o)
        return o
    }

    private fun writeUnlocked(o: JSONObject) {
        val tmp = File(dir, "$name.json.tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    private fun read(): JSONObject = locked { readUnlocked() }

    val all: Map<String, Any?>
        get() {
            val o = read()
            return o.keys().asSequence().associateWith { o.opt(it) }
        }

    fun getString(key: String, default: String?): String? {
        val o = read()
        return if (o.has(key) && !o.isNull(key)) o.optString(key) else default
    }

    fun getLong(key: String, default: Long): Long = read().optLong(key, default)

    fun getInt(key: String, default: Int): Int = read().optInt(key, default)

    fun getBoolean(key: String, default: Boolean): Boolean = read().optBoolean(key, default)

    fun edit() = Editor()

    /** Changes applied together, read-modify-write under the lock. */
    inner class Editor {
        private val ops = ArrayList<(JSONObject) -> Unit>()

        fun putString(key: String, value: String?) = apply { ops += { it.put(key, value ?: JSONObject.NULL) } }
        fun putLong(key: String, value: Long) = apply { ops += { it.put(key, value) } }
        fun putInt(key: String, value: Int) = apply { ops += { it.put(key, value) } }
        fun putBoolean(key: String, value: Boolean) = apply { ops += { it.put(key, value) } }
        fun remove(key: String) = apply { ops += { it.remove(key) } }

        /** Writes now (on the calling thread; the files are small). */
        fun apply() {
            if (ops.isEmpty()) return
            try {
                locked {
                    val o = readUnlocked()
                    ops.forEach { it(o) }
                    writeUnlocked(o)
                }
            } catch (_: Exception) {
            }
        }

        fun commit(): Boolean {
            apply()
            return true
        }
    }

    /** Reads, changes and writes in one step. */
    fun update(change: (JSONObject) -> Unit) {
        try {
            locked {
                val o = readUnlocked()
                change(o)
                writeUnlocked(o)
            }
        } catch (_: Exception) {
        }
    }
}

/** Which of ReadAlarm's processes this is. */
object Proc {
    @Volatile
    private var cached: String? = null

    fun name(context: Context): String {
        cached?.let { return it }
        val n = if (Build.VERSION.SDK_INT >= 28) {
            Application.getProcessName()
        } else {
            try {
                File("/proc/${Process.myPid()}/cmdline").readText().trim(' ', '\u0000')
            } catch (e: Exception) {
                context.packageName
            }
        }
        cached = n
        return n
    }

    /** The app's own process (not ":alarms"). */
    fun isMain(context: Context): Boolean = name(context) == context.packageName
}
