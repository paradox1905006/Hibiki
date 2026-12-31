package com.dparadox.hibiki.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

/** One day of listening / app-use totals (all milliseconds). */
data class DayStats(
    val date: String,
    val audioMs: Long = 0L,
    val videoMs: Long = 0L,
    val foregroundMs: Long = 0L,
    val backgroundMs: Long = 0L
) {
    val listeningMs: Long get() = audioMs + videoMs
}

/** The most-played song so far. */
data class SongStats(
    val title: String,
    val artist: String,
    val playCount: Int,
    val listenedMs: Long
)

/** One artist/channel aggregated across all its songs. */
data class ArtistStats(
    val artist: String,
    val playCount: Int,
    val listenedMs: Long,
    val songCount: Int
)

/** Everything the Stats page shows, read in one snapshot. */
data class StatsSnapshot(
    /** When counting started (this feature's first run). */
    val sinceMs: Long,
    /** All recorded days, oldest first. */
    val days: List<DayStats>,
    val mostPlayed: SongStats?,
    /** Top 5 songs: plays first, then listened time. */
    val topSongs: List<SongStats> = emptyList(),
    /** Top 5 artists/channels: plays first, then time. */
    val topArtists: List<ArtistStats> = emptyList()
) {
    val totalAudioMs: Long get() = days.sumOf { it.audioMs }
    val totalVideoMs: Long get() = days.sumOf { it.videoMs }
    val totalForegroundMs: Long get() = days.sumOf { it.foregroundMs }
    val totalBackgroundMs: Long get() = days.sumOf { it.backgroundMs }
    val totalListeningMs: Long get() = totalAudioMs + totalVideoMs
    val mostActiveDay: DayStats? get() = days.maxByOrNull { it.listeningMs }
}

/**
 * Listening statistics (0.5.60): per-day audio / video / in-app /
 * background totals plus per-song play counts, persisted as JSON in
 * SharedPreferences so process death loses at most the last tick.
 *
 * Counting starts the first time this version runs; earlier
 * listening was never recorded and cannot be added back.
 *
 * Playback time is fed by PlaybackService's 2 s tick (audio vs
 * video from VideoSwitch, foreground vs background from
 * [appForeground]); in-app time is fed by MainActivity start/stop.
 * All entry points are synchronized; ticks are cheap and the JSON
 * is rewritten at most once per tick.
 */
object StatsStore {
    private const val PREFS = "hibiki_stats"
    private const val KEY_SINCE = "since_ms"
    private const val KEY_DAYS = "days_json"
    private const val KEY_SONGS = "songs_json"
    private const val MAX_DAYS_KEPT = 400
    private const val MAX_SONGS_KEPT = 500
    private val NON_ARTIST_NAMES = setOf(
        "unknown artist", "song", "video", "album", "artist"
    )

    private var prefs: SharedPreferences? = null
    private val days = LinkedHashMap<String, DayStats>()
    private val songs = LinkedHashMap<String, SongStats>()
    private var sinceMs = 0L

    /** True while MainActivity is started (user inside the app). */
    @Volatile
    var appForeground: Boolean = false
        private set

    private var foregroundSessionStartMs = 0L

