package com.dparadox.hibiki.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * In-app log (0.5.65), shown in Settings > Logs.
 *
 * Records app events (stream resolve per client, playback
 * errors/retries, search, lyrics, downloads, sign-in state)
 * so a failure like "online songs stuck loading" can be
 * diagnosed from the phone itself. Bounded to the last
 * [MAX_ENTRIES] entries and persisted in SharedPreferences,
 * so it survives restarts. Secrets never enter the log:
 * every message passes [sanitize], which strips URLs'
 * query strings (signed stream URLs), cookie/token-shaped
 * values and long opaque strings.
 */
object AppLog {
    enum class Level { INFO, SUCCESS, ERROR }

    data class Entry(
        val timeMs: Long,
        val level: Level,
        val tag: String,
        val message: String
    ) {
        fun format(): String {
            val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)
                .format(Date(timeMs))
            val mark = when (level) {
                Level.INFO -> "I"
                Level.SUCCESS -> "OK"
                Level.ERROR -> "E"
            }
            return "$time [$mark] $tag: $message"
        }
    }

    private const val PREFS = "hibiki_app_log"
    private const val KEY = "entries"
    private const val MAX_ENTRIES = 500

    private var appContext: Context? = null
    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return
        runCatching {
            val array = JSONArray(raw)
            val loaded = ArrayList<Entry>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                loaded.add(
                    Entry(
                        timeMs = obj.optLong("t"),
                        level = runCatching {
                            Level.valueOf(obj.optString("l", "INFO"))
                        }.getOrDefault(Level.INFO),
                        tag = obj.optString("tag"),
                        message = obj.optString("m")
                    )
                )
            }
            _entries.value = loaded.takeLast(MAX_ENTRIES)
        }
    }

    fun info(tag: String, message: String) = add(Level.INFO, tag, message)
    fun success(tag: String, message: String) = add(Level.SUCCESS, tag, message)
    fun error(tag: String, message: String) = add(Level.ERROR, tag, message)

    @Synchronized
    private fun add(level: Level, tag: String, message: String) {
        val entry = Entry(
            System.currentTimeMillis(), level, tag, sanitize(message)
        )
        _entries.value = (_entries.value + entry).takeLast(MAX_ENTRIES)
        persist()
    }

    @Synchronized
    fun clear() {
        _entries.value = emptyList()
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            ?.edit()?.remove(KEY)?.apply()
    }

    fun copyText(): String =
        _entries.value.joinToString("\n") { it.format() }

    private fun persist() {
        val context = appContext ?: return
        val array = JSONArray()
        for (entry in _entries.value) {
            array.put(
                JSONObject()
                    .put("t", entry.timeMs)
                    .put("l", entry.level.name)
                    .put("tag", entry.tag)
                    .put("m", entry.message)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, array.toString()).apply()
    }

    /** Strip anything secret-shaped before it can be stored. */
    private fun sanitize(message: String): String {
        var clean = message
        // Signed URLs: keep scheme+host+path, drop the query
        // (signature, expire, ip, pot tokens live there).
        clean = clean.replace(
            Regex("https?://[^\\s?]+(\\?[^\\s]*)?")
        ) { match ->
            match.value.substringBefore('?') + "?<redacted>"
        }
        // Cookie / token / hash shaped values.
        clean = clean.replace(
            Regex(
                "(?i)(cookie|sapisid|authorization|token|visitorData)" +
                    "[=:\\s]+[^\\s;,]+"
            ),
            "$1=<redacted>"
        )
        // Long opaque strings (ids/hashes), keep short words.
        clean = clean.replace(Regex("[A-Za-z0-9_\\-]{40,}"), "<redacted>")
        return clean.take(300)
    }
}
