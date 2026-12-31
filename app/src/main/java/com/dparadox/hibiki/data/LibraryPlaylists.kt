package com.dparadox.hibiki.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Where the library list comes from (Settings > Library). */
enum class LibraryMode { ALL, INTERNAL, SD_CARD, FOLDERS }

/** Music-list sort order (sort icon, top corner). Persisted. */
enum class LibrarySortOrder(val label: String) {
    NAME_ASC("Name (A to Z)"),
    NAME_DESC("Name (Z to A)"),
    DATE_NEWEST("Date (newest first)"),
    DATE_OLDEST("Date (oldest first)"),
    SIZE_LARGEST("Size (largest first)"),
    SIZE_SMALLEST("Size (smallest first)")
}

/** Apply [order]; name breaks ties so the list never shuffles. */
fun List<Song>.sortedForLibrary(order: LibrarySortOrder): List<Song> =
    when (order) {
        LibrarySortOrder.NAME_ASC -> sortedBy { it.title.lowercase() }
        LibrarySortOrder.NAME_DESC ->
            sortedByDescending { it.title.lowercase() }
        LibrarySortOrder.DATE_NEWEST -> sortedWith(
            compareByDescending<Song> { it.dateAddedMs }
                .thenBy { it.title.lowercase() }
        )
        LibrarySortOrder.DATE_OLDEST -> sortedWith(
            compareBy<Song> { it.dateAddedMs }
                .thenBy { it.title.lowercase() }
        )
        LibrarySortOrder.SIZE_LARGEST -> sortedWith(
            compareByDescending<Song> { it.sizeBytes }
                .thenBy { it.title.lowercase() }
        )
        LibrarySortOrder.SIZE_SMALLEST -> sortedWith(
            compareBy<Song> { it.sizeBytes }
                .thenBy { it.title.lowercase() }
        )
    }

/**
 * Human-readable path for a persisted SAF tree URI, e.g.
 * "Internal / Music/Anime" or "SD card / Music". SAF document ids
 * look like "primary:Music/Anime" (internal) or "<volume>:Music".
 */
fun libraryFolderDisplayPath(uriString: String): String {
    val decoded = try { Uri.decode(uriString) } catch (e: Exception) { uriString }
    val docId = decoded.substringAfter("/tree/", decoded)
        .substringBefore("/document/")
    val volume = docId.substringBefore(':', "")
    val path = docId.substringAfter(':', docId).trim('/')
    val storage = if (volume == "primary" || volume.isBlank()) {
        Song.SOURCE_INTERNAL
    } else {
        Song.SOURCE_SD
    }
    return if (path.isBlank()) storage else "$storage / $path"
}

data class LibrarySettings(
    val mode: LibraryMode = LibraryMode.ALL,
    /** Persisted SAF tree URIs chosen by the user. */
    val folderUris: List<String> = emptyList()
)

/** Process-wide library-source settings, backed by [HibikiPrefs]. */
object LibrarySettingsStore {
    private val _settings = MutableStateFlow(LibrarySettings())
    val settings: StateFlow<LibrarySettings> = _settings
    @Volatile private var loaded = false

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = HibikiPrefs(context.applicationContext)
            val stored = LibrarySettings(prefs.libraryMode(), prefs.libraryFolders())
            // Invalid persisted state (selected-folders mode with no
            // folder chosen, e.g. after clearing the selection or an
            // older build) must not scan to an empty library on
            // re-enter: fall back to All and repair the stored mode.
            val normalized = if (stored.mode == LibraryMode.FOLDERS &&
                stored.folderUris.isEmpty()
            ) {
                stored.copy(mode = LibraryMode.ALL)
            } else stored
            if (normalized != stored) prefs.setLibraryMode(normalized.mode)
            _settings.value = normalized
            loaded = true
        }
    }

    /** Re-read from prefs after a backup restore (0.5.77). */
    fun reload(context: Context) {
        synchronized(this) { loaded = false }
        init(context)
    }

    fun update(context: Context, settings: LibrarySettings) {
        init(context)
        // Same guard as init(): FOLDERS with no folders is not a
        // usable selection, so it resolves to All instead of an
        // empty library. Adding a folder later re-enables FOLDERS.
        val normalized = if (settings.mode == LibraryMode.FOLDERS &&
            settings.folderUris.isEmpty()
        ) {
            settings.copy(mode = LibraryMode.ALL)
        } else settings
        _settings.value = normalized
        val prefs = HibikiPrefs(context.applicationContext)
        prefs.setLibraryMode(normalized.mode)
        prefs.setLibraryFolders(normalized.folderUris)
    }
}

/**
 * One song inside a playlist. Stores the URI plus a title snapshot so
 * folder (SAF) songs keep working even though they have no MediaStore
 * row; MediaStore songs are stored the same way for uniformity.
 */
data class PlaylistEntry(
    val uri: String,
    val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val source: String
) {
    fun toSong(): Song = Song(
        id = songId,
        title = title,
        artist = artist,
        album = album,
        albumId = 0L,
        durationMs = durationMs,
        uri = Uri.parse(uri),
        source = source
    )

    companion object {
        fun fromSong(song: Song): PlaylistEntry = PlaylistEntry(
            uri = song.uri.toString(),
            songId = song.id,
            title = song.title,
            artist = song.artist,
            album = song.album,
            durationMs = song.durationMs,
            source = song.source
        )
    }
}

