// Hibiki — GPL-3.0. Audio downloads for Online tracks.
//
// Download pattern follows Metrolist's AudioCacheManager
// (GPL-3.0, https://github.com/MetrolistGroup/Metrolist):
// the resolved audio stream is saved as-is (no transcoding) under
// the app's private filesDir/downloads, tracked in a small store
// with a download-vs-cache distinction. Hibiki's version is
// deliberately smaller: no Room database, no cache budget, no
// shared-export — downloads are listed from a JSON file in
// app-private SharedPreferences, exactly like Hibiki's own
// playlists (LibraryPlaylists.kt: "no database needed").
//
// Downloaded files are ordinary audio files, so the Library's
// Downloads corner can play them with the same PlayerController
// as local songs (Song.uri = file Uri).
package com.dparadox.hibiki.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections

data class DownloadedTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    /** File name inside filesDir/downloads. */
    val fileName: String,
    val sizeBytes: Long,
    val downloadedAtMs: Long,
    /** YTM thumbnail URL, so a downloaded online song still shows its real art in SHOW mode. */
    val thumbnailUrl: String? = null,
    /** MediaStore entry in Download/Hibiki; null = app-private file. */
    val publicUri: String? = null
) {
    fun toSong(context: Context): Song {
        val file = File(File(context.filesDir, "downloads"), fileName)
        return Song(
            // Same id as the Online copy of this videoId
            // (OnlineId.idFor), so a favourite / recent / queue
            // entry follows the track from stream to file.
            id = OnlineId.idFor(videoId),
            title = title,
            artist = artist,
            album = album,
            albumId = 0L,
            durationMs = durationMs,
            uri = publicUri?.let { Uri.parse(it) } ?: Uri.fromFile(file),
            source = "Downloads",
            storage = "Internal",
            thumbnailUrl = thumbnailUrl
        )
    }
}

/** App-private download store + downloader. */
object DownloadsStore {
    private const val PREFS = "hibiki_downloads"
    private const val KEY_LIST = "downloads_json"
    private const val KEY_IGNORED_URIS = "ignored_public_uris"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var rescanned = false
    private const val CHUNK_BYTES = 1024L * 1024L

    private val _downloads = MutableStateFlow<List<DownloadedTrack>>(emptyList())
    val downloads: StateFlow<List<DownloadedTrack>> = _downloads.asStateFlow()

    /** VideoIds the user cancelled mid-download (checked per chunk). */
    private val cancelled = Collections.synchronizedSet(HashSet<String>())

    /** Per-download progress: videoId -> (downloadedBytes, totalBytes). */
    private val _progress = MutableStateFlow<Map<String, Pair<Long, Long>>>(emptyMap())
    val progress: StateFlow<Map<String, Pair<Long, Long>>> = _progress.asStateFlow()

    /** videoId -> title, for the in-app progress bar. */
    val titles = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun init(context: Context) {
        _downloads.value = readAll(context)
        // MediaStore query off the main thread, once per process.
        if (!rescanned) {
            rescanned = true
            val appContext = context.applicationContext
            scope.launch { rescanPublicDownloads(appContext) }
        }
    }

