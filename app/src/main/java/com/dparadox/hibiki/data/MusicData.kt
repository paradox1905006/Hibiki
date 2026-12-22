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
    val folderPath: String = ""
) {
    /** Stable key grouping songs by containing folder + storage. */
    val folderKey: String
        get() = storage + "|" + folderPath.ifBlank { folderName }

    companion object {
        const val SOURCE_INTERNAL = "Internal"
        const val SOURCE_SD = "SD card"
    }

    val albumArtUri: Uri
        get() = ContentUris.withAppendedId(
            Uri.parse("content://media/external/audio/albumart"), albumId
        )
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
    suspend fun loadSongs(
        context: Context,
        settings: LibrarySettings = LibrarySettings()
    ): List<Song> = withContext(Dispatchers.IO) {
        val songs = mutableListOf<Song>()
        when (settings.mode) {
            LibraryMode.ALL -> {
                songs += loadMediaStoreSongs(context, volumeFilter = null)
                songs += loadFolderSongs(context, settings.folderUris)
            }
            LibraryMode.INTERNAL ->
                songs += loadMediaStoreSongs(context, Song.SOURCE_INTERNAL)
            LibraryMode.SD_CARD ->
                songs += loadMediaStoreSongs(context, Song.SOURCE_SD)
            LibraryMode.FOLDERS ->
                songs += loadFolderSongs(context, settings.folderUris)
        }
        // De-duplicate (a folder may overlap MediaStore) and sort.
        songs.distinctBy { it.uri.toString() }
            .sortedBy { it.title.lowercase() }
    }

    private fun loadMediaStoreSongs(
        context: Context,
        volumeFilter: String?
    ): List<Song> {
        val songs = mutableListOf<Song>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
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
            context.contentResolver.query(
                collection, projection.toTypedArray(), selection, null, sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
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
                            folderPath = folderPath
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            // Permission not granted yet; caller shows the permission screen.
        }
        return songs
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
    private fun loadFolderSongs(context: Context, folderUris: List<String>): List<Song> {
        val songs = mutableListOf<Song>()
        for (uriString in folderUris) {
            if (songs.size >= MAX_FOLDER_SONGS) break
            try {
                val tree = DocumentFile.fromTreeUri(context, Uri.parse(uriString))
                    ?: continue
                val folderName = tree.name?.takeIf { it.isNotBlank() } ?: "Folder"
                collectFolderSongs(
                    context, tree, folderName,
                    storage = classifyTreeUri(uriString),
                    relativePath = folderName,
                    depth = 0, out = songs
                )
            } catch (e: Exception) {
                // Permission revoked / folder removed: skip it quietly.
            }
        }
        return songs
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
        return if (decoded.contains("primary:")) {
            Song.SOURCE_INTERNAL
        } else {
            Song.SOURCE_SD
        }
    }

    private fun collectFolderSongs(
        context: Context,
        dir: DocumentFile,
        sourceName: String,
        storage: String,
        relativePath: String,
        depth: Int,
        out: MutableList<Song>
    ) {
        if (depth > MAX_FOLDER_DEPTH || out.size >= MAX_FOLDER_SONGS) return
        val children = try {
            dir.listFiles()
        } catch (e: Exception) {
            return
        }
        for (child in children) {
            if (out.size >= MAX_FOLDER_SONGS) return
            try {
                when {
                    child.isDirectory -> {
                        val childName = child.name?.takeIf { it.isNotBlank() }
                            ?: "Folder"
                        collectFolderSongs(
                            context, child, sourceName, storage,
                            relativePath = "$relativePath/$childName",
                            depth = depth + 1, out = out
                        )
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
            folderPath = folderPath
        )
    }
}

/** Small SharedPreferences store: favorites, recents, EQ preset. */
class HibikiPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("hibiki_prefs", Context.MODE_PRIVATE)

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

    fun visualizerEnabled(): Boolean = prefs.getBoolean(KEY_VIS_ENABLED, true)
    fun setVisualizerEnabled(v: Boolean) { prefs.edit().putBoolean(KEY_VIS_ENABLED, v).apply() }
    fun visualizerSize(): Float = prefs.getFloat(KEY_VIS_SIZE, 1f)
    fun setVisualizerSize(v: Float) { prefs.edit().putFloat(KEY_VIS_SIZE, v).apply() }
    fun visualizerSpeed(): Float = prefs.getFloat(KEY_VIS_SPEED, 1f)
    fun setVisualizerSpeed(v: Float) { prefs.edit().putFloat(KEY_VIS_SPEED, v).apply() }
    fun visualizerAnywhere(): Boolean = prefs.getBoolean(KEY_VIS_ANYWHERE, false)
    fun setVisualizerAnywhere(v: Boolean) { prefs.edit().putBoolean(KEY_VIS_ANYWHERE, v).apply() }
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
        private const val KEY_VIS_ENABLED = "vis_enabled"
        private const val KEY_VIS_SIZE = "vis_size"
        private const val KEY_VIS_SPEED = "vis_speed"
        private const val KEY_VIS_ANYWHERE = "vis_anywhere"
        private const val KEY_OVERLAY_Y = "overlay_y_fraction"
        private const val KEY_LIBRARY_MODE = "library_mode"
        private const val KEY_LIBRARY_FOLDERS = "library_folders"
        private const val KEY_PLAYLISTS = "playlists_json"
        private const val KEY_EQ_USER_PRESETS = "eq_user_presets"
        private const val KEY_TERMS_VERSION = "terms_version_accepted"
        private const val KEY_COMPANION = "companion_choice"
        private const val KEY_WAIFU_THEME = "waifu_theme_enabled"
        private const val KEY_WAIFU_BG_OPACITY = "waifu_bg_opacity"
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
