package com.dparadox.hibiki.data

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import com.dparadox.hibiki.player.ChunkedStreamDataSource
import java.io.File
import java.io.FileOutputStream

/**
 * Downloads with exactly the requests playback makes (same client,
 * headers and short ranges), because googlevideo answers 403 to
 * requests that look different.
 */
object RangedFetch {
    fun isForbidden(e: Throwable): Boolean =
        e is HttpDataSource.InvalidResponseCodeException && e.responseCode == 403

    /** Appends to [into] when it already holds the first part. */
    fun fetch(url: String, into: File, onProgress: (Long, Long) -> Unit) {
        var done = if (into.exists()) into.length() else 0L
        val source = ChunkedStreamDataSource(
            DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .createDataSource()
        )
        try {
            val length = source.open(
                DataSpec.Builder().setUri(Uri.parse(url)).setPosition(done).build()
            )
            val total = if (length == C.LENGTH_UNSET.toLong()) -1L else done + length
            val buffer = ByteArray(64 * 1024)
            FileOutputStream(into, true).use { out ->
                while (true) {
                    val read = source.read(buffer, 0, buffer.size)
                    if (read == C.RESULT_END_OF_INPUT) break
                    out.write(buffer, 0, read)
                    done += read
                    onProgress(done, total)
                }
            }
            if (total > 0 && done < total) throw java.io.IOException("Connection ended early")
        } finally {
            source.close()
        }
    }
}
