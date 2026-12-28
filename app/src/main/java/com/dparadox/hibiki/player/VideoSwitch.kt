package com.dparadox.hibiki.player

import android.net.Uri
import android.os.Bundle
import android.view.TextureView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.dparadox.hibiki.data.VideoQuality
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Which queue item is playing its music video, and at what quality. */
data class VideoState(
    val mediaId: String? = null,
    val url: String? = null,
    val qualities: List<VideoQuality> = emptyList(),
    val selected: VideoQuality? = null,
    /** Width / height of the decoded picture. */
    val aspect: Float = 16f / 9f
)

/**
 * Audio / video switch, shared by the player, full screen and the
 * lock screen. It works on the service's own ExoPlayer because only
 * that one holds the full media items (with their stream address).
 *
 * MAIN THREAD ONLY: every function here touches the player.
 */
object VideoSwitch {
    private var player: ExoPlayer? = null
    private var original: MediaItem? = null
    private var swapping = false
    private val _state = MutableStateFlow(VideoState())
    val state: StateFlow<VideoState> = _state

    val active: Boolean get() = _state.value.url != null

    fun bind(exo: ExoPlayer) {
        player = exo
    }

    fun unbind() {
        player = null
        original = null
        _state.value = VideoState()
    }

    /** True when the item now playing is the video one. */
    fun isPlayingVideo(): Boolean {
        val url = _state.value.url ?: return false
        val item = player?.currentMediaItem ?: return false
        return isVideoItem(item, url)
    }

    /**
     * For merged picture and sound the player reports the item of the
     * first source (the picture address alone), not the address we set.
     */
    private fun isVideoItem(item: MediaItem, url: String): Boolean {
        val uri = item.localConfiguration?.uri?.toString() ?: return false
        return uri == url || uri == url.substringBefore(VideoMergeSourceFactory.MARKER)
    }

    /** Switch song [mediaId] to video; false when it is no longer current. */
    fun start(mediaId: String, qualities: List<VideoQuality>, preferredHeight: Int): Boolean {
        val p = player ?: return false
        if (active) return false
        val item = p.currentMediaItem ?: return false
        if (item.mediaId != mediaId) return false
        // Highest quality not above the preferred one, else the lowest.
        val pick = qualities.filter { it.height <= preferredHeight }.maxByOrNull { it.height }
            ?: qualities.minByOrNull { it.height }
            ?: return false
        original = item
        _state.value = VideoState(mediaId, pick.url, qualities, pick)
        swapCurrent(p, videoItem(item, pick.url))
        return true
    }

    fun selectQuality(quality: VideoQuality) {
        val p = player ?: return
        val base = original ?: return
        if (quality.url == _state.value.url || !isPlayingVideo()) return
        _state.value = _state.value.copy(url = quality.url, selected = quality)
        swapCurrent(p, videoItem(base, quality.url))
    }

    /** Back to audio: give the video slot its own item again. */
    fun stop() {
        val base = original
        val url = _state.value.url
        original = null
        _state.value = VideoState()
        val p = player ?: return
        if (base == null || url == null) return
        for (i in 0 until p.mediaItemCount) {
            val item = p.getMediaItemAt(i)
            if (item.mediaId == base.mediaId && isVideoItem(item, url)) {
                if (i == p.currentMediaItemIndex) swapCurrent(p, base)
                else p.replaceMediaItem(i, base)
                return
            }
        }
    }

    /** Called on every queue change: leaving the video item ends video mode. */
    fun sync() {
        if (!swapping && active && !isPlayingVideo()) stop()
    }

    fun onVideoSize(width: Int, height: Int, pixelRatio: Float) {
        if (width <= 0 || height <= 0 || !active) return
        _state.value = _state.value.copy(aspect = width * pixelRatio / height)
    }

    fun attach(view: TextureView) {
        player?.setVideoTextureView(view)
    }

    /** Does nothing when another view has taken over meanwhile. */
    fun detach(view: TextureView) {
        player?.clearVideoTextureView(view)
    }

    private fun videoItem(base: MediaItem, url: String): MediaItem {
        // The saved queue keeps the audio address, not the video one.
        val extras = Bundle(base.mediaMetadata.extras ?: Bundle.EMPTY)
        extras.putString("hibiki_original_uri", base.localConfiguration?.uri?.toString())
        val key = "video:${base.mediaId}:${url.hashCode()}"
        StreamCache.registerVideoKey(base.mediaId, key)
        return base.buildUpon()
            .setUri(Uri.parse(url))
            .setCustomCacheKey(key)
            .setMediaMetadata(base.mediaMetadata.buildUpon().setExtras(extras).build())
            .build()
    }

    private fun swapCurrent(p: ExoPlayer, item: MediaItem) {
        val index = p.currentMediaItemIndex
        val position = p.currentPosition
        val play = p.playWhenReady
        // One atomic change: replacing the playing item and seeking
        // afterwards let listeners see a half-switched queue, which
        // ended video mode mid-switch and left the player stopped.
        val items = (0 until p.mediaItemCount).map { p.getMediaItemAt(it) }.toMutableList()
        items[index] = item
        swapping = true
        try {
            p.setMediaItems(items, index, position)
            p.prepare()
            p.playWhenReady = play
        } finally {
            swapping = false
        }
    }
}
