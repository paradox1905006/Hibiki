package com.dparadox.hibiki.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.dparadox.hibiki.player.VideoMergeSourceFactory
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Saves a music video as one MP4 in Download/Hibiki (Android 10+). */
object VideoDownloads {
    private const val CHANNEL = "hibiki_downloads"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = HashSet<String>()
    private val _active =
        kotlinx.coroutines.flow.MutableStateFlow<Map<Int, Pair<String, Int>>>(emptyMap())
    /** id -> (title, percent), for the in-app progress bar. */
    val active: kotlinx.coroutines.flow.StateFlow<Map<Int, Pair<String, Int>>> = _active

    /** Only H.264 pictures can be written into an MP4. */
    fun canSave(quality: VideoQuality): Boolean =
        !quality.url.contains("mime=video%2Fwebm")

    fun start(context: Context, track: OnlineTrack, quality: VideoQuality) {
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Toast.makeText(app, "Video download needs Android 10 or newer", Toast.LENGTH_LONG)
                .show()
            return
        }
        if (!synchronized(running) { running.add(track.videoId) }) return
        scope.launch {
            val id = ("video" + track.videoId).hashCode()
            val picture = File(app.cacheDir, "v-${track.videoId}.tmp")
            val sound = File(app.cacheDir, "a-${track.videoId}.tmp")
            val joined = File(app.cacheDir, "m-${track.videoId}.mp4")
            val message = try {
                val auth = OnlineAuthStore.state.value
                var link = quality.url
                val merged = link.contains(VideoMergeSourceFactory.MARKER)
                val showPicture = { percent: Int ->
                    notify(app, id, track.title, "Downloading video $percent%", percent)
                }
                try {
                    fetch(link.substringBefore(VideoMergeSourceFactory.MARKER), picture, showPicture)
                } catch (e: Exception) {
                    if (!RangedFetch.isForbidden(e)) throw e
                    link = InnertubeClient.videoStreams(track.videoId, auth).qualities
                        .firstOrNull { it.height == quality.height }?.url ?: throw e
                    fetch(link.substringBefore(VideoMergeSourceFactory.MARKER), picture, showPicture)
                }
                if (merged) {
                    // AAC sound: the MP4 writer cannot take Opus.
                    suspend fun m4a() = InnertubeClient.streamUrlDetailed(track.videoId, auth)
                        .stream?.m4a?.url ?: error("No M4A sound for this song")
                    val showSound = { percent: Int ->
                        notify(app, id, track.title, "Downloading sound $percent%", percent)
                    }
                    try {
                        fetch(m4a(), sound, showSound)
                    } catch (e: Exception) {
                        if (!RangedFetch.isForbidden(e)) throw e
                        InnertubeClient.reportPlaybackFailure(track.videoId)
                        fetch(m4a(), sound, showSound)
                    }
                    mux(picture, sound, joined)
                }
                save(app, track, quality, if (merged) joined else picture)
                "Saved to Download/Hibiki"
            } catch (e: Exception) {
                "Video download failed: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                picture.delete()
                sound.delete()
                synchronized(running) { running.remove(track.videoId) }
            }
            joined.delete()
            notify(app, id, track.title, message, null)
            withContext(Dispatchers.Main) {
                Toast.makeText(app, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun fetch(url: String, into: File, onPercent: (Int) -> Unit) {
        into.delete()
        var last = -5
        RangedFetch.fetch(url, into) { done, total ->
            val percent = if (total > 0) (done * 100 / total).toInt() else 0
            if (percent >= last + 5) {
                last = percent
                onPercent(percent)
            }
        }
    }

    private fun mux(video: File, audio: File, out: File) {
        val muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val inputs = listOf(video to "video/", audio to "audio/").map { (file, prefix) ->
            val extractor = MediaExtractor().apply { setDataSource(file.path) }
            val track = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith(prefix)
            }
            extractor.selectTrack(track)
            extractor to muxer.addTrack(extractor.getTrackFormat(track))
        }
        muxer.start()
        val buffer = ByteBuffer.allocate(4 * 1024 * 1024)
        val info = MediaCodec.BufferInfo()
        for ((extractor, index) in inputs) {
            while (true) {
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                val key = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                info.set(
                    0, size, extractor.sampleTime,
                    if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                )
                muxer.writeSampleData(index, buffer, info)
                extractor.advance()
            }
            extractor.release()
        }
        muxer.stop()
        muxer.release()
    }

    private fun save(context: Context, track: OnlineTrack, quality: VideoQuality, file: File) {
        val name = "${track.artist} - ${track.title}"
            .replace(Regex("""[\\/:*?"<>|]"""), "_").take(80) + " ${quality.label}.mp4"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "video/mp4")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/Hibiki")
        }
        val resolver = context.contentResolver
        val target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Cannot create the file")
        resolver.openOutputStream(target)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        } ?: error("Cannot write the file")
    }

    private fun notify(context: Context, id: Int, title: String, text: String, percent: Int?) {
        _active.value = if (percent != null) _active.value + (id to (title to percent))
        else _active.value - id
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        try {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW)
            )
            val builder = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setOnlyAlertOnce(true)
                .setOngoing(percent != null)
            if (percent != null) builder.setProgress(100, percent, false)
            manager.notify(id, builder.build())
        } catch (e: SecurityException) {
            // Notifications not allowed: the download still runs.
        }
    }
}
