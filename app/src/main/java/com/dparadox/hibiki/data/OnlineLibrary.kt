// Hibiki — GPL-3.0. Shared Online identity + persisted Online state.
//
// Three things live here, kept together because they must agree:
//
// 1. OnlineTrack ids. SAF folder songs already use negative ids
//    (-1 .. -2147483648, MusicData.kt). Online tracks used to use
//    -(videoId.hashCode()), which overlaps that range heavily —
//    an online track could share an id with a folder song, so a
//    favourite / recent / queue entry could point at the wrong
//    song. Online ids now live in a disjoint range strictly
//    below the SAF range, and online and downloaded copies of the
//    same videoId get the SAME id (so a favourite survives
//    downloading, and a download replaces the stream copy).
// 2. Persisted like / subscribe state. The like/subscribe UI used
//    to keep state only in one composable's memory: leaving the
//    screen forgot it, and there was no dislike / unsubscribe at
//    all. The server state is still the source of truth for a
//    call's success, but the local copy is what the UI shows and
//    what survives process death. (Innertube has no cheap
//    per-track like-status endpoint for WEB_REMIX, so the initial
//    state is the persisted one; a like/dislike call that fails
//    does NOT write the local copy.)
// 3. The Online track registry. The PlayerController records
//    favourites/recents by song id, and the Library maps those ids
//    through the local song list only — online ids could never
//    resolve, so online favourites/recents were stored but
//    invisible. The registry keeps the metadata of every online
//    track the user played, liked or favourited (persisted as
//    JSON, in-memory as a StateFlow) so the Library can display
//    those rows and tap-to-play them again (re-resolving the
//    stream, which expires). A downloaded copy of the same
//    videoId wins over the registry copy when resolving, because
//    the file plays offline.
package com.dparadox.hibiki.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Disjoint id space for Online tracks (see file header). */
object OnlineId {
    /** Lowest SAF-folder-song id. Online ids are below this. */
    const val SAF_MIN_ID: Long = -2_147_483_648L

    fun idFor(videoId: String): Long {
        // -(2147483649 + unsigned hash): range
        // -2147483649 .. -6442450944, never 0, never inside the
        // SAF range (-1 .. -2147483648) or the MediaStore range
        // (>= 0). Same videoId always maps to the same id.
        return -(2_147_483_649L + (videoId.hashCode().toLong() and 0xffffffffL))
    }

    fun isOnlineId(id: Long): Boolean = id < SAF_MIN_ID
}

/** One YouTube playlist of the signed-in user. */
data class OnlinePlaylist(
    val id: String,
    val title: String,
    val trackCount: Int,
    val thumbnailUrl: String?
)

/** Persisted like state for Online tracks (see file header). */
object OnlineLikesStore {
    private const val PREFS = "hibiki_online_likes"
    private const val KEY_MAP = "likes_json"

    private val _likes = MutableStateFlow<Map<String, OnlineLike>>(emptyMap())
    val likes: StateFlow<Map<String, OnlineLike>> = _likes.asStateFlow()

    fun init(context: Context) {
        _likes.value = readAll(context)
    }

    fun likeOf(videoId: String): OnlineLike = _likes.value[videoId] ?: OnlineLike.NONE

    /** Write only after the server call succeeded (caller checks). */
    fun set(context: Context, videoId: String, like: OnlineLike) {
        val next = _likes.value.toMutableMap()
        if (like == OnlineLike.NONE) next.remove(videoId) else next[videoId] = like
        persist(context, next)
    }

    private fun readAll(context: Context): Map<String, OnlineLike> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MAP, "{}") ?: "{}"
        val out = HashMap<String, OnlineLike>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = runCatching { OnlineLike.valueOf(obj.optString(key, "")) }
                    .getOrDefault(OnlineLike.NONE)
                if (value != OnlineLike.NONE) out[key] = value
            }
        } catch (e: Exception) {
            // Corrupt JSON: start empty rather than crash.
        }
        return out
    }

    private fun persist(context: Context, map: Map<String, OnlineLike>) {
        val obj = JSONObject()
        for ((key, value) in map) obj.put(key, value.name)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_MAP, obj.toString()).apply()
        _likes.value = map
    }
}

