package com.dparadox.hibiki.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val uri: Uri,
    /** Library section this song came from: Internal / SD card / folder name. */
    val source: String = "Internal",
    /** Storage the file lives on: "Internal" or "SD card". */
    val storage: String = SOURCE_INTERNAL,
    /** Immediate folder containing the file (display name). */
    val folderName: String = "",
    /** Folder path relative to its storage root, e.g. "Music/Anime". */
    val folderPath: String = "",
    /**
     * Same physical file seen via MediaStore and via a chosen SAF
     * folder must collapse to one row in ALL mode. Loaders fill
     * this with "storage|relative/path/file.ext"; blank = use URI.
     */
    val filePathKey: String = "",
    /** When the file was added/modified, epoch ms; 0 = unknown. */
    val dateAddedMs: Long = 0L,
    /** File size in bytes; 0 = unknown. */
    val sizeBytes: Long = 0L,
    /**
     * Remote artwork URL (YouTube Music thumbnail) for online
     * songs, null for local songs. Carried through to the
     * playing Song so SHOW_THUMBNAIL can load the song's real
     * art over HTTP — albumId is 0 for online songs, so
     * albumArtUri is always null for them and the old code fell
     * back to the companion face in SHOW mode.
     */
    val thumbnailUrl: String? = null
) {
    /** Stable key grouping songs by containing folder + storage. */
    val folderKey: String
        get() = storage + "|" + folderPath.ifBlank { folderName }

    companion object {
        const val SOURCE_INTERNAL = "Internal"
        const val SOURCE_SD = "SD card"
    }

    /**
     * True only when MediaStore gave this song a real album id.
     * Folder (SAF) songs and playlist entries carry albumId 0, which
     * is not a real album: building an ".../albumart/0" URI for them
     * made the player metadata claim artwork exists, so the lock
     * screen / queue / widgets tried to decode a bogus URI (and on
     * some providers got a generic placeholder) instead of falling
     * back to the companion face right away.
     */
    val hasAlbumArt: Boolean
        get() = albumId > 0L

    /** Album artwork URI, or null when there is no album art. */
    val albumArtUri: Uri?
        get() = if (hasAlbumArt) {
            ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"),
                albumId
            )
        } else {
            null
        }

    /** Remote artwork URI (http/https thumbnail), or null. */
    val remoteArtworkUri: Uri?
        get() = thumbnailUrl
            ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            ?.let { Uri.parse(it) }
}

