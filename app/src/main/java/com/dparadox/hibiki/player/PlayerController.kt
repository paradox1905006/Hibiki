package com.dparadox.hibiki.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.dparadox.hibiki.data.HibikiPrefs
import com.dparadox.hibiki.data.Song
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class QueueItem(
    val songId: Long?,
    val title: String,
    val artist: String,
    val artworkUri: android.net.Uri?,
    /** False = no album art; UI shows the companion face fallback. */
    val hasArtwork: Boolean = artworkUri != null
)

data class PlayerUiState(
    val connected: Boolean = false,
    val currentSongId: Long? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val title: String? = null,
    val artist: String? = null,
    val artworkUri: android.net.Uri? = null,
    /**
     * False = current song has no album art (albumId <= 0, e.g.
     * folder / playlist songs). Lock screen and queue pass this
     * through so the companion face fallback is used consistently
     * instead of decoding a bogus ".../albumart/0" URI.
     */
    val hasArtwork: Boolean = false,
    val queue: List<QueueItem> = emptyList(),
    val currentIndex: Int = -1,
    /** Epoch ms when the sleep timer pauses playback, null = off. */
    val sleepTimerEndsAtMs: Long? = null,
    /** Sleep timer mode: pause when the current song ends. */
    val sleepAtEndOfSong: Boolean = false
)

/**
 * UI-side controller talking to [PlaybackService] through a MediaController.
 * Keeps a simple StateFlow the Compose screens observe.
 */
class PlayerController(private val context: Context) {