/**
 * Persisted like/dislike counts beside the player thumbs
 * (0.5.97). The counts themselves were memory-only (the
 * InnertubeClient cache + a `remember` in the player row), so
 * an identity switch - which recreates the activity - reset
 * them to hidden until the network chain answered again, and
 * a transient failure left them hidden for the song. Real
 * counts are now persisted per video (keyed also by the
 * Return YouTube Dislike toggle, like the in-memory cache, so
 * toggling it off never resurrects an RYD dislike count) with
 * the same 6 h freshness as the in-memory positive cache.
 * Expired or absent = hidden and re-fetched; a count is only
 * ever stored from a real answer, never invented, and a
 * failed re-fetch never overwrites a stored real count.
 */
object LikeCountsStore {
    private const val PREFS = "hibiki_like_counts"
    private const val KEY_MAP = "counts_json"
    private const val MAX_ENTRIES = 128
    private const val TTL_MS = 6L * 60L * 60L * 1000L

    private data class Entry(
        val like: String?,
        val dislike: String?,
        val expiresAtMs: Long
    )

    // Insertion-ordered; re-putting moves a key to the newest
    // end, so eviction drops the least recently stored.
    private val entries = LinkedHashMap<String, Entry>()
    @Volatile private var loaded = false

    private fun key(videoId: String, returnYouTubeDislike: Boolean) =
        videoId + "|ryd=" + returnYouTubeDislike

    @Synchronized
    fun init(context: Context) {
        entries.clear()
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MAP, "{}") ?: "{}"
        try {
            val obj = JSONObject(raw)
            val now = System.currentTimeMillis()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val e = obj.optJSONObject(k) ?: continue
                val expires = e.optLong("exp", 0L)
                if (expires <= now) continue
                val like = e.optString("like", "")
                    .takeIf { it.isNotBlank() }
                val dislike = e.optString("dislike", "")
                    .takeIf { it.isNotBlank() }
                if (like == null && dislike == null) continue
                entries[k] = Entry(like, dislike, expires)
            }
        } catch (e: Exception) {
            // Corrupt JSON: start empty rather than crash.
            entries.clear()
        }
        while (entries.size > MAX_ENTRIES) {
            entries.remove(entries.keys.first())
        }
        loaded = true
    }

    /** Fresh persisted counts, or nulls when none/expired. */
    @Synchronized
    fun counts(
        context: Context,
        videoId: String,
        returnYouTubeDislike: Boolean
    ): Pair<String?, String?> {
        if (!loaded) init(context)
        val k = key(videoId, returnYouTubeDislike)
        val hit = entries[k] ?: return null to null
        if (System.currentTimeMillis() > hit.expiresAtMs) {
            entries.remove(k)
            return null to null
        }
        return hit.like to hit.dislike
    }

    /**
     * Store a real answer. A side that came back null keeps
     * its previously stored real value (still within its
     * freshness window) instead of being wiped by a transient
     * failure; an all-null answer stores nothing.
     */
    @Synchronized
    fun store(
        context: Context,
        videoId: String,
        returnYouTubeDislike: Boolean,
        like: String?,
        dislike: String?
    ) {
        if (like == null && dislike == null) return
        if (!loaded) init(context)
        val k = key(videoId, returnYouTubeDislike)
        val now = System.currentTimeMillis()
        val previous = entries[k]?.takeIf { it.expiresAtMs > now }
        entries.remove(k)
        entries[k] = Entry(
            like = like ?: previous?.like,
            dislike = dislike ?: previous?.dislike,
            expiresAtMs = now + TTL_MS
        )
        while (entries.size > MAX_ENTRIES) {
            entries.remove(entries.keys.first())
        }
        persist(context)
    }

    private fun persist(context: Context) {
        val obj = JSONObject()
        for ((k, e) in entries) {
            obj.put(
                k,
                JSONObject()
                    .put("like", e.like ?: "")
                    .put("dislike", e.dislike ?: "")
                    .put("exp", e.expiresAtMs)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_MAP, obj.toString()).apply()
    }
}

/** Persisted subscribe state for artist channels (see file header). */
object OnlineSubscriptionsStore {
    private const val PREFS = "hibiki_online_subs"
    private const val KEY_SET = "subscribed_json"

    private val _subscribed = MutableStateFlow<Set<String>>(emptySet())
    val subscribed: StateFlow<Set<String>> = _subscribed.asStateFlow()

    fun init(context: Context) {
        _subscribed.value = readAll(context)
    }

    fun isSubscribed(channelId: String): Boolean = channelId in _subscribed.value