object MusicRepository {

    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "m4a", "aac", "flac", "ogg", "opus", "wav", "wma", "amr", "3gp"
    )
    private const val MAX_FOLDER_DEPTH = 8
    private const val MAX_FOLDER_SONGS = 5000

    /**
     * Load songs from the selected library source(s) only.
     * ALL = internal + SD card (MediaStore) + any chosen folders.
     * INTERNAL / SD_CARD filter MediaStore by volume; FOLDERS scans
     * only the chosen SAF folder trees.
     */
    /** [authoritative]=false when a source failed (permission/revoked
     * folder): caller must keep old list/cache, never prune. */
    data class ScanResult(val songs: List<Song>, val authoritative: Boolean)

    suspend fun loadSongs(
        context: Context,
        settings: LibrarySettings = LibrarySettings()
    ): ScanResult = withContext(Dispatchers.IO) {
        val songs = mutableListOf<Song>()
        var authoritative = true
        // Defence in depth: FOLDERS with no chosen folder scans All,
        // never an empty library (LibrarySettingsStore also
        // normalizes this state before it is persisted).
        val effectiveMode = if (settings.mode == LibraryMode.FOLDERS &&
            settings.folderUris.isEmpty()
        ) LibraryMode.ALL else settings.mode
        when (effectiveMode) {
            LibraryMode.ALL -> {
                val ms = loadMediaStoreSongs(context, volumeFilter = null)
                val fo = loadFolderSongs(context, settings.folderUris)
                songs += ms.first; songs += fo.first
                authoritative = ms.second && fo.second
            }
            LibraryMode.INTERNAL -> {
                val r = loadMediaStoreSongs(context, Song.SOURCE_INTERNAL)
                songs += r.first; authoritative = r.second
            }
            LibraryMode.SD_CARD -> {
                val r = loadMediaStoreSongs(context, Song.SOURCE_SD)
                songs += r.first; authoritative = r.second
            }
            LibraryMode.FOLDERS -> {
                val r = loadFolderSongs(context, settings.folderUris)
                songs += r.first; authoritative = r.second
            }
        }
        // De-duplicate (a folder may overlap MediaStore: same file,
        // different URI schemes) and sort. MediaStore rows come
        // first, so the copy with album art wins.
        ScanResult(
            songs.distinctBy {
                it.filePathKey.ifBlank { it.uri.toString() }
            }.sortedBy { it.title.lowercase() },
            authoritative
        )
    }

    private fun loadMediaStoreSongs(
        context: Context,
        volumeFilter: String?
    ): Pair<List<Song>, Boolean> {
        var ok = true
        val songs = mutableListOf<Song>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.SIZE,
            @Suppress("DEPRECATION") MediaStore.Audio.Media.DATA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Audio.Media.VOLUME_NAME)
            projection.add(MediaStore.Audio.Media.RELATIVE_PATH)
        }
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND " +
            "${MediaStore.Audio.Media.DURATION} > 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        try {
            val queriedCursor = context.contentResolver.query(
                collection, projection.toTypedArray(), selection, null, sortOrder
            )
            // A null cursor is a failed query, not an empty
            // library: mark the scan non-authoritative so the
            // caller keeps the old list/cache instead of pruning.
            if (queriedCursor == null) ok = false
            queriedCursor?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val dateModifiedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val dataCol = cursor.getColumnIndex(
                    @Suppress("DEPRECATION") MediaStore.Audio.Media.DATA
                )
                val volumeCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.VOLUME_NAME)
                } else -1
                val relativeCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                while (cursor.moveToNext()) {
                    val source = classifyVolume(
                        volumeName = if (volumeCol >= 0) cursor.getString(volumeCol) else null,
                        path = if (dataCol >= 0) cursor.getString(dataCol) else null
                    )
                    if (volumeFilter != null && source != volumeFilter) continue
                    val id = cursor.getLong(idCol)
                    val dataPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    // Stale MediaStore row: the folder/file was
                    // deleted outside Hibiki but MediaStore has not
                    // caught up yet. Without this check the deleted
                    // songs stayed in the library until app data
                    // was cleared. Rows without a path are kept.
                    if (!dataPath.isNullOrBlank() &&
                        !File(dataPath).exists()
                    ) continue
                    // Folder grouping: RELATIVE_PATH on Android 10+
                    // ("Music/Anime/"), parent of DATA before that.
                    val folderPath = (
                        if (relativeCol >= 0) cursor.getString(relativeCol) else null
                        )?.trim('/')?.takeIf { it.isNotBlank() }
                        ?: dataPath?.substringBeforeLast('/', "")
                            ?.let { parent ->
                                parent.removePrefix("/storage/emulated/0/")
                                    .removePrefix("/sdcard/")
                                    .let { rel ->
                                        // /storage/<volume-id>/Music -> Music
                                        if (rel.startsWith("/storage/")) {
                                            rel.removePrefix("/storage/")
                                                .substringAfter('/', "")
                                        } else rel
                                    }
                            }?.trim('/')?.takeIf { it.isNotBlank() }
                        ?: "Music"
                    val folderName = folderPath.substringAfterLast('/')
                    songs.add(
                        Song(
                            id = id,
                            title = cursor.getString(titleCol) ?: "Unknown title",
                            artist = cursor.getString(artistCol)
                                ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                                ?: "Unknown artist",
                            album = cursor.getString(albumCol) ?: "",
                            albumId = cursor.getLong(albumIdCol),
                            durationMs = cursor.getLong(durationCol),
                            uri = ContentUris.withAppendedId(collection, id),
                            source = source,
                            storage = source,
                            folderName = folderName,
                            folderPath = folderPath,
                            // DATE_ADDED/MODIFIED are epoch seconds.
                            dateAddedMs = maxOf(
                                if (dateAddedCol >= 0) cursor.getLong(dateAddedCol) else 0L,
                                if (dateModifiedCol >= 0) cursor.getLong(dateModifiedCol) else 0L
                            ) * 1000L,
                            sizeBytes = if (sizeCol >= 0) {
                                cursor.getLong(sizeCol).coerceAtLeast(0L)
                            } else 0L,
                            filePathKey = dataPath?.let { path ->
                                val rel = path
                                    .removePrefix("/storage/emulated/0/")
                                    .removePrefix("/sdcard/")
                                    .let { p ->
                                        if (p.startsWith("/storage/")) {
                                            p.removePrefix("/storage/")
                                                .substringAfter('/', "")
                                        } else p
                                    }
                                if (rel.isBlank() || rel == path) ""
                                else source + "|" + rel.lowercase()
                            } ?: ""
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            ok = false
        }
        return songs to ok
    }

    /**
     * Internal vs SD card: MediaStore volume name is authoritative on
     * Android 10+ ("external_primary" = internal shared storage, any
     * other volume = removable/SD). Path prefix is the pre-Q fallback.
     */
    private fun classifyVolume(volumeName: String?, path: String?): String {
        if (!volumeName.isNullOrBlank()) {
            return if (volumeName == MediaStore.VOLUME_EXTERNAL_PRIMARY) {
                Song.SOURCE_INTERNAL
            } else {
                Song.SOURCE_SD
            }
        }
        if (!path.isNullOrBlank()) {
            return if (path.startsWith("/storage/emulated/") ||
                path.startsWith("/sdcard/")
            ) {
                Song.SOURCE_INTERNAL
            } else {
                Song.SOURCE_SD
            }
        }
        return Song.SOURCE_INTERNAL
    }

    /** Recursively scan chosen SAF folder trees for audio files. */
    private fun loadFolderSongs(
        context: Context, folderUris: List<String>
    ): Pair<List<Song>, Boolean> {
        val songs = mutableListOf<Song>()
        var ok = true
        for (uriString in folderUris) {
            if (songs.size >= MAX_FOLDER_SONGS) {
                // Count cap reached with folders still unscanned:
                // truncated, so not authoritative.
                ok = false
                break
            }
            try {
                val tree = DocumentFile.fromTreeUri(context, Uri.parse(uriString))
                if (tree == null || !tree.exists()) { ok = false; continue }
                val folderName = tree.name?.takeIf { it.isNotBlank() } ?: "Folder"
                if (!collectFolderSongs(
                        context, tree, folderName,
                        storage = classifyTreeUri(uriString),
                        relativePath = folderName,
                        depth = 0, out = songs
                    )
                ) ok = false
            } catch (e: Exception) {
                ok = false
            }
        }
        return songs to ok
    }

    /**
     * SAF tree document ids look like "primary:Music/Anime" for
     * internal storage and "<volume-id>:Music" for an SD card.
     */
    private fun classifyTreeUri(uriString: String): String {
        val decoded = try {
            Uri.decode(uriString)
        } catch (e: Exception) {
            uriString
        }
        val docPart = decoded.substringAfter("/tree/", decoded)
        return if (docPart.startsWith("primary:") ||
            docPart.startsWith("primary%3A", ignoreCase = true)
        ) {
            Song.SOURCE_INTERNAL
        } else {
            Song.SOURCE_SD
        }
    }

    /**
     * Returns true only when the whole subtree was scanned.
     * False (scan not authoritative, caller keeps the old list)
     * when listing a folder fails or the depth/count cap
     * truncates the scan, so a partial folder scan can never
     * prune songs it simply did not reach.
     */
    private fun collectFolderSongs(
        context: Context,
        dir: DocumentFile,
        sourceName: String,
        storage: String,
        relativePath: String,
        depth: Int,
        out: MutableList<Song>
    ): Boolean {
        if (depth > MAX_FOLDER_DEPTH || out.size >= MAX_FOLDER_SONGS) {
            return false
        }
        val children = try {
            dir.listFiles()
        } catch (e: Exception) {
            return false
        }
        var complete = true
        for (child in children) {
            if (out.size >= MAX_FOLDER_SONGS) return false
            try {
                when {
                    child.isDirectory -> {
                        val childName = child.name?.takeIf { it.isNotBlank() }
                            ?: "Folder"
                        if (!collectFolderSongs(
                                context, child, sourceName, storage,
                                relativePath = "$relativePath/$childName",
                                depth = depth + 1, out = out
                            )
                        ) complete = false
                    }
                    child.isFile && isAudioFile(child) ->
                        out.add(
                            songFromDocument(
                                context, child, sourceName, storage, relativePath
                            )
                        )
                }
            } catch (e: Exception) {
                // Unreadable entry: skip.
            }
        }
        return complete
    }

    private fun isAudioFile(file: DocumentFile): Boolean {
        val type = file.type
        if (type != null && type.startsWith("audio/")) return true
        val ext = file.name?.substringAfterLast('.', "")?.lowercase()
        return ext in AUDIO_EXTENSIONS
    }

    private fun songFromDocument(
        context: Context,
        file: DocumentFile,
        sourceName: String,
        storage: String,
        folderPath: String
    ): Song {
        val uri = file.uri
        val fileName = file.name ?: "Unknown title"
        var title = fileName.substringBeforeLast('.').ifBlank { fileName }
        var artist = "Unknown artist"
        var album = ""
        var durationMs = 0L
        // Best-effort metadata; failures just keep filename/unknown.
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_TITLE
            )?.takeIf { it.isNotBlank() }?.let { title = it }
            retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_ARTIST
            )?.takeIf { it.isNotBlank() }?.let { artist = it }
            retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_ALBUM
            )?.let { album = it }
            durationMs = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            // Keep filename-based values.
        } finally {
            try { retriever.release() } catch (e: Exception) { }
        }
        // Negative id derived from URI so folder songs never clash with
        // MediaStore ids in favorites/recents/queue.
        val hash = uri.toString().hashCode()
        val id = -((hash and 0x7fffffff) + 1L)
        return Song(
            id = id,
            title = title,
            artist = artist,
            album = album,
            albumId = 0L,
            durationMs = durationMs,
            uri = uri,
            source = sourceName,
            storage = storage,
            folderName = folderPath.substringAfterLast('/'),
            folderPath = folderPath,
            dateAddedMs = try { file.lastModified() } catch (e: Exception) { 0L },
            sizeBytes = try { file.length().coerceAtLeast(0L) } catch (e: Exception) { 0L },
            filePathKey = run {
                // Document id: "primary:Music/Anime/x.mp3" (internal)
                // or "<volume-id>:Music/x.mp3" (SD card).
                val docId = try {
                    android.provider.DocumentsContract
                        .getDocumentId(uri)
                } catch (e: Exception) {
                    ""
                }
                val rel = docId.substringAfter(':', "")
                if (rel.isBlank()) "" else storage + "|" +
                    rel.lowercase()
            }
        )
    }
}

