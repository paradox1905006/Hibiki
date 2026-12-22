package com.dparadox.hibiki.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Where the library list comes from (Settings > Library). */
enum class LibraryMode { ALL, INTERNAL, SD_CARD, FOLDERS }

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
            _settings.value = LibrarySettings(prefs.libraryMode(), prefs.libraryFolders())
            loaded = true
        }
    }

    fun update(context: Context, settings: LibrarySettings) {
        init(context)
        _settings.value = settings
        val prefs = HibikiPrefs(context.applicationContext)
        prefs.setLibraryMode(settings.mode)
        prefs.setLibraryFolders(settings.folderUris)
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
