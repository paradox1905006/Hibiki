package com.dparadox.hibiki.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * Temporary on-disk cache for streamed (http/https) songs, 0.5.60.
 *
 * While a song plays, ExoPlayer's loader keeps fetching ahead of
 * the playhead (see the LoadControl in PlaybackService); those
 * bytes land here, so seeking forward into the already-loaded part
 * is instant and a seek past it only fetches the missing ranges.
 * The existing chunk-by-chunk range logic
 * ([ChunkedStreamDataSource]) stays exactly as it was — it is the
 * upstream of this cache, so every network fetch is still made in
 * 512 KB ranges; the cache only remembers what was fetched.
 *
 * The cache is NOT permanent storage: a song's cached data is
 * deleted when playback leaves that song ([removeSong]), the whole
 * cache is cleared when a fresh PlaybackService starts (stale data
 * from a killed process), and a size cap evicts least-recently-used
 * data as a backstop. Device files and downloaded songs
 * (content:// / file://) never enter the cache.
 *
 * Cache keys come from MediaItem customCacheKey ("audio:<id>:<itag>:<clen>" /
 * "video:<id>:<url hash>"), never from the signed stream URL, so a
 * re-resolved URL for the same song still hits the cached ranges.
 */
@UnstableApi
object StreamCache {
    private const val MAX_CACHE_BYTES = 256L * 1024L * 1024L

    private var cache: SimpleCache? = null

    /** Video cache keys seen per song id, for cleanup on transition. */
    private val videoKeysBySong = HashMap<String, MutableSet<String>>()

    @Synchronized
    fun init(context: Context) {
        if (cache != null) {
            // Service recreated in the same process: still start
            // with an empty temporary cache.
            clearAllLocked()
            return
        }
        try {
            val dir = File(context.cacheDir, "hibiki_stream_cache")
            cache = SimpleCache(
                dir,
                LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
                StandaloneDatabaseProvider(context)
            )
            // A fresh service has nothing playing yet: anything in
            // here is left over from a killed process. The cache is
            // temporary by design, so start empty.
            clearAllLocked()
        } catch (e: Exception) {
            // No cache is better than no playback: the routing
            // factory falls back to plain streaming.
            cache = null
        }
    }

    /** DataSource factory for the player: cache for http, plain else. */
    fun dataSourceFactory(context: Context): DataSource.Factory {
        val chunkedHttp = ChunkedStreamDataSource.Factory(
            DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                // Fail a hanging media fetch in seconds, not
                // minutes: with the defaults plus chunk retries
                // one dead googlevideo URL spun at 0:00 for
                // minutes before the player ever errored and
                // re-resolved (0.5.65).
                .setConnectTimeoutMs(5_000)
                .setReadTimeoutMs(8_000)
        )
        val plain = DefaultDataSource.Factory(context, chunkedHttp)
        val c = cache ?: return plain
        val cached = CacheDataSource.Factory()
            .setCache(c)
            .setUpstreamDataSourceFactory(chunkedHttp)
            // A cache read/write failure must never stop the song:
            // fall back to the network for that range.
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            .setCacheKeyFactory { spec -> spec.key ?: spec.uri.toString() }
        return DataSource.Factory {
            RoutingDataSource(cached.createDataSource(), plain.createDataSource())
        }
    }

    /** Remember a video cache key so it can be deleted with its song. */
    @Synchronized
    fun registerVideoKey(songId: String, key: String) {
        videoKeysBySong.getOrPut(songId) { mutableSetOf() }.add(key)
    }

    /**
     * Delete one song's cached audio + video. Called when playback
     * leaves the song (next / previous / new queue), never while it
     * is still the current song.
     */
    @Synchronized
    fun removeSong(songId: String?) {
        val c = cache ?: return
        if (songId.isNullOrBlank()) return
        try {
            // Keys carry the format identity ("audio:<id>:<itag>:<clen>",
            // see streamCacheKey), and a re-resolve may have created
            // more than one for this song: remove them all.
            for (key in c.keys.toList()) {
                if (key == "audio:$songId" || key.startsWith("audio:$songId:")) {
                    try {
                        c.removeResource(key)
                    } catch (e: Exception) {
                        // Best effort cleanup only.
                    }
                }
            }
            videoKeysBySong.remove(songId)?.forEach { key ->
                try {
                    c.removeResource(key)
                } catch (e: Exception) {
                    // Best effort cleanup only.
                }
            }
        } catch (e: Exception) {
            // Best effort cleanup only.
        }
    }

    @Synchronized
    private fun clearAllLocked() {
        val c = cache ?: return
        try {
            for (key in c.keys.toList()) {
                try {
                    c.removeResource(key)
                } catch (e: Exception) {
                    // Best effort cleanup only.
                }
            }
        } catch (e: Exception) {
            // Best effort cleanup only.
        }
        videoKeysBySong.clear()
    }

    /** http/https goes through the cache; everything else is plain. */
    private class RoutingDataSource(
        private val cached: DataSource,
        private val plain: DataSource
    ) : DataSource {
        private var delegate: DataSource = plain
        private val listeners = ArrayList<TransferListener>()

        override fun addTransferListener(transferListener: TransferListener) {
            listeners.add(transferListener)
            cached.addTransferListener(transferListener)
            plain.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val scheme = dataSpec.uri.scheme?.lowercase()
            delegate = if (scheme == "http" || scheme == "https") cached else plain
            return delegate.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            delegate.read(buffer, offset, length)

        override fun getUri(): Uri? = delegate.uri

        override fun getResponseHeaders(): Map<String, List<String>> =
            delegate.responseHeaders

        override fun close() {
            try {
                cached.close()
            } catch (e: Exception) {
                // Closing must not throw into the loader.
            }
            try {
                plain.close()
            } catch (e: Exception) {
                // Closing must not throw into the loader.
            }
        }
    }
}

/**
 * Cache key for a streamed song's audio; null for local files.
 *
 * 0.5.61: the key carries the format identity (itag + clen from
 * the stream URL) next to the song id. A re-resolve after a failed
 * seek excludes the client that produced the dead URL, so it can
 * hand back a DIFFERENT format (opus vs AAC, different length).
 * With a song-only key, cached ranges of the old file were served
 * as ranges of the new file: the extractor hit garbage mid-song,
 * errored, retried onto the same poisoned cache, and after the
 * retry budget the queue skipped to the next song — the reported
 * "seek loads and loads, then jumps to the next song". Same
 * format still hits the same key, so cached ranges survive a
 * re-resolve exactly as before.
 */
fun streamCacheKey(mediaId: String, uri: Uri?): String? {
    val scheme = uri?.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return null
    val itag = uri?.takeIf { it.isHierarchical }?.getQueryParameter("itag")
    val clen = uri?.takeIf { it.isHierarchical }?.getQueryParameter("clen")
    return if (itag != null || clen != null) {
        "audio:$mediaId:${itag.orEmpty()}:${clen.orEmpty()}"
    } else if (uri?.host?.contains("googlevideo") == true) {
        "audio:$mediaId"
    } else {
        // 0.5.74: a JioSaavn fallback stream for the same
        // mediaId is a different file; it must never share
        // cache ranges with a YouTube stream of this song.
        "ext:$mediaId:${uri?.host.orEmpty()}"
    }
}