    private val prefs = HibikiPrefs(context.applicationContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var tickerJob: Job? = null
    private var pendingQueue: Pair<List<Song>, Int>? = null

    // Sleep timer state mirrors HibikiPrefs from the start: the timer
    // is owned and persisted by PlaybackService, never by this UI
    // controller, so it survives release() and process death.
    private val _state = MutableStateFlow(
        PlayerUiState(
            sleepTimerEndsAtMs = prefs.sleepEndsAtMs()
                .takeIf { it > System.currentTimeMillis() },
            sleepAtEndOfSong = prefs.sleepAtEndOfSong()
        )
    )
    val state: StateFlow<PlayerUiState> = _state

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = refresh()
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // Sleep timer transitions are handled in PlaybackService;
            // here we only record recents and re-sync state from prefs.
            val id = mediaItem?.mediaId?.toLongOrNull()
            if (id != null) prefs.pushRecent(id)
            refresh()
        }
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = refresh()
        override fun onRepeatModeChanged(repeatMode: Int) = refresh()
        override fun onPlaybackStateChanged(playbackState: Int) = refresh()
        override fun onTimelineChanged(
            timeline: androidx.media3.common.Timeline,
            reason: Int
        ) = refresh()
    }

    fun connect() {
        if (controllerFuture != null) return
        val future = MediaController.Builder(
            context.applicationContext,
            PlaybackService.sessionToken(context)
        ).buildAsync()
        controllerFuture = future
        future.addListener({
            try {
                val built = future.get()
                controller = built
                built.addListener(listener)
                _state.value = _state.value.copy(connected = true)
                pendingQueue?.let { (songs, index) ->
                    pendingQueue = null
                    playQueue(songs, index)
                }
                refresh()
                startTicker()
            } catch (e: Exception) {
                _state.value = _state.value.copy(connected = false)
            }
        }, MoreExecutors.directExecutor())
    }

    fun release() {
        tickerJob?.cancel()
        // The sleep timer is service-owned and persisted in prefs:
        // releasing the UI must NOT cancel it.
        controller?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        controllerFuture = null
    }

    fun playQueue(songs: List<Song>, startIndex: Int) {
        if (songs.isEmpty()) return
        val c = controller
        if (c == null) {
            // Service not connected yet (fast tap after launch): queue it.
            pendingQueue = songs to startIndex
            connect()
            return
        }
        val items = songs.map { mediaItemFor(it) }
        c.setMediaItems(items, startIndex.coerceIn(0, items.lastIndex), 0L)
        c.prepare()
        c.play()
        refresh()
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0)
            c.play()
        }
        refresh()
    }

    fun next() {
        controller?.seekToNextMediaItem()
        refresh()
    }

    fun previous() {
        val c = controller ?: return
        // Restart the song if we are well into it, like most players.
        if (c.currentPosition > 3000) c.seekTo(0) else c.seekToPreviousMediaItem()
        refresh()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
        refresh()
    }

    /** Fast-forward / rewind by a relative amount (e.g. +/-10s). */
    fun seekBy(deltaMs: Long) {
        val c = controller ?: return
        val duration = c.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        c.seekTo((c.currentPosition + deltaMs).coerceIn(0L, duration))
        refresh()
    }

    private fun mediaItemFor(song: Song): MediaItem = MediaItem.Builder()
        .setMediaId(song.id.toString())
        .setUri(song.uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(song.title)
                .setArtist(song.artist)
                .setAlbumTitle(song.album)
                // Informational only for the player, but PlaybackService
                // persists it with the queue so a widget restore after
                // process death knows each song's duration (progress /
                // end-of-song position clamp) before prepare finishes.
                // Null when unknown: setDurationMs rejects negatives.
                .setDurationMs(song.durationMs.takeIf { it > 0L })
                // Null when albumId <= 0 (no real album art): the
                // metadata then honestly reports no artwork, so the
                // lock screen / notification / widgets fall back to
                // the companion face instead of a bogus albumart/0.
                .setArtworkUri(song.albumArtUri)
                .build()
        )
        .build()

    /** Insert right after the current song (starts playing if idle). */
    fun playNext(song: Song) {
        val c = controller
        if (c == null || c.mediaItemCount == 0) {
            playQueue(listOf(song), 0)
            return
        }
        c.addMediaItem(
            (c.currentMediaItemIndex + 1).coerceAtMost(c.mediaItemCount),
            mediaItemFor(song)
        )
        refresh()
    }

    /** Append to the end of the queue (starts playing if idle). */
    fun addToQueue(song: Song) {
        val c = controller
        if (c == null || c.mediaItemCount == 0) {
            playQueue(listOf(song), 0)
            return
        }
        c.addMediaItem(mediaItemFor(song))
        refresh()
    }

    fun jumpToQueueIndex(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        c.seekTo(index, 0L)
        c.play()
        refresh()
    }

    fun removeQueueIndex(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        if (index == c.currentMediaItemIndex) return // keep current safe
        c.removeMediaItem(index)
        refresh()
    }

    /**
     * Sleep timer: pause after [minutes] (any value, e.g. a custom
     * 5 / 90 / 150); null or <=0 cancels every sleep timer mode.
     * Only writes prefs: PlaybackService polls them and pauses, so
     * the timer keeps working after the UI is released.
     */
    fun setSleepTimer(minutes: Int?) {
        if (minutes == null || minutes <= 0) {
            prefs.clearSleepTimer()
        } else {
            prefs.setSleepAtEndOfSong(false)
            prefs.setSleepEndSongId(-1L)
            prefs.setSleepEndsAtMs(
                System.currentTimeMillis() + minutes * 60_000L
            )
        }
        syncSleepState()
    }

    /** Custom sleep timer from separate hours + minutes fields. */
    fun setSleepTimerCustom(hours: Int, minutes: Int) {
        val total = hours.coerceAtLeast(0) * 60 + minutes.coerceAtLeast(0)
        setSleepTimer(total.takeIf { it > 0 })
    }

    /**
     * Sleep timer: pause at the end of the current song instead of
     * after a fixed time. Cancels any minute-based timer. Only writes
     * prefs; PlaybackService arms pause-at-end-of-media-items, and a
     * manual skip / playlist change disarms it there. With repeat-one
     * on, playback pauses when the song would loop.
     */
    fun setSleepTimerEndOfSong(enabled: Boolean = true) {
        if (!enabled) {
            prefs.clearSleepTimer()
        } else {
            prefs.setSleepEndsAtMs(0L)
            prefs.setSleepEndSongId(
                controller?.currentMediaItem?.mediaId?.toLongOrNull()
                    ?: _state.value.currentSongId
                    ?: -1L
            )
            prefs.setSleepAtEndOfSong(true)
        }
        syncSleepState()
    }

    /** Reflect the persisted sleep timer in UI state. */
    private fun syncSleepState() {
        _state.value = _state.value.copy(
            sleepTimerEndsAtMs = prefs.sleepEndsAtMs()
                .takeIf { it > System.currentTimeMillis() },
            sleepAtEndOfSong = prefs.sleepAtEndOfSong()
        )
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
        refresh()
    }

    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        refresh()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                refreshPosition()
                delay(400)
            }
        }
    }

    private fun refreshPosition() {
        val c = controller ?: return
        _state.value = _state.value.copy(
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = c.duration.takeIf { it > 0 } ?: _state.value.durationMs,
            isPlaying = c.isPlaying,
            // The service may have fired / disarmed the sleep timer
            // in prefs; the ticker keeps UI state in sync with it.
            sleepTimerEndsAtMs = prefs.sleepEndsAtMs()
                .takeIf { it > System.currentTimeMillis() },
            sleepAtEndOfSong = prefs.sleepAtEndOfSong()
        )
    }

    private fun refresh() {
        val c = controller ?: return
        _state.value = _state.value.copy(
            connected = true,
            currentSongId = c.currentMediaItem?.mediaId?.toLongOrNull(),
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = c.duration.takeIf { it > 0 } ?: 0L,
            shuffleEnabled = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
            title = c.mediaMetadata.title?.toString(),
            artist = c.mediaMetadata.artist?.toString(),
            artworkUri = sanitizeArtworkUri(c.mediaMetadata.artworkUri),
            hasArtwork = sanitizeArtworkUri(
                c.mediaMetadata.artworkUri
            ) != null,
            sleepTimerEndsAtMs = prefs.sleepEndsAtMs()
                .takeIf { it > System.currentTimeMillis() },
            sleepAtEndOfSong = prefs.sleepAtEndOfSong(),
            queue = (0 until c.mediaItemCount).map { i ->
                val item = c.getMediaItemAt(i)
                val itemArtwork =
                    sanitizeArtworkUri(item.mediaMetadata.artworkUri)
                QueueItem(
                    songId = item.mediaId.toLongOrNull(),
                    title = item.mediaMetadata.title?.toString() ?: "Unknown title",
                    artist = item.mediaMetadata.artist?.toString() ?: "",
                    artworkUri = itemArtwork,
                    hasArtwork = itemArtwork != null
                )
            },
            currentIndex = c.currentMediaItemIndex
        )
    }

    /**
     * Drop bogus MediaStore album-art URIs (".../albumart/0" or a
     * negative id) that older queues / restored media items may
     * still carry for songs with no real album. Such a URI is
     * treated as no artwork, so every surface uses the companion
     * face fallback the same way.
     */
    private fun sanitizeArtworkUri(uri: android.net.Uri?): android.net.Uri? {
        if (uri == null) return null
        val path = uri.path ?: return uri
        if (path.contains("/albumart")) {
            val albumId = uri.lastPathSegment?.toLongOrNull()
            if (albumId != null && albumId <= 0L) return null
        }
        return uri
    }
}