data class Playlist(
    val id: Long,
    val name: String,
    val entries: List<PlaylistEntry> = emptyList()
)

/**
 * Offline playlists persisted as JSON in SharedPreferences.
 * Simple and correct for a personal library; no database needed.
 */
object PlaylistStore {
    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists
    private var prefs: HibikiPrefs? = null

    fun init(context: Context) {
        if (prefs != null) return
        val p = HibikiPrefs(context.applicationContext)
        prefs = p
        _playlists.value = decode(p.playlistsJson())
    }

    /** Re-read from prefs after a backup restore (0.5.77). */
    fun reload(context: Context) {
        prefs = null
        init(context)
    }

    fun create(name: String): Playlist {
        val playlist = Playlist(
            id = System.currentTimeMillis(),
            name = name.trim().ifBlank { "Untitled playlist" }
        )
        save(_playlists.value + playlist)
        return playlist
    }

    fun rename(id: Long, name: String) {
        save(_playlists.value.map {
            if (it.id == id) it.copy(name = name.trim().ifBlank { it.name }) else it
        })
    }

    fun delete(id: Long) {
        save(_playlists.value.filter { it.id != id })
    }

    /** Returns false if the song is already in that playlist. */
    fun addSong(playlistId: Long, song: Song): Boolean {
        var added = false
        val updated = _playlists.value.map { playlist ->
            if (playlist.id != playlistId) {
                playlist
            } else if (playlist.entries.any { it.uri == song.uri.toString() }) {
                playlist
            } else {
                added = true
                playlist.copy(entries = playlist.entries + PlaylistEntry.fromSong(song))
            }
        }
        if (added) save(updated)
        return added
    }

    /**
     * Remove playlist entries whose file no longer exists (deleted
     * folder/file). Entries still in the refreshed library are kept
     * without touching storage; the rest are probed by opening the
     * URI, so a song from an unselected folder is not removed just
     * for being outside the current library source. Call off the
     * main thread. Returns how many entries were removed.
     */
    fun pruneMissing(context: Context, validUris: Set<String>, sdAvailable: Boolean = true): Int {
        var removed = 0
        val updated = _playlists.value.map { playlist ->
            val kept = playlist.entries.filter { entry ->
                // SD card ejected/unmounted is not proof of deletion:
                // keep SD entries until a scan sees SD songs again.
                val exists = entry.uri in validUris ||
                    (entry.source == Song.SOURCE_SD && !sdAvailable) || try {
                    context.contentResolver
                        .openAssetFileDescriptor(Uri.parse(entry.uri), "r")
                        ?.use { true } ?: false
                } catch (e: SecurityException) {
                    // Grant released (folder removed) is not proof
                    // the file is gone: keep the entry so re-adding
                    // the folder restores the playlist.
                    true
                } catch (e: Exception) {
                    false
                }
                if (!exists) removed++
                exists
            }
            if (kept.size == playlist.entries.size) playlist
            else playlist.copy(entries = kept)
        }
        if (removed > 0) save(updated)
        return removed
    }

    fun removeEntry(playlistId: Long, uri: String) {
        save(_playlists.value.map { playlist ->
            if (playlist.id == playlistId) {
                playlist.copy(entries = playlist.entries.filter { it.uri != uri })
            } else playlist
        })
    }

    private fun save(playlists: List<Playlist>) {
        _playlists.value = playlists
        prefs?.setPlaylistsJson(encode(playlists))
    }

    private fun encode(playlists: List<Playlist>): String {
        val array = JSONArray()
        playlists.forEach { playlist ->
            val obj = JSONObject()
            obj.put("id", playlist.id)
            obj.put("name", playlist.name)
            val entries = JSONArray()
            playlist.entries.forEach { e ->
                val eo = JSONObject()
                eo.put("uri", e.uri)
                eo.put("songId", e.songId)
                eo.put("title", e.title)
                eo.put("artist", e.artist)
                eo.put("album", e.album)
                eo.put("durationMs", e.durationMs)
                eo.put("source", e.source)
                entries.put(eo)
            }
            obj.put("entries", entries)
            array.put(obj)
        }
        return array.toString()
    }

    private fun decode(json: String): List<Playlist> {
        if (json.isBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                val entriesArray = obj.optJSONArray("entries") ?: JSONArray()
                val entries = (0 until entriesArray.length()).mapNotNull { j ->
                    val eo = entriesArray.optJSONObject(j) ?: return@mapNotNull null
                    PlaylistEntry(
                        uri = eo.optString("uri"),
                        songId = eo.optLong("songId"),
                        title = eo.optString("title", "Unknown title"),
                        artist = eo.optString("artist", "Unknown artist"),
                        album = eo.optString("album"),
                        durationMs = eo.optLong("durationMs"),
                        source = eo.optString("source", Song.SOURCE_INTERNAL)
                    )
                }.filter { it.uri.isNotBlank() }
                Playlist(
                    id = obj.optLong("id"),
                    name = obj.optString("name", "Untitled playlist"),
                    entries = entries
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