    /**
     * Re-add Download/Hibiki files after a reinstall (0.5.62):
     * the public copies survive uninstall, but the prefs list
     * does not. Query MediaStore for the folder and adopt any
     * file not already listed (matched by public URI and by
     * artist-title). Public names are "Artist - Title.ext", so
     * adopted entries carry a synthetic local id; they play
     * from the public URI like normal downloads.
     */
    private fun rescanPublicDownloads(context: Context) {
        if (android.os.Build.VERSION.SDK_INT <
            android.os.Build.VERSION_CODES.Q
        ) return
        runCatching {
            val resolver = context.contentResolver
            val collection =
                android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val projection = arrayOf(
                android.provider.MediaStore.Downloads._ID,
                android.provider.MediaStore.Downloads.DISPLAY_NAME,
                android.provider.MediaStore.Downloads.SIZE,
                android.provider.MediaStore.Downloads.DATE_ADDED
            )
            val ignoredUris = context
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet(KEY_IGNORED_URIS, emptySet()) ?: emptySet()
            val knownUris = _downloads.value.mapNotNull { it.publicUri }.toSet()
            val knownNames = _downloads.value
                .map { "${it.artist} - ${it.title}".lowercase() }.toSet()
            val adopted = ArrayList<DownloadedTrack>()
            resolver.query(
                collection, projection,
                "${android.provider.MediaStore.Downloads.RELATIVE_PATH} IN (?, ?)",
                arrayOf("Download/Hibiki/", "Download/Hibiki"), null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(
                    android.provider.MediaStore.Downloads._ID
                )
                val nameCol = cursor.getColumnIndexOrThrow(
                    android.provider.MediaStore.Downloads.DISPLAY_NAME
                )
                val sizeCol = cursor.getColumnIndexOrThrow(
                    android.provider.MediaStore.Downloads.SIZE
                )
                val dateCol = cursor.getColumnIndexOrThrow(
                    android.provider.MediaStore.Downloads.DATE_ADDED
                )
                while (cursor.moveToNext()) {
                    val uri = android.content.ContentUris
                        .withAppendedId(collection, cursor.getLong(idCol))
                    if (uri.toString() in knownUris) continue
                    if (uri.toString() in ignoredUris) continue
                    val display = cursor.getString(nameCol) ?: continue
                    val base = display.substringBeforeLast('.')
                    if (base.lowercase() in knownNames) continue
                    if (adopted.any {
                            "${it.artist} - ${it.title}".lowercase() ==
                                base.lowercase()
                        }
                    ) continue
                    val ext = display.substringAfterLast('.', "")
                        .lowercase()
                    if (ext !in setOf("m4a", "opus", "webm", "mp3")) continue
                    val artist = base.substringBefore(" - ", "")
                    val title = base.substringAfter(" - ", base)
                    adopted.add(
                        DownloadedTrack(
                            videoId = "local-" +
                                uri.toString().hashCode().toUInt().toString(16),
                            title = title.ifBlank { base },
                            artist = artist,
                            album = "",
                            durationMs = 0L,
                            fileName = display,
                            sizeBytes = cursor.getLong(sizeCol),
                            downloadedAtMs = cursor.getLong(dateCol) * 1000L,
                            thumbnailUrl = null,
                            publicUri = uri.toString()
                        )
                    )
                }
            }
            if (adopted.isNotEmpty()) {
                // Re-check against the live list: a download may
                // have completed while the scan was running.
                val current = _downloads.value
                val fresh = adopted.filter { candidate ->
                    current.none {
                        it.publicUri == candidate.publicUri ||
                            "${it.artist} - ${it.title}".lowercase() ==
                            "${candidate.artist} - ${candidate.title}".lowercase()
                    }
                }
                if (fresh.isNotEmpty()) {
                    persist(
                        context,
                        (current + fresh)
                            .sortedByDescending { it.downloadedAtMs }
                    )
                }
            }
        }
    }

    /** Cancel a running download. The partial file is kept for a later retry. */
    fun cancel(videoId: String) {
        cancelled.add(videoId)
    }

    fun progressOf(videoId: String): Pair<Long, Long>? = _progress.value[videoId]

    fun isDownloaded(videoId: String): Boolean =
        _downloads.value.any { it.videoId == videoId }

    fun find(videoId: String): DownloadedTrack? =
        _downloads.value.firstOrNull { it.videoId == videoId }

    private fun downloadsDir(context: Context): File =
        File(context.filesDir, "downloads").apply { mkdirs() }

    private fun fileNameFor(videoId: String, mimeType: String): String {
        val ext = when {
            mimeType.contains("opus") -> "opus"
            mimeType.contains("mp4") -> "m4a"
            mimeType.contains("webm") -> "webm"
            else -> "m4a"
        }
        val safeId = videoId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        return "$safeId.$ext"
    }