    /** Write only after the server call succeeded (caller checks). */
    fun set(context: Context, channelId: String, subscribed: Boolean) {
        val next = _subscribed.value.toMutableSet()
        if (subscribed) next.add(channelId) else next.remove(channelId)
        persist(context, next)
    }

    private fun readAll(context: Context): Set<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SET, "[]") ?: "[]"
        val out = HashSet<String>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                array.optString(i).takeIf { it.isNotBlank() }?.let { out.add(it) }
            }
        } catch (e: Exception) {
            // Corrupt JSON: start empty rather than crash.
        }
        return out
    }

    private fun persist(context: Context, set: Set<String>) {
        val array = JSONArray()
        for (id in set) array.put(id)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_SET, array.toString()).apply()
        _subscribed.value = set
    }
}

/**
 * Metadata registry for Online tracks (see file header).
 * In-memory map + JSON persistence, so a favourite / recent
 * online track still resolves after process death. Only tracks
 * the user actually played, liked or favourited are kept
 * (bounded to the most recent 500).
 */
object OnlineTrackRegistry {
    private const val PREFS = "hibiki_online_tracks"
    private const val KEY_LIST = "tracks_json"
    private const val MAX_TRACKS = 500

    private val _tracks = MutableStateFlow<Map<String, OnlineTrack>>(emptyMap())
    val tracks: StateFlow<Map<String, OnlineTrack>> = _tracks.asStateFlow()

    fun init(context: Context) {
        _tracks.value = readAll(context)
    }

    fun register(context: Context, track: OnlineTrack) {
        if (_tracks.value[track.videoId] == track) return
        val next = LinkedHashMap(_tracks.value)
        next.remove(track.videoId)
        next[track.videoId] = track
        while (next.size > MAX_TRACKS) next.remove(next.keys.first())
        persist(context, next)
    }

    fun registerAll(context: Context, tracks: List<OnlineTrack>) {
        if (tracks.isEmpty()) return
        val next = LinkedHashMap(_tracks.value)
        for (track in tracks) {
            next.remove(track.videoId)
            next[track.videoId] = track
        }
        while (next.size > MAX_TRACKS) next.remove(next.keys.first())
        persist(context, next)
    }

    fun trackFor(videoId: String): OnlineTrack? = _tracks.value[videoId]

    fun trackForId(id: Long): OnlineTrack? =
        _tracks.value.values.firstOrNull { OnlineId.idFor(it.videoId) == id }

    /**
     * Display Song for a Library row (favourites / recents).
     * The uri is the watch page, NOT a playable stream — callers
     * must intercept source == "YouTube Music" and re-resolve
     * through MainActivity.playOnlineTrack instead of handing it
     * to ExoPlayer. Returns null when the track is not registered.
     */
    fun songFor(id: Long): Song? = trackForId(id)?.toDisplaySong()

    private fun readAll(context: Context): Map<String, OnlineTrack> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LIST, "[]") ?: "[]"
        val out = LinkedHashMap<String, OnlineTrack>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val videoId = obj.optString("videoId", "")
                if (videoId.isBlank()) continue
                out[videoId] = OnlineTrack(
                    videoId = videoId,
                    title = obj.optString("title", ""),
                    artist = obj.optString("artist", ""),
                    album = obj.optString("album", ""),
                    durationMs = obj.optLong("durationMs", 0L),
                    thumbnailUrl = obj.optString("thumbnailUrl", "")
                        .takeIf { it.isNotBlank() },
                    channelId = obj.optString("channelId", "")
                        .takeIf { it.isNotBlank() },
                    setVideoId = obj.optString("setVideoId", "")
                        .takeIf { it.isNotBlank() }
                )
            }
        } catch (e: Exception) {
            // Corrupt JSON: start empty rather than crash the Library.
        }
        return out
    }

    private fun persist(context: Context, map: Map<String, OnlineTrack>) {
        val array = JSONArray()
        for (track in map.values) {
            array.put(
                JSONObject()
                    .put("videoId", track.videoId)
                    .put("title", track.title)
                    .put("artist", track.artist)
                    .put("album", track.album)
                    .put("durationMs", track.durationMs)
                    .put("thumbnailUrl", track.thumbnailUrl ?: "")
                    .put("channelId", track.channelId ?: "")
                    .put("setVideoId", track.setVideoId ?: "")
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LIST, array.toString()).apply()
        _tracks.value = map
    }
}