    private val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        sinceMs = p.getLong(KEY_SINCE, 0L)
        if (sinceMs == 0L) {
            sinceMs = System.currentTimeMillis()
            p.edit().putLong(KEY_SINCE, sinceMs).apply()
        }
        try {
            val daysJson = JSONObject(p.getString(KEY_DAYS, "{}") ?: "{}")
            for (key in daysJson.keys()) {
                val o = daysJson.optJSONObject(key) ?: continue
                days[key] = DayStats(
                    date = key,
                    audioMs = o.optLong("a"),
                    videoMs = o.optLong("v"),
                    foregroundMs = o.optLong("f"),
                    backgroundMs = o.optLong("b")
                )
            }
        } catch (e: Exception) {
            days.clear()
        }
        try {
            val songsJson = JSONObject(p.getString(KEY_SONGS, "{}") ?: "{}")
            for (key in songsJson.keys()) {
                val o = songsJson.optJSONObject(key) ?: continue
                songs[key] = SongStats(
                    title = o.optString("t"),
                    artist = o.optString("ar"),
                    playCount = o.optInt("c"),
                    listenedMs = o.optLong("ms")
                )
            }
        } catch (e: Exception) {
            songs.clear()
        }
    }

    /** Re-read from prefs after a backup restore (0.5.77). */
    @Synchronized
    fun reload(context: Context) {
        prefs = null
        days.clear()
        songs.clear()
        sinceMs = 0L
        init(context)
    }

    private fun todayKey(nowMs: Long = System.currentTimeMillis()): String =
        synchronized(dayFormat) { dayFormat.format(java.util.Date(nowMs)) }

    private fun dayFor(key: String): DayStats =
        days.getOrPut(key) { DayStats(key) }

    @Synchronized
    private fun flushLocked() {
        val p = prefs ?: return
        // Keep the store bounded: drop the oldest days / rarest songs.
        while (days.size > MAX_DAYS_KEPT) {
            days.remove(days.keys.first())
        }
        if (songs.size > MAX_SONGS_KEPT) {
            val keep = songs.entries
                .sortedWith(
                    compareByDescending<Map.Entry<String, SongStats>> {
                        it.value.playCount
                    }.thenByDescending { it.value.listenedMs }
                )
                .take(MAX_SONGS_KEPT)
                .map { it.key }
                .toSet()
            songs.keys.retainAll(keep)
        }
        try {
            val daysJson = JSONObject()
            for ((key, d) in days) {
                daysJson.put(key, JSONObject().apply {
                    put("a", d.audioMs)
                    put("v", d.videoMs)
                    put("f", d.foregroundMs)
                    put("b", d.backgroundMs)
                })
            }
            val songsJson = JSONObject()
            for ((key, s) in songs) {
                songsJson.put(key, JSONObject().apply {
                    put("t", s.title)
                    put("ar", s.artist)
                    put("c", s.playCount)
                    put("ms", s.listenedMs)
                })
            }
            p.edit()
                .putString(KEY_DAYS, daysJson.toString())
                .putString(KEY_SONGS, songsJson.toString())
                .apply()
        } catch (e: Exception) {
            // Stats must never take playback down with them.
        }
    }

    /**
     * One playback tick from PlaybackService: [elapsedMs] of actual
     * playing, split audio/video and in-app/background. Also adds
     * the listened time to the current song when [songKey] is known.
     */
    @Synchronized
    fun addPlaybackTick(
        elapsedMs: Long,
        video: Boolean,
        songKey: String?,
        songTitle: String,
        songArtist: String
    ) {
        if (prefs == null || elapsedMs <= 0L) return
        val capped = elapsedMs.coerceAtMost(10_000L)
        val key = todayKey()
        val d = dayFor(key)
        days[key] = d.copy(
            audioMs = d.audioMs + if (video) 0L else capped,
            videoMs = d.videoMs + if (video) capped else 0L,
            backgroundMs = d.backgroundMs + if (appForeground) 0L else capped
        )
        if (!songKey.isNullOrBlank()) {
            val s = songs[songKey]
            songs[songKey] = SongStats(
                title = songTitle.ifBlank { s?.title.orEmpty() },
                artist = songArtist.ifBlank { s?.artist.orEmpty() },
                playCount = s?.playCount ?: 0,
                listenedMs = (s?.listenedMs ?: 0L) + capped
            )
        }
        flushLocked()
    }

    /** A song started playing: bump its play count. */
    @Synchronized
    fun recordPlay(songKey: String, title: String, artist: String) {
        if (prefs == null || songKey.isBlank()) return
        val s = songs[songKey]
        songs[songKey] = SongStats(
            title = title.ifBlank { s?.title.orEmpty() },
            artist = artist.ifBlank { s?.artist.orEmpty() },
            playCount = (s?.playCount ?: 0) + 1,
            listenedMs = s?.listenedMs ?: 0L
        )
        flushLocked()
    }

    /** MainActivity started/stopped: in-app time session. */
    @Synchronized
    fun setAppForeground(foreground: Boolean) {
        if (foreground == appForeground) return
        appForeground = foreground
        val now = System.currentTimeMillis()
        if (foreground) {
            foregroundSessionStartMs = now
        } else if (foregroundSessionStartMs > 0L) {
            addForegroundLocked(now - foregroundSessionStartMs)
            foregroundSessionStartMs = 0L
        }
    }

    @Synchronized
    private fun addForegroundLocked(elapsedMs: Long) {
        if (prefs == null || elapsedMs <= 0L) return
        val key = todayKey()
        val d = dayFor(key)
        days[key] = d.copy(foregroundMs = d.foregroundMs + elapsedMs)
        flushLocked()
    }

    /** Snapshot for the Stats page, including the live session. */
    @Synchronized
    fun snapshot(): StatsSnapshot {
        val copy = LinkedHashMap(days)
        if (appForeground && foregroundSessionStartMs > 0L) {
            val key = todayKey()
            val d = copy[key] ?: DayStats(key)
            copy[key] = d.copy(
                foregroundMs = d.foregroundMs +
                    (System.currentTimeMillis() - foregroundSessionStartMs)
                        .coerceAtLeast(0L)
            )
        }
        // Top songs (0.5.74): genuine plays first, then
        // listened time. Songs only ticked (never reached a
        // genuine play) stay out.
        val rankedSongs = songs.values
            .filter { it.playCount > 0 && it.title.isNotBlank() }
            .sortedWith(
                compareByDescending<SongStats> { it.playCount }
                    .thenByDescending { it.listenedMs }
            )
        // Top artists: aggregate by normalized artist/channel
        // name; kind words and placeholders are not artists.
        val byArtist = LinkedHashMap<String, ArtistStats>()
        for (song in songs.values) {
            val display = song.artist.trim()
                .removeSuffix(" - Topic").trim()
            val key = display.lowercase()
            if (key.isBlank() || key in NON_ARTIST_NAMES) continue
            val current = byArtist[key]
            byArtist[key] = ArtistStats(
                artist = current?.artist ?: display,
                playCount = (current?.playCount ?: 0) +
                    song.playCount,
                listenedMs = (current?.listenedMs ?: 0L) +
                    song.listenedMs,
                songCount = (current?.songCount ?: 0) + 1
            )
        }
        val rankedArtists = byArtist.values
            .filter { it.playCount > 0 }
            .sortedWith(
                compareByDescending<ArtistStats> { it.playCount }
                    .thenByDescending { it.listenedMs }
            )
        return StatsSnapshot(
            sinceMs = sinceMs,
            days = copy.values.sortedBy { it.date },
            mostPlayed = rankedSongs.firstOrNull(),
            topSongs = rankedSongs.take(5),
            topArtists = rankedArtists.take(5)
        )
    }
}