    private fun readAll(context: Context): List<DownloadedTrack> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LIST, "[]") ?: "[]"
        val out = ArrayList<DownloadedTrack>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val file = File(downloadsDir(context), obj.optString("fileName", ""))
                val publicUri = obj.optString("publicUri", "").takeIf { it.isNotBlank() }
                // Drop entries whose file is gone (deleted from the
                // Download folder, user cleared data, etc.).
                val size = if (publicUri != null) {
                    runCatching {
                        context.contentResolver
                            .openFileDescriptor(Uri.parse(publicUri), "r")
                            ?.use { it.statSize }
                    }.getOrNull() ?: continue
                } else {
                    if (!file.exists()) continue
                    file.length()
                }
                out.add(
                    DownloadedTrack(
                        videoId = obj.optString("videoId", ""),
                        title = obj.optString("title", ""),
                        artist = obj.optString("artist", ""),
                        album = obj.optString("album", ""),
                        durationMs = obj.optLong("durationMs", 0L),
                        fileName = obj.optString("fileName", ""),
                        sizeBytes = size,
                        downloadedAtMs = obj.optLong("downloadedAtMs", 0L),
                        thumbnailUrl = obj.optString("thumbnailUrl", "")
                            .takeIf { it.isNotBlank() },
                        publicUri = publicUri
                    )
                )
            }
        } catch (e: Exception) {
            // Corrupt JSON: start empty rather than crash the Library.
        }
        return out.sortedByDescending { it.downloadedAtMs }
    }

    @Synchronized
    private fun persist(context: Context, list: List<DownloadedTrack>) {
        val array = JSONArray()
        for (track in list) {
            array.put(
                JSONObject()
                    .put("videoId", track.videoId)
                    .put("title", track.title)
                    .put("artist", track.artist)
                    .put("album", track.album)
                    .put("durationMs", track.durationMs)
                    .put("fileName", track.fileName)
                    .put("downloadedAtMs", track.downloadedAtMs)
                    .put("thumbnailUrl", track.thumbnailUrl ?: "")
                    .put("publicUri", track.publicUri ?: "")
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LIST, array.toString()).apply()
        _downloads.value = list
    }

    /**
     * Download an Online track's audio stream to filesDir/downloads.
     * Resumes a partial ".part" file with a Range request when the
     * server allows it. Returns the stored entry. Throws
     * [DownloadCancelledException] when the user cancels and
     * [DownloadFailedException] (with a human-readable reason) on
     * any failure; the partial file is kept for a later retry.
     * Coroutine cancellation is never swallowed: it rethrows.
     */
    class DownloadCancelledException : Exception("Download cancelled")

    suspend fun download(
        context: Context,
        track: OnlineTrack,
        resolved: OnlineStream,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): DownloadedTrack? = withContext(Dispatchers.IO) {
        if (isDownloaded(track.videoId)) return@withContext find(track.videoId)
        // Save as M4A when YouTube offers it; playback keeps Opus.
        val stream = resolved.m4a ?: resolved
        cancelled.remove(track.videoId)
        val dir = downloadsDir(context)
        val fileName = fileNameFor(track.videoId, stream.mimeType)
        val partFile = File(dir, "$fileName.part")
        val finalFile = File(dir, fileName)
        try {
            var downloaded = 0L
            var total = -1L
            var lastPercent = -1
            notifyProgress(context, track, 0)
            val report = { done: Long, size: Long ->
                if (track.videoId in cancelled) throw DownloadCancelledException()
                downloaded = done
                total = size
                onProgress(done, size)
                _progress.value = _progress.value + (track.videoId to (done to size))
                val percent = if (size > 0L) (done * 100 / size).toInt() else 0
                // Android drops very frequent updates.
                if (percent >= lastPercent + 5) {
                    lastPercent = percent
                    notifyProgress(context, track, percent)
                }
            }
            try {
                RangedFetch.fetch(stream.url, partFile, report)
            } catch (e: Exception) {
                if (!RangedFetch.isForbidden(e)) throw e
                // Refused link: drop it and ask another client once.
                InnertubeClient.reportPlaybackFailure(track.videoId)
                val fresh = InnertubeClient.streamUrlDetailed(
                    track.videoId, OnlineAuthStore.state.value
                ).stream ?: throw e
                val next = fresh.m4a ?: fresh
                if (next.mimeType != stream.mimeType) {
                    throw DownloadFailedException("YouTube refused the download (403)")
                }
                partFile.delete()
                RangedFetch.fetch(next.url, partFile, report)
            }
            if (track.videoId in cancelled) throw DownloadCancelledException()
            if (total > 0L && downloaded < total) {
                // Short read with no exception: the file would be
                // truncated. Keep the .part for retry, say so.
                throw DownloadFailedException(
                    "Download stopped early ($downloaded of $total bytes)"
                )
            }
            // renameTo fails silently (returns false) across
            // filesystems and on some devices; fall back to a copy
            // instead of dropping a finished download with no word.
            if (!partFile.renameTo(finalFile)) {
                try {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                } catch (e: Exception) {
                    throw DownloadFailedException(
                        "Couldn't move the finished file into place"
                    )
                }
            }
            val entry = DownloadedTrack(
                videoId = track.videoId,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                fileName = fileName,
                sizeBytes = finalFile.length(),
                downloadedAtMs = System.currentTimeMillis(),
                thumbnailUrl = track.thumbnailUrl
            )
            // One copy only: once the public file is written, the
            // private one is removed.
            val exported = exportToDownloads(context, entry, finalFile, stream.mimeType)
            if (exported != null) finalFile.delete()
            val saved = entry.copy(publicUri = exported?.toString())
            val updated = (readAll(context) + saved)
                .distinctBy { it.videoId }
                .sortedByDescending { it.downloadedAtMs }
            persist(context, updated)
            _progress.value = _progress.value - track.videoId
            AppLog.success("Download", "Downloaded ${track.title}")
            saved
        } catch (e: DownloadCancelledException) {
            cancelled.remove(track.videoId)
            _progress.value = _progress.value - track.videoId
            throw e
        } catch (e: DownloadFailedException) {
            _progress.value = _progress.value - track.videoId
            AppLog.error("Download", "Failed ${track.title}: ${e.message}")
            throw e
        } catch (e: CancellationException) {
            // Never swallow coroutine cancellation (a generic
            // catch (e: Exception) would turn a cancelled
            // download into a "failed" one and break the scope).
            _progress.value = _progress.value - track.videoId
            throw e
        } catch (e: Exception) {
            _progress.value = _progress.value - track.videoId
            throw DownloadFailedException(e.message ?: "Download failed")
        } finally {
            // Finished, failed or cancelled: drop the progress entry,
            // then say so if the file was saved.
            val manager = context.getSystemService(android.app.NotificationManager::class.java)
            manager?.cancel(track.videoId.hashCode())
            if (isDownloaded(track.videoId)) notifyProgress(context, track, 100)
        }
    }

    /**
     * Write a finished download to Download/Hibiki (Android 10+).
     * Returns null on failure; the private file is then kept.
     */
    private fun exportToDownloads(
        context: Context,
        entry: DownloadedTrack,
        source: File,
        mimeType: String
    ): Uri? {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        val extension = source.extension.ifBlank { "m4a" }
        val name = "${entry.artist} - ${entry.title}"
            .replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_")
            .take(80) + ".$extension"
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name)
            put(android.provider.MediaStore.Downloads.MIME_TYPE, mimeType.substringBefore(';'))
            put(android.provider.MediaStore.Downloads.RELATIVE_PATH, "Download/Hibiki")
        }
        var target: Uri? = null
        try {
            target = resolver.insert(
                android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
            ) ?: return null
            resolver.openOutputStream(target)?.use { out ->
                source.inputStream().use { it.copyTo(out) }
            } ?: throw java.io.IOException("No output stream")
            return target
        } catch (e: Exception) {
            android.util.Log.w("HibikiDownloads", "Export to Download/Hibiki failed", e)
            target?.let { resolver.delete(it, null, null) }
            return null
        }
    }

    private fun notifyProgress(context: Context, track: OnlineTrack, percent: Int) {
        titles[track.videoId] = track.title
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
            ?: return
        val done = percent >= 100
        try {
            manager.createNotificationChannel(
                android.app.NotificationChannel(
                    "hibiki_downloads", "Downloads",
                    android.app.NotificationManager.IMPORTANCE_LOW
                )
            )
            manager.notify(
                track.videoId.hashCode(),
                androidx.core.app.NotificationCompat.Builder(context, "hibiki_downloads")
                    .setSmallIcon(
                        if (done) android.R.drawable.stat_sys_download_done
                        else android.R.drawable.stat_sys_download
                    )
                    .setContentTitle(track.title)
                    .setContentText(if (done) "Download complete" else "Downloading $percent%")
                    .setProgress(if (done) 0 else 100, if (done) 0 else percent, false)
                    .setOngoing(!done)
                    .setOnlyAlertOnce(true)
                    .build()
            )
        } catch (e: SecurityException) {
            // Notifications not allowed: the download still runs.
        }
    }

    /** A download failure with a human-readable reason (surfaced to the user). */
    class DownloadFailedException(message: String) : Exception(message)


    /** Delete a download (file + entry). */
    fun remove(context: Context, videoId: String) {
        val entry = find(videoId) ?: return
        File(downloadsDir(context), entry.fileName).delete()
        entry.publicUri?.let { publicUri ->
            // Fails after a reinstall (no longer the owner): keep
            // going, but remember the URI so the rescan cannot
            // resurrect an entry the user just deleted.
            val deleted = runCatching {
                context.contentResolver.delete(Uri.parse(publicUri), null, null)
            }.getOrDefault(0)
            if (deleted == 0) {
                val prefs = context.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE
                )
                val ignored = (prefs.getStringSet(
                    KEY_IGNORED_URIS, emptySet()
                ) ?: emptySet()) + publicUri
                prefs.edit().putStringSet(KEY_IGNORED_URIS, ignored).apply()
            }
        }
        File(downloadsDir(context), entry.fileName + ".part").delete()
        persist(context, _downloads.value.filter { it.videoId != videoId })
    }
}