/**
 * One song of the persisted playback queue (see
 * [HibikiPrefs.savePersistedQueueItems]). Everything needed to rebuild
 * the MediaItem after process death without rescanning the library:
 * [mediaId] is the original MediaItem id (the song id as a string),
 * [uri] the playable content URI, plus display metadata. [durationMs]
 * is 0 when unknown (the player re-derives it on prepare anyway).
 * [artworkUri] is null when the song has no album art.
 */
data class PersistedQueueItem(
    val mediaId: String,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUri: String?
) {
    /** Numeric song id, null if the media id was not a song id. */
    val songId: Long?
        get() = mediaId.toLongOrNull()
}

/**
 * The persisted queue plus where playback left off. [currentIndex] is
 * an index into [items] (already adjusted if the queue was windowed
 * for storage), [positionMs] the saved position inside that song.
 * [repeatMode] is the raw Player.REPEAT_MODE_* value (0 off, 1 all,
 * 2 one), stored as an Int so this file needs no media3 dependency.
 * [currentIsFavorite] is a snapshot only: favorites themselves live in
 * [HibikiPrefs.favorites] and stay authoritative on restore, so a
 * favorite toggled after the snapshot is never overwritten.
 */
data class PersistedQueue(
    val items: List<PersistedQueueItem>,
    val currentIndex: Int,
    val positionMs: Long,
    val shuffleEnabled: Boolean,
    val repeatMode: Int,
    val currentIsFavorite: Boolean
) {
    val currentItem: PersistedQueueItem?
        get() = items.getOrNull(currentIndex)
}