/** Display-only Song for an [OnlineTrack] (see OnlineTrackRegistry.songFor). */
fun OnlineTrack.toDisplaySong(): Song = Song(
    id = OnlineId.idFor(videoId),
    title = title,
    artist = artist,
    album = album,
    albumId = 0L,
    durationMs = durationMs,
    uri = Uri.parse("https://music.youtube.com/watch?v=$videoId"),
    source = "YouTube Music",
    storage = "Online",
    thumbnailUrl = thumbnailUrl
)

/**
 * In-memory cache of the Online home (and the last search), so
 * switching tabs does NOT reload it.
 *
 * THE TAB-REFRESH BUG (0.5.29): MainActivity shows one tab at a
 * time with `when (tab)`, so leaving the Online tab destroys
 * OnlineScreen's whole composition — every `remember` (shelves,
 * homeResult, search results) is lost, and coming back runs the
 * home loader again. The user saw a refresh on every Library
 * <-> Online switch. This cache lives outside any composition
 * (like LibraryCache for the device library), keyed by the
 * session it was loaded with: a tab return shows the cached
 * shelves instantly and skips the network call. It is
 * invalidated only by Retry / pull-to-refresh, a sign-in or
 * sign-out, a rejected session, a connectivity change that
 * lands on a fresh tab, or a 30-minute age. This is NOT
 * library auto-refresh (the device library stays manual-only,
 * per the standing rule) — it is just not re-fetching a feed
 * the user already loaded seconds ago.
 */
object OnlineHomeCache {
    private const val MAX_AGE_MS = 30L * 60 * 1000

    var shelves: List<OnlineShelf> = emptyList()
    var homeResult: HomeLoadResult? = null
    var userPlaylists: List<OnlinePlaylist> = emptyList()
    var lastSearchQuery: String = ""
    var lastSearchResults: List<OnlineTrack> = emptyList()
    /** Taste-based "Made for you" tracks (0.5.77). */
    var tasteTracks: List<OnlineTrack> = emptyList()
    private var loadedAtMs: Long = 0L
    private var authKey: String = ""

    private fun key(auth: OnlineAuthState): String =
        "${auth.signedIn}|${auth.sessionVerified}|${auth.visitorData}"

    /** True when the cache holds shelves loaded for this exact session, still fresh. */
    fun isFresh(auth: OnlineAuthState): Boolean =
        shelves.isNotEmpty() && authKey == key(auth) &&
            System.currentTimeMillis() - loadedAtMs < MAX_AGE_MS

    fun store(auth: OnlineAuthState, result: HomeLoadResult, playlists: List<OnlinePlaylist>) {
        shelves = result.shelves
        homeResult = result
        userPlaylists = playlists
        authKey = key(auth)
        loadedAtMs = System.currentTimeMillis()
    }

    fun storeSearch(query: String, results: List<OnlineTrack>) {
        lastSearchQuery = query
        lastSearchResults = results
    }

    fun invalidate() {
        shelves = emptyList()
        homeResult = null
        userPlaylists = emptyList()
        lastSearchQuery = ""
        lastSearchResults = emptyList()
        tasteTracks = emptyList()
        loadedAtMs = 0L
        authKey = ""
    }
}

/**
 * Cache for the signed-in "Your Library" view (0.5.33):
 * the library feed, keyed to the signed-in session, fresh
 * for 30 minutes — opening Your Library twice does not
 * re-fetch it, and a tab return does not lose it. Guest
 * mode never stores anything here.
 */
object OnlineLibraryCache {
    private const val MAX_AGE_MS = 30L * 60 * 1000

    var result: OnlineLibraryResult? = null
    private var loadedAtMs: Long = 0L
    private var authKey: String = ""

    fun isFresh(auth: OnlineAuthState): Boolean =
        result != null && result!!.signedIn &&
            authKey == "${auth.signedIn}|${auth.sessionVerified}|${auth.visitorData}" &&
            System.currentTimeMillis() - loadedAtMs < MAX_AGE_MS

    fun store(auth: OnlineAuthState, value: OnlineLibraryResult) {
        result = value
        authKey = "${auth.signedIn}|${auth.sessionVerified}|${auth.visitorData}"
        loadedAtMs = System.currentTimeMillis()
    }

    fun invalidate() {
        result = null
        loadedAtMs = 0L
        authKey = ""
    }
}
