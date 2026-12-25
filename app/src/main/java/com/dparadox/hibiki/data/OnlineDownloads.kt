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
    private const val CHUNK_BYTES = 1024L * 1024L

    private val _downloads = MutableStateFlow<List<DownloadedTrack>>(emptyList())
    val downloads: StateFlow<List<DownloadedTrack>> = _downloads.asStateFlow()

    /** VideoIds the user cancelled mid-download (checked per chunk). */
    private val cancelled = Collections.synchronizedSet(HashSet<String>())

    /** Per-download progress: videoId -> (downloadedBytes, totalBytes). */
    private val _progress = MutableStateFlow<Map<String, Pair<Long, Long>>>(emptyMap())
    val progress: StateFlow<Map<String, Pair<Long, Long>>> = _progress.asStateFlow()

    fun init(context: Context) {
        _downloads.value = readAll(context)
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
        var connection: HttpURLConnection? = null
        try {
            // YouTube throttles one long request to about playback
            // speed, so the file is fetched in short ranges.
            var downloaded = if (partFile.exists()) partFile.length() else 0L
            var total = -1L
            var lastPercent = -1
            val buffer = ByteArray(64 * 1024)
            notifyProgress(context, track, 0)
            while (total < 0L || downloaded < total) {
                if (track.videoId in cancelled) throw DownloadCancelledException()
                connection = (URL(stream.url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                            "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
                    )
                    setRequestProperty(
                        "Range", "bytes=$downloaded-${downloaded + CHUNK_BYTES - 1}"
                    )
                }
                val code = connection.responseCode
                if (code == 416) {
                    partFile.delete()
                    throw DownloadFailedException("Partial file was stale, try again")
                }
                if (code != HttpURLConnection.HTTP_OK &&
                    code != HttpURLConnection.HTTP_PARTIAL
                ) throw DownloadFailedException("Server answered HTTP $code")
                // 200 = the range was ignored and the whole file follows.
                val whole = code == HttpURLConnection.HTTP_OK
                if (whole) downloaded = 0L
                total = if (whole) {
                    connection.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
                } else {
                    connection.getHeaderField("Content-Range")
                        ?.substringAfterLast('/')?.toLongOrNull()
                        ?: throw DownloadFailedException("Server sent no file size")
                }
                val before = downloaded
                connection.inputStream.use { input ->
                    FileOutputStream(partFile, !whole).use { output ->
                        while (true) {
                            if (track.videoId in cancelled) {
                                throw DownloadCancelledException()
                            }
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                            _progress.value =
                                _progress.value + (track.videoId to (downloaded to total))
                            val percent =
                                if (total > 0L) (downloaded * 100 / total).toInt() else 0
                            // Android drops very frequent updates.
                            if (percent >= lastPercent + 5) {
                                lastPercent = percent
                                notifyProgress(context, track, percent)
                            }
                        }
                    }
                }
                if (whole || downloaded == before) break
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
            saved
        } catch (e: DownloadCancelledException) {
            cancelled.remove(track.videoId)
            _progress.value = _progress.value - track.videoId
            throw e
        } catch (e: DownloadFailedException) {
            _progress.value = _progress.value - track.videoId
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
            connection?.disconnect()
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
        entry.publicUri?.let {
            // Fails after a reinstall (no longer the owner): keep going.
            runCatching { context.contentResolver.delete(Uri.parse(it), null, null) }
        }
        File(downloadsDir(context), entry.fileName + ".part").delete()
        persist(context, _downloads.value.filter { it.videoId != videoId })
    }
}