/** Small SharedPreferences store: favorites, recents, EQ preset. */
data class PersistedLibrary(
    val songs: List<Song>,
    val settings: LibrarySettings,
    val loadedAtMs: Long
)

class HibikiPrefs(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences("hibiki_prefs", Context.MODE_PRIVATE)

    /**
     * Persisted library list (disk cache). Auto-refresh is fully
     * OFF: cold start / process death shows this list instantly
     * with no rescan. Only manual pull/button refresh (or a
     * library-source change the user makes in Settings) rescans
     * and rewrites this file. Written atomically via tmp+rename.
     */
    fun saveLibraryCache(
        songs: List<Song>, settings: LibrarySettings, loadedAtMs: Long
    ) {
        try {
            val array = JSONArray()
            for (song in songs) {
                val o = JSONObject()
                o.put("id", song.id); o.put("title", song.title)
                o.put("artist", song.artist); o.put("album", song.album)
                o.put("albumId", song.albumId); o.put("dur", song.durationMs)
                o.put("uri", song.uri.toString()); o.put("source", song.source)
                o.put("storage", song.storage); o.put("folderName", song.folderName)
                o.put("folderPath", song.folderPath); o.put("fpk", song.filePathKey)
                o.put("date", song.dateAddedMs); o.put("size", song.sizeBytes)
                array.put(o)
            }
            val root = JSONObject()
            root.put("v", 1); root.put("loadedAt", loadedAtMs)
            root.put("mode", settings.mode.name)
            root.put("folders", JSONArray(settings.folderUris))
            root.put("songs", array)
            val dir = appContext.filesDir
            val tmp = File(dir, "library_cache.json.tmp")
            tmp.writeText(root.toString())
            val dest = File(dir, "library_cache.json")
            if (!tmp.renameTo(dest)) {
                dest.writeText(root.toString()); tmp.delete()
            }
        } catch (e: Exception) {
            // Cache write failure must never break a refresh; the
            // in-memory list is already shown.
        }
    }

    /** Disk-cached library, or null if never scanned / unreadable. */
    fun loadLibraryCache(): PersistedLibrary? {
        return try {
            val file = File(appContext.filesDir, "library_cache.json")
            if (!file.exists()) return null
            val root = JSONObject(file.readText())
            val loadedAt = root.optLong("loadedAt", 0L)
            if (loadedAt <= 0L) return null
            val mode = runCatching {
                LibraryMode.valueOf(root.optString("mode", LibraryMode.ALL.name))
            }.getOrDefault(LibraryMode.ALL)
            val foldersJson = root.optJSONArray("folders")
            val folders = if (foldersJson == null) emptyList() else
                (0 until foldersJson.length()).mapNotNull {
                    foldersJson.optString(it).takeIf { f -> f.isNotBlank() }
                }
            val array = root.optJSONArray("songs") ?: return null
            val songs = (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val uri = o.optString("uri")
                if (uri.isBlank()) return@mapNotNull null
                Song(
                    id = o.optLong("id", 0L),
                    title = o.optString("title").ifBlank { "Unknown title" },
                    artist = o.optString("artist").ifBlank { "Unknown artist" },
                    album = o.optString("album"),
                    albumId = o.optLong("albumId", 0L),
                    durationMs = o.optLong("dur", 0L).coerceAtLeast(0L),
                    uri = Uri.parse(uri),
                    source = o.optString("source").ifBlank { Song.SOURCE_INTERNAL },
                    storage = o.optString("storage").ifBlank { Song.SOURCE_INTERNAL },
                    folderName = o.optString("folderName"),
                    folderPath = o.optString("folderPath"),
                    filePathKey = o.optString("fpk"),
                    dateAddedMs = o.optLong("date", 0L).coerceAtLeast(0L),
                    sizeBytes = o.optLong("size", 0L).coerceAtLeast(0L)
                )
            }
            // Empty list is a valid cache (all songs deleted, then
            // manual refresh): still no auto-rescan on cold start.
            PersistedLibrary(songs, LibrarySettings(mode, folders), loadedAt)
        } catch (e: Exception) {
            null
        }
    }

    fun favorites(): Set<Long> =
        prefs.getStringSet(KEY_FAVORITES, emptySet())
            ?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()

    fun setFavorite(songId: Long, favorite: Boolean) {
        val current = favorites().toMutableSet()
        if (favorite) current.add(songId) else current.remove(songId)
        prefs.edit().putStringSet(KEY_FAVORITES, current.map { it.toString() }.toSet()).apply()
    }

    fun recents(): List<Long> =
        prefs.getString(KEY_RECENTS, "")
            ?.split(",")?.mapNotNull { it.toLongOrNull() } ?: emptyList()

    /**
     * Drop favorites/recents pointing at MediaStore songs that no
     * longer exist (deleted folder/file), so their counts fall back
     * to zero instead of staying stale until data is cleared.
     * Negative ids are SAF folder songs: they are kept, since the
     * folder may simply be unselected right now.
     */
    fun pruneMissingSongs(validSongIds: Set<Long>) {
        val favs = favorites().filter { it < 0 || it in validSongIds }
        val recs = recents().filter { it < 0 || it in validSongIds }
        prefs.edit()
            .putStringSet(KEY_FAVORITES, favs.map { it.toString() }.toSet())
            .putString(KEY_RECENTS, recs.joinToString(","))
            .apply()
    }

    fun pushRecent(songId: Long) {
        val updated = (listOf(songId) + recents().filter { it != songId }).take(30)
        prefs.edit().putString(KEY_RECENTS, updated.joinToString(",")).apply()
    }

    fun eqPresetName(): String = prefs.getString(KEY_EQ_PRESET, "Flat") ?: "Flat"

    fun setEqPresetName(name: String) {
        prefs.edit().putString(KEY_EQ_PRESET, name).apply()
    }

    /** Custom band levels as fractions in -1f..1f, comma separated. */
    fun customBandFractions(): List<Float> =
        prefs.getString(KEY_EQ_CUSTOM, "")
            ?.split(",")?.mapNotNull { it.toFloatOrNull() } ?: emptyList()

    fun setCustomBandFractions(values: List<Float>) {
        prefs.edit().putString(KEY_EQ_CUSTOM, values.joinToString(",")).apply()
    }

    fun lockVisualizerEnabled(): Boolean =
        prefs.getBoolean(KEY_LOCK_VISUALIZER, true)

    fun setLockVisualizerEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_VISUALIZER, enabled).apply()
    }

    fun visualizerStyle(): VisualizerStyle =
        runCatching {
            VisualizerStyle.valueOf(
                prefs.getString(KEY_VIS_STYLE, VisualizerStyle.BEAM.name)
                    ?: VisualizerStyle.BEAM.name
            )
        }.getOrDefault(VisualizerStyle.BEAM)

    fun setVisualizerStyle(style: VisualizerStyle) {
        prefs.edit().putString(KEY_VIS_STYLE, style.name).apply()
    }

    fun visualizerColorMode(): VisualizerColorMode =
        runCatching {
            VisualizerColorMode.valueOf(
                prefs.getString(KEY_VIS_COLOR_MODE, VisualizerColorMode.STATIC.name)
                    ?: VisualizerColorMode.STATIC.name
            )
        }.getOrDefault(VisualizerColorMode.STATIC)

    fun setVisualizerColorMode(mode: VisualizerColorMode) {
        prefs.edit().putString(KEY_VIS_COLOR_MODE, mode.name).apply()
    }

    fun visualizerStaticColorArgb(): Long =
        prefs.getLong(KEY_VIS_COLOR, VisualizerSettings.DEFAULT_COLOR_ARGB)

    fun setVisualizerStaticColorArgb(argb: Long) {
        prefs.edit().putLong(KEY_VIS_COLOR, argb).apply()
    }

    fun themeMode(): ThemeMode = runCatching {
        ThemeMode.valueOf(prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name) ?: ThemeMode.DARK.name)
    }.getOrDefault(ThemeMode.DARK)
    fun setThemeMode(mode: ThemeMode) { prefs.edit().putString(KEY_THEME_MODE, mode.name).apply() }
    fun liquidGlass(): Boolean = prefs.getBoolean(KEY_LIQUID_GLASS, false)
    fun setLiquidGlass(enabled: Boolean) { prefs.edit().putBoolean(KEY_LIQUID_GLASS, enabled).apply() }
    /** Material You dynamic colour; only used when Waifu Theme is off. */
    fun materialYouEnabled(): Boolean =
        prefs.getBoolean(KEY_MATERIAL_YOU, true)
    fun setMaterialYouEnabled(v: Boolean) {
        prefs.edit().putBoolean(KEY_MATERIAL_YOU, v).apply()
    }

    fun visualizerEnabled(): Boolean = prefs.getBoolean(KEY_VIS_ENABLED, true)
    fun setVisualizerEnabled(v: Boolean) { prefs.edit().putBoolean(KEY_VIS_ENABLED, v).apply() }
    fun visualizerSize(): Float = prefs.getFloat(KEY_VIS_SIZE, 1f)
    fun setVisualizerSize(v: Float) { prefs.edit().putFloat(KEY_VIS_SIZE, v).apply() }
    fun visualizerSpeed(): Float = prefs.getFloat(KEY_VIS_SPEED, 1f)
    fun setVisualizerSpeed(v: Float) { prefs.edit().putFloat(KEY_VIS_SPEED, v).apply() }
    fun visualizerAnywhere(): Boolean = prefs.getBoolean(KEY_VIS_ANYWHERE, false)
    fun setVisualizerAnywhere(v: Boolean) { prefs.edit().putBoolean(KEY_VIS_ANYWHERE, v).apply() }
    /** Visualizer bar opacity 0.1f..1f (0.5.77 slider). */
    fun visualizerOpacity(): Float =
        prefs.getFloat(KEY_VIS_OPACITY, 1f).coerceIn(0.1f, 1f)
    fun setVisualizerOpacity(v: Float) {
        prefs.edit().putFloat(KEY_VIS_OPACITY, v.coerceIn(0.1f, 1f)).apply()
    }
    /** Visualizer bar thickness scale 0.4f..1.8f (0.5.77 slider). */
    fun visualizerThickness(): Float =
        prefs.getFloat(KEY_VIS_THICKNESS, 1f).coerceIn(0.4f, 1.8f)
    fun setVisualizerThickness(v: Float) {
        prefs.edit().putFloat(KEY_VIS_THICKNESS, v.coerceIn(0.4f, 1.8f)).apply()
    }
    /**
     * Endless autoplay (0.5.77): when the queue ends, keep playing
     * related songs until the user stops. Default on.
     */
    fun autoplayEnabled(): Boolean = prefs.getBoolean(KEY_AUTOPLAY, true)
    fun setAutoplayEnabled(v: Boolean) {
        prefs.edit().putBoolean(KEY_AUTOPLAY, v).apply()
    }
    /** Floating visualizer vertical position as fraction of screen height, -1 = unset. */
    fun overlayYFraction(): Float = prefs.getFloat(KEY_OVERLAY_Y, -1f)
    fun setOverlayYFraction(v: Float) { prefs.edit().putFloat(KEY_OVERLAY_Y, v).apply() }

    fun libraryMode(): LibraryMode = runCatching {
        LibraryMode.valueOf(
            prefs.getString(KEY_LIBRARY_MODE, LibraryMode.ALL.name) ?: LibraryMode.ALL.name
        )
    }.getOrDefault(LibraryMode.ALL)
    fun setLibraryMode(mode: LibraryMode) {
        prefs.edit().putString(KEY_LIBRARY_MODE, mode.name).apply()
    }
    fun libraryFolders(): List<String> =
        prefs.getString(KEY_LIBRARY_FOLDERS, "")?.split("\n")
            ?.filter { it.isNotBlank() } ?: emptyList()
    fun setLibraryFolders(uris: List<String>) {
        prefs.edit().putString(KEY_LIBRARY_FOLDERS, uris.joinToString("\n")).apply()
    }
    fun eqUserPresetsJson(): String = prefs.getString(KEY_EQ_USER_PRESETS, "") ?: ""
    fun setEqUserPresetsJson(json: String) {
        prefs.edit().putString(KEY_EQ_USER_PRESETS, json).apply()
    }
    fun playlistsJson(): String = prefs.getString(KEY_PLAYLISTS, "") ?: ""
    fun setPlaylistsJson(json: String) {
        prefs.edit().putString(KEY_PLAYLISTS, json).apply()
    }

    /** Companion character choice; AUTO rotates through all faces. */
    fun companionChoice(): CompanionChoice = runCatching {
        CompanionChoice.valueOf(
            prefs.getString(KEY_COMPANION, CompanionChoice.AUTO.name)
                ?: CompanionChoice.AUTO.name
        )
    }.getOrDefault(CompanionChoice.AUTO)
    fun setCompanionChoice(choice: CompanionChoice) {
        prefs.edit().putString(KEY_COMPANION, choice.name).apply()
    }

    /** Waifu Theme UI: whole app rethemes to the selected companion. */
    /**
     * JioSaavn last-resort fallback (0.5.74): when every
     * YouTube Music client fails, play the same song from
     * JioSaavn instead of skipping. Default on.
     */
    fun jioSaavnFallbackEnabled(): Boolean =
        prefs.getBoolean(KEY_JIOSAAVN_FALLBACK, true)
    fun setJioSaavnFallbackEnabled(v: Boolean) {
        prefs.edit().putBoolean(KEY_JIOSAAVN_FALLBACK, v).apply()
    }

    /**
     * Return YouTube Dislike counts (0.5.93): YouTube does
     * not publish a dislike count (and its Music /next answer
     * carries no like count either), so when the YouTube
     * answers have no count, Hibiki may ask the Return
     * YouTube Dislike API (only the videoId is sent) and
     * show its like/dislike counts beside the thumbs.
     * Default on; turning it off means counts come from
     * YouTube answers only.
     */
    fun returnYouTubeDislikeEnabled(): Boolean =
        prefs.getBoolean(KEY_RETURN_YOUTUBE_DISLIKE, true)
    fun setReturnYouTubeDislikeEnabled(v: Boolean) {
        prefs.edit()
            .putBoolean(KEY_RETURN_YOUTUBE_DISLIKE, v).apply()
    }

    /**
     * Design identity (0.5.81). Installs from before identities
     * existed have no stored value: derive it from the Waifu
     * Theme flag so nobody's look changes on update (waifu on
     * stays Waifu, waifu off stays Hibiki Main).
     *
     * Migration (0.5.87): the previous third identity was removed
     * and replaced by Blazify. A stored value naming that removed
     * identity - from an older install or from restoring an older
     * backup - maps to [DesignIdentity.BLAZIFY] and is rewritten
     * in place, so the user lands in the successor identity
     * instead of crashing or silently falling back. Any other
     * unknown value still falls back to Hibiki Main.
     */
    fun designIdentity(): DesignIdentity {
        val stored = prefs.getString(KEY_DESIGN_IDENTITY, null)
        if (stored != null) {
            // Legacy stored name of the removed third identity
            // (0.5.81-0.5.86). Kept only for this migration.
            if (stored == "ARCHIVE") {
                setDesignIdentity(DesignIdentity.BLAZIFY)
                return DesignIdentity.BLAZIFY
            }
            return runCatching { DesignIdentity.valueOf(stored) }
                .getOrDefault(DesignIdentity.MAIN)
        }
        return if (waifuThemeEnabled()) DesignIdentity.WAIFU
        else DesignIdentity.MAIN
    }
    fun setDesignIdentity(identity: DesignIdentity) {
        prefs.edit().putString(KEY_DESIGN_IDENTITY, identity.name).apply()
    }

    fun waifuThemeEnabled(): Boolean = prefs.getBoolean(KEY_WAIFU_THEME, false)
    fun setWaifuThemeEnabled(v: Boolean) {
        prefs.edit().putBoolean(KEY_WAIFU_THEME, v).apply()
    }
    /** Faint character background opacity in waifu mode, 0f..0.4f. */
    fun waifuBackgroundOpacity(): Float =
        prefs.getFloat(KEY_WAIFU_BG_OPACITY, 0.16f).coerceIn(0f, 0.4f)
    fun setWaifuBackgroundOpacity(v: Float) {
        prefs.edit().putFloat(KEY_WAIFU_BG_OPACITY, v.coerceIn(0f, 0.4f)).apply()
    }

    /** Accepted Terms & Conditions version; 0 = never accepted. */
    fun acceptedTermsVersion(): Int = prefs.getInt(KEY_TERMS_VERSION, 0)
    fun setAcceptedTermsVersion(version: Int) {
        prefs.edit().putInt(KEY_TERMS_VERSION, version).apply()
    }

    /**
     * First-install music-source choice done. Existing users (terms
     * already accepted before this existed) count as done, so the
     * onboarding never appears on an update.
     */
    fun onboardingDone(): Boolean =
        if (prefs.contains(KEY_ONBOARDING_DONE)) {
            prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        } else {
            acceptedTermsVersion() > 0
        }
    fun setOnboardingDone(done: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, done).apply()
    }

    /** User skipped audio permission; do not trap them on it. */
    fun permissionSkipped(): Boolean =
        prefs.getBoolean(KEY_PERMISSION_SKIPPED, false)
    fun setPermissionSkipped(skipped: Boolean) {
        prefs.edit().putBoolean(KEY_PERMISSION_SKIPPED, skipped).apply()
    }

    /** Library sort order; stays until the user changes it. */
    fun librarySortOrder(): LibrarySortOrder = runCatching {
        LibrarySortOrder.valueOf(
            prefs.getString(KEY_LIBRARY_SORT, LibrarySortOrder.NAME_ASC.name)
                ?: LibrarySortOrder.NAME_ASC.name
        )
    }.getOrDefault(LibrarySortOrder.NAME_ASC)
    fun setLibrarySortOrder(order: LibrarySortOrder) {
        prefs.edit().putString(KEY_LIBRARY_SORT, order.name).apply()
    }

    /** Folder (folderKey) the library is filtered to, if any. */
    fun selectedFolderKey(): String? =
        prefs.getString(KEY_SELECTED_FOLDER, null)?.takeIf { it.isNotBlank() }
    fun setSelectedFolderKey(key: String?) {
        prefs.edit().putString(KEY_SELECTED_FOLDER, key ?: "").apply()
    }

    /**
     * Sleep timer, owned by PlaybackService and persisted here so it
     * survives the UI (and the process) going away. The UI only writes
     * these keys; the service polls and acts on them.
     * [sleepEndsAtMs] is an epoch-ms deadline, 0 = no timed timer.
     * [sleepAtEndOfSong] arms pause-at-end for [sleepEndSongId]
     * (-1 = unknown / not armed). The two modes are exclusive.
     */
    fun sleepEndsAtMs(): Long = prefs.getLong(KEY_SLEEP_ENDS_AT, 0L)
    fun setSleepEndsAtMs(endsAtMs: Long) {
        prefs.edit().putLong(KEY_SLEEP_ENDS_AT, endsAtMs).apply()
    }
    fun sleepAtEndOfSong(): Boolean = prefs.getBoolean(KEY_SLEEP_END_OF_SONG, false)
    fun setSleepAtEndOfSong(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SLEEP_END_OF_SONG, enabled).apply()
    }
    fun sleepEndSongId(): Long = prefs.getLong(KEY_SLEEP_END_SONG_ID, -1L)
    fun setSleepEndSongId(songId: Long) {
        prefs.edit().putLong(KEY_SLEEP_END_SONG_ID, songId).apply()
    }
    /** Clear every sleep timer mode in one edit. */
    fun clearSleepTimer() {
        prefs.edit()
            .putLong(KEY_SLEEP_ENDS_AT, 0L)
            .putBoolean(KEY_SLEEP_END_OF_SONG, false)
            .putLong(KEY_SLEEP_END_SONG_ID, -1L)
            .apply()
    }

    /**
     * Persisted playback queue, owned by PlaybackService (it sees
     * every queue change, whoever made it) and read back by the
     * widgets when no live session queue exists, e.g. after process
     * death. Split in two so the cheap part stays cheap: the item
     * list is one JSON string rewritten only when the queue itself
     * changes, while index / position / shuffle / repeat are plain
     * primitives rewritten on pause, seek, track change and a slow
     * tick while playing. apply() keeps every write off the caller's
     * critical path; the worst case after a hard kill is losing the
     * last few seconds of position, never a corrupt queue.
     */
    fun savePersistedQueueItems(items: List<PersistedQueueItem>) {
        if (items.isEmpty()) {
            clearPersistedQueue()
            return
        }
        val array = JSONArray()
        for (item in items) {
            val obj = JSONObject()
            obj.put("id", item.mediaId)
            obj.put("uri", item.uri)
            obj.put("title", item.title)
            obj.put("artist", item.artist)
            obj.put("album", item.album)
            obj.put("dur", item.durationMs)
            if (item.artworkUri != null) obj.put("art", item.artworkUri)
            array.put(obj)
        }
        val root = JSONObject()
        root.put("v", 1)
        root.put("items", array)
        prefs.edit().putString(KEY_QUEUE_ITEMS_JSON, root.toString()).apply()
    }

    /**
     * Save where playback left off. [currentIndex] must index into
     * the items last given to [savePersistedQueueItems] (the service
     * adjusts it when it windows a very large queue for storage).
     */
    fun savePersistedQueueState(
        currentIndex: Int,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: Int,
        currentIsFavorite: Boolean
    ) {
        prefs.edit()
            .putInt(KEY_QUEUE_INDEX, currentIndex)
            .putLong(KEY_QUEUE_POSITION_MS, positionMs.coerceAtLeast(0L))
            .putBoolean(KEY_QUEUE_SHUFFLE, shuffleEnabled)
            .putInt(KEY_QUEUE_REPEAT, repeatMode)
            .putBoolean(KEY_QUEUE_CURRENT_FAVORITE, currentIsFavorite)
            .apply()
    }

    /** The persisted queue, or null if none / unreadable / empty. */
    fun loadPersistedQueue(): PersistedQueue? {
        val json = prefs.getString(KEY_QUEUE_ITEMS_JSON, null)
            ?.takeIf { it.isNotBlank() } ?: return null
        val items = try {
            val array = JSONObject(json).optJSONArray("items")
                ?: return null
            (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                val uri = obj.optString("uri")
                if (uri.isBlank()) return@mapNotNull null
                PersistedQueueItem(
                    mediaId = obj.optString("id"),
                    uri = uri,
                    title = obj.optString("title")
                        .ifBlank { "Unknown title" },
                    artist = obj.optString("artist"),
                    album = obj.optString("album"),
                    durationMs = obj.optLong("dur", 0L).coerceAtLeast(0L),
                    artworkUri = obj.optString("art")
                        .takeIf { it.isNotBlank() }
                )
            }
        } catch (e: Exception) {
            // Corrupt / older-format JSON: no queue to restore.
            return null
        }
        if (items.isEmpty()) return null
        return PersistedQueue(
            items = items,
            currentIndex = prefs.getInt(KEY_QUEUE_INDEX, 0)
                .coerceIn(0, items.lastIndex),
            positionMs = prefs.getLong(KEY_QUEUE_POSITION_MS, 0L)
                .coerceAtLeast(0L),
            shuffleEnabled = prefs.getBoolean(KEY_QUEUE_SHUFFLE, false),
            // Player.REPEAT_MODE_OFF / _ALL / _ONE are 0 / 1 / 2.
            repeatMode = prefs.getInt(KEY_QUEUE_REPEAT, 0)
                .takeIf { it in 0..2 } ?: 0,
            currentIsFavorite =
                prefs.getBoolean(KEY_QUEUE_CURRENT_FAVORITE, false)
        )
    }

    /** Forget the persisted queue (queue cleared while service alive). */
    fun clearPersistedQueue() {
        prefs.edit()
            .remove(KEY_QUEUE_ITEMS_JSON)
            .remove(KEY_QUEUE_INDEX)
            .remove(KEY_QUEUE_POSITION_MS)
            .remove(KEY_QUEUE_SHUFFLE)
            .remove(KEY_QUEUE_REPEAT)
            .remove(KEY_QUEUE_CURRENT_FAVORITE)
            .apply()
    }

    fun effectValue(key: String, default: Float): Float = prefs.getFloat(key, default)

    fun setEffectValue(key: String, value: Float) {
        prefs.edit().putFloat(key, value).apply()
    }

    companion object {
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_RECENTS = "recents"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_EQ_CUSTOM = "eq_custom"
        const val KEY_BASS = "fx_bass"
        const val KEY_VIRTUALIZER = "fx_virtualizer"
        const val KEY_LOUDNESS = "fx_loudness"
        const val KEY_PREAMP = "fx_preamp_db"
        private const val KEY_LOCK_VISUALIZER = "lock_visualizer"
        private const val KEY_VIS_STYLE = "vis_style"
        private const val KEY_VIS_COLOR_MODE = "vis_color_mode"
        private const val KEY_VIS_COLOR = "vis_static_color"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_LIQUID_GLASS = "liquid_glass"
        private const val KEY_MATERIAL_YOU = "material_you"
        private const val KEY_VIS_ENABLED = "vis_enabled"
        private const val KEY_VIS_SIZE = "vis_size"
        private const val KEY_VIS_SPEED = "vis_speed"
        private const val KEY_VIS_ANYWHERE = "vis_anywhere"
        private const val KEY_VIS_OPACITY = "vis_opacity"
        private const val KEY_VIS_THICKNESS = "vis_thickness"
        private const val KEY_AUTOPLAY = "autoplay_related"
        private const val KEY_OVERLAY_Y = "overlay_y_fraction"
        private const val KEY_LIBRARY_MODE = "library_mode"
        private const val KEY_LIBRARY_FOLDERS = "library_folders"
        private const val KEY_PLAYLISTS = "playlists_json"
        private const val KEY_EQ_USER_PRESETS = "eq_user_presets"
        private const val KEY_TERMS_VERSION = "terms_version_accepted"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_PERMISSION_SKIPPED = "permission_skipped"
        private const val KEY_LIBRARY_SORT = "library_sort_order"
        private const val KEY_SELECTED_FOLDER = "selected_folder_key"
        private const val KEY_COMPANION = "companion_choice"
        private const val KEY_DESIGN_IDENTITY = "design_identity"
        private const val KEY_WAIFU_THEME = "waifu_theme_enabled"
        private const val KEY_JIOSAAVN_FALLBACK = "jiosaavn_fallback"
        private const val KEY_RETURN_YOUTUBE_DISLIKE =
            "return_youtube_dislike_counts"
        private const val KEY_WAIFU_BG_OPACITY = "waifu_bg_opacity"
        private const val KEY_SLEEP_ENDS_AT = "sleep_ends_at_ms"
        private const val KEY_SLEEP_END_OF_SONG = "sleep_at_end_of_song"
        private const val KEY_SLEEP_END_SONG_ID = "sleep_end_song_id"
        private const val KEY_QUEUE_ITEMS_JSON = "queue_items_json"
        private const val KEY_QUEUE_INDEX = "queue_current_index"
        private const val KEY_QUEUE_POSITION_MS = "queue_position_ms"
        private const val KEY_QUEUE_SHUFFLE = "queue_shuffle"
        private const val KEY_QUEUE_REPEAT = "queue_repeat_mode"
        private const val KEY_QUEUE_CURRENT_FAVORITE =
            "queue_current_is_favorite"
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
