package com.dparadox.hibiki.player

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource

/**
 * YouTube sends a music video as picture and sound in two files.
 * A URI ending in "#hibikiaudio=<url>" plays both together;
 * every other item goes to the normal factory.
 */
class VideoMergeSourceFactory(
    private val base: MediaSource.Factory
) : MediaSource.Factory by base {
    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val uri = mediaItem.localConfiguration?.uri?.toString().orEmpty()
        if (!uri.contains(MARKER)) return base.createMediaSource(mediaItem)
        // Picture and sound are different files: they must not
        // share one cache key, or cached ranges of one would be
        // served as the other.
        val baseKey = mediaItem.localConfiguration?.customCacheKey
            ?: "video:${mediaItem.mediaId}"
        fun part(url: String, suffix: String) =
            base.createMediaSource(
                mediaItem.buildUpon()
                    .setUri(Uri.parse(url))
                    .setCustomCacheKey(baseKey + suffix)
                    .build()
            )
        StreamCache.registerVideoKey(mediaItem.mediaId, baseKey + ":picture")
        StreamCache.registerVideoKey(mediaItem.mediaId, baseKey + ":sound")
        return MergingMediaSource(
            part(uri.substringBefore(MARKER), ":picture"),
            part(Uri.decode(uri.substringAfter(MARKER)), ":sound")
        )
    }

    companion object {
        const val MARKER = "#hibikiaudio="
    }
}
