package com.dparadox.hibiki.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/**
 * YouTube slows one long media request down to about playback speed.
 * This asks for the file in short ranges instead. Only URLs carrying
 * "clen" (YouTube's total length) are chunked; others pass through.
 */
class ChunkedStreamDataSource(private val upstream: DataSource) : DataSource {
    private var spec: DataSpec? = null
    private var position = 0L
    private var end = C.LENGTH_UNSET.toLong()

    override fun addTransferListener(transferListener: TransferListener) =
        upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        position = dataSpec.position
        val total = dataSpec.uri.takeIf { it.isHierarchical }
            ?.getQueryParameter("clen")?.toLongOrNull()
        if (total == null) {
            end = C.LENGTH_UNSET.toLong()
            return upstream.open(dataSpec)
        }
        end = if (dataSpec.length == C.LENGTH_UNSET.toLong()) total
        else minOf(total, position + dataSpec.length)
        // Nothing left (seek at or past the end): pass through.
        if (position >= end) {
            end = C.LENGTH_UNSET.toLong()
            return upstream.open(dataSpec)
        }
        openChunk()
        return end - position
    }

    private fun openChunk() {
        val base = spec ?: return
        upstream.open(
            base.buildUpon()
                .setPosition(position)
                .setLength(minOf(CHUNK_BYTES, end - position))
                .build()
        )
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (end == C.LENGTH_UNSET.toLong()) return upstream.read(buffer, offset, length)
        if (length == 0) return 0
        if (position >= end) return C.RESULT_END_OF_INPUT
        var read = upstream.read(buffer, offset, length)
        if (read == C.RESULT_END_OF_INPUT) {
            // This range is used up: ask for the next one.
            upstream.close()
            openChunk()
            read = upstream.read(buffer, offset, length)
        }
        if (read != C.RESULT_END_OF_INPUT) position += read
        return read
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() = upstream.close()

    class Factory(private val upstream: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            ChunkedStreamDataSource(upstream.createDataSource())
    }

    private companion object {
        const val CHUNK_BYTES = 512L * 1024L
    }
}
