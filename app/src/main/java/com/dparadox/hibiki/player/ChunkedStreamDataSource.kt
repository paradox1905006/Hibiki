package com.dparadox.hibiki.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import com.dparadox.hibiki.data.AppLog
import com.dparadox.hibiki.data.InnertubeClient
import java.io.IOException

/**
 * YouTube slows one long media request down to about playback speed.
 * This asks for the file in short ranges instead. Only URLs carrying
 * "clen" (YouTube's total length) are chunked; others pass through.
 *
 * 0.5.60: a failed range request (dropped connection, truncated
 * answer, transient 5xx) is retried in place a few times before
 * the error reaches the player. Before this, one failed chunk
 * after a seek killed the song: the player errored, and after its
 * single re-resolve retry the queue skipped to the next song.
 */
class ChunkedStreamDataSource(private val upstream: DataSource) : DataSource {
    private var spec: DataSpec? = null
    private var position = 0L
    private var end = C.LENGTH_UNSET.toLong()

    override fun addTransferListener(transferListener: TransferListener) =
        upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        // The media fetch must wear the same user agent as the
        // client that resolved the URL (the URL's c= parameter
        // names it). The default ExoPlayer/Java UA is exactly
        // what googlevideo started refusing/hanging on — the
        // resolve succeeded ("Link 0.0s") but the audio itself
        // never loaded, spinner at 0:00.
        (upstream as? androidx.media3.datasource.DefaultHttpDataSource)
            ?.setRequestProperty("User-Agent", userAgentFor(dataSpec.uri))
        spec = dataSpec
        position = dataSpec.position
        val total = dataSpec.uri.takeIf { it.isHierarchical }
            ?.getQueryParameter("clen")?.toLongOrNull()
        if (total == null) {
            end = C.LENGTH_UNSET.toLong()
            return openPassthrough(dataSpec)
        }
        end = if (dataSpec.length == C.LENGTH_UNSET.toLong()) total
        else minOf(total, position + dataSpec.length)
        // Nothing left (seek at or past the end): pass through.
        if (position >= end) {
            end = C.LENGTH_UNSET.toLong()
            return openPassthrough(dataSpec)
        }
        openChunk()
        return end - position
    }

    /** Non-chunked open: a 403 here blacklists too (0.5.71). */
    private fun openPassthrough(dataSpec: DataSpec): Long =
        try {
            upstream.open(dataSpec)
        } catch (e: IOException) {
            if (e is HttpDataSource.InvalidResponseCodeException &&
                e.responseCode == 403
            ) logFetchFailure(e)
            throw e
        }

    private fun openChunk() {
        val base = spec ?: return
        var lastError: IOException? = null
        for (attempt in 0 until MAX_ATTEMPTS) {
            try {
                upstream.open(
                    base.buildUpon()
                        .setPosition(position)
                        .setLength(minOf(CHUNK_BYTES, end - position))
                        .build()
                )
                return
            } catch (e: IOException) {
                // A 4xx answer means this signed URL is dead
                // (expired / forbidden): retrying the same URL
                // only delays the player's re-resolve. Fail fast
                // so a fresh URL is fetched instead. 408/429 are
                // transient and still retry below.
                if (e is HttpDataSource.InvalidResponseCodeException &&
                    e.responseCode in 400..499 &&
                    e.responseCode != 408 && e.responseCode != 429
                ) {
                    logFetchFailure(e)
                    throw e
                }
                lastError = e
                try {
                    upstream.close()
                } catch (ignored: Exception) {
                    // Reopening below is what matters.
                }
                if (attempt + 1 < MAX_ATTEMPTS) {
                    try {
                        Thread.sleep(RETRY_DELAY_MS * (attempt + 1))
                    } catch (ignored: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw e
                    }
                }
            }
        }
        lastError?.let { logFetchFailure(it) }
        throw lastError ?: IOException("Chunk open failed")
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (end == C.LENGTH_UNSET.toLong()) {
            return try {
                upstream.read(buffer, offset, length)
            } catch (e: IOException) {
                if (e is HttpDataSource.InvalidResponseCodeException &&
                    e.responseCode == 403
                ) logFetchFailure(e)
                throw e
            }
        }
        if (length == 0) return 0
        if (position >= end) return C.RESULT_END_OF_INPUT
        var failures = 0
        while (true) {
            try {
                val read = upstream.read(buffer, offset, length)
                if (read != C.RESULT_END_OF_INPUT) {
                    position += read
                    return read
                }
                // This range is used up (or the answer was cut
                // short): ask for the next range at the exact
                // position reached. A server that keeps answering
                // empty ranges must not spin here forever.
                if (position >= end) return C.RESULT_END_OF_INPUT
                if (++failures > MAX_ATTEMPTS) throw IOException("Empty stream range")
                upstream.close()
                openChunk()
            } catch (e: IOException) {
                // 0.5.68: a 403 means this URL/client is dead.
                // Retrying the same byte only hammers googlevideo
                // and delays the in-place re-resolve — fail fast.
                if (e is HttpDataSource.InvalidResponseCodeException &&
                    e.responseCode == 403
                ) {
                    // Log + session-blacklist this client too:
                    // a mid-read 403 used to skip both.
                    logFetchFailure(e)
                    throw e
                }
                // Mid-chunk failure: reopen at the position reached
                // and continue, instead of failing the whole song.
                if (++failures > MAX_ATTEMPTS) {
                    logFetchFailure(e)
                    throw e
                }
                try {
                    upstream.close()
                } catch (ignored: Exception) {
                    // Reopening below is what matters.
                }
                try {
                    Thread.sleep(RETRY_DELAY_MS * failures)
                } catch (ignored: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw e
                }
                openChunk()
            }
        }
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() = upstream.close()

    /**
     * 0.5.66: one decisive log line when a media fetch finally
     * fails — HTTP status (or exception class), byte position
     * and resolving client (c=), never the signed URL itself.
     */
    private fun logFetchFailure(e: IOException) {
        val http = (e as? HttpDataSource.InvalidResponseCodeException)
            ?.responseCode
        val client = spec?.uri?.takeIf { it.isHierarchical }
            ?.getQueryParameter("c") ?: "?"
        if (http == 403 && client != "?") {
            // Blacklist immediately; log the 403 once per
            // client per session, never per retry (0.5.71).
            // A 403 with no c= is not a YouTube client at
            // all (JioSaavn fallback, 0.5.74): log it, but
            // blacklist nothing.
            if (!InnertubeClient.reportClientMedia403(client)) return
        }
        AppLog.error(
            "Fetch",
            "Media fetch failed " +
                (if (http != null) "HTTP $http" else e.javaClass.simpleName) +
                " at byte $position (client $client)"
        )
    }

    private fun userAgentFor(uri: Uri): String =
        // 0.5.73: exact resolving-client UA first (c= cannot
        // tell the VISIONOS variants apart); c= mapping below
        // is only the fallback for unseen URLs.
        InnertubeClient.userAgentForStreamUrl(uri.toString())
            ?: userAgentForClient(uri)

    private fun userAgentForClient(uri: Uri): String =
        when (uri.takeIf { it.isHierarchical }?.getQueryParameter("c")) {
            "VISIONOS" ->
                "com.google.ios.youtube/1.02 (RealityDevice17,1; U; visionOS 2_3)"
            "ANDROID" ->
                "com.google.android.youtube/20.10.38 (Linux; U; Android 14; Pixel 8)"
            "ANDROID_VR" ->
                "com.google.android.apps.youtube.vr.oculus/1.56.21 " +
                    "(Linux; U; Android 12L; Quest 3 Build/SQ3A.220605.009.A1) gzip"
            "IOS" ->
                "com.google.ios.youtube/20.10.4 " +
                    "(iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
            "ANDROID_MUSIC" ->
                "com.google.android.apps.youtube.music/8.25.52 " +
                    "(Linux; U; Android 14) gzip"
            "TVHTML5_SIMPLY_EMBEDDED_PLAYER" ->
                "Mozilla/5.0 (PlayStation; PlayStation 4/12.02) " +
                    "AppleWebKit/605.1.15 (KHTML, like Gecko) " +
                    "Version/15.4 Safari/605.1.15"
            "TVHTML5" ->
                "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"
            "IOS_PRODUCER" ->
                "com.google.ios.ytproducer/20.10.4 " +
                    "(iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
            "WEB_CREATOR", "WEB" ->
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) " +
                    "Gecko/20100101 Firefox/128.0"
            else ->
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        }

    class Factory(private val upstream: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            ChunkedStreamDataSource(upstream.createDataSource())
    }

    private companion object {
        const val CHUNK_BYTES = 512L * 1024L
        const val MAX_ATTEMPTS = 3
        const val RETRY_DELAY_MS = 400L
    }
}
