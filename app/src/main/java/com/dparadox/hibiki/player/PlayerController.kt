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
    val album: String? = null,
    /** Current song file uri; lock screen uses it for .lrc lookup. */
    val currentUri: android.net.Uri? = null,
    val artworkUri: android.net.Uri? = null,
    /**
     * True when [artworkUri] is worth a thumbnail attempt: a real
     * album-art URI, or the audio URI itself for folder / playlist
     * songs (embedded cover). False only with no current item, so
     * no bogus ".../albumart/0" URI is ever decoded; a failed
     * thumbnail load still falls back to the companion face.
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
    /**
     * Commands issued while connecting / disconnected, in order.
     * They used to be silently lost (toggle only reconnected, next /
     * seek / shuffle no-opped on a dead controller, playQueue only
     * queued when the controller was null). Each runs once the
     * (re)connection lands; [PendingKind.PLAY_QUEUE] replaces the
     * queue, other commands first restore the persisted queue into
     * a fresh empty service so they act on the resumed song.
     */
    private enum class PendingKind { PLAY_QUEUE, OTHER }
    private class PendingAction(
        val kind: PendingKind,
        val run: (MediaController) -> Unit
    )
    private val pendingActions = mutableListOf<PendingAction>()
    private var connectGeneration = 0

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

    /**
     * Reconnect after backgrounding / process recreation. A stale
     * future whose controller disconnected (service stopped while
     * paused, process killed) previously blocked connect() forever,
     * leaving QS / notification play with no live queue behind it.
     */
    fun ensureConnected() {
        val c = controller
        if (c != null && c.isConnected) {
            refresh()
            return
        }
        if (controller != null || controllerFuture?.isDone == true) {
            // Dead connection: drop it so connect() can rebuild.
            // An in-flight future is left alone (resume during
            // connect must not thrash/rebuild it).
            tickerJob?.cancel()
            controller?.removeListener(listener)
            controllerFuture?.let { MediaController.releaseFuture(it) }
            controller = null
            controllerFuture = null
        }
        connect()
    }

    fun connect() {
        if (controllerFuture != null) return
        val future = MediaController.Builder(
            context.applicationContext,
            PlaybackService.sessionToken(context)
        ).buildAsync()
        controllerFuture = future
        val generation = ++connectGeneration
        future.addListener({
            if (generation != connectGeneration) return@addListener
            try {
                val built = future.get()
                controller = built
                built.addListener(listener)
                _state.value = _state.value.copy(connected = true)
                val actions = pendingActions.toList()
                pendingActions.clear()
                if (actions.isNotEmpty()) {
                    for (action in actions) {
                        if (action.kind == PendingKind.OTHER &&
                            built.mediaItemCount == 0
                        ) {
                            // Fresh empty service: restore the
                            // persisted queue (paused) first so
                            // toggle / next / seek / shuffle act
                            // on the resumed song, not on nothing.
                            restorePersistedQueue(built)
                        }
                        action.run(built)
                    }
                } else if (built.mediaItemCount == 0) {
                    // Service was recreated with an empty queue
                    // (app closed / process killed while paused):
                    // restore the persisted queue PAUSED so the
                    // mini-player and QS / notification play button
                    // resume the same song instead of doing nothing.
                    restorePersistedQueue(built)
                }
                refresh()
                startTicker()
            } catch (e: Exception) {
                // Clear the failed future or connect() would
                // early-return forever and songs never play.
                if (controllerFuture === future) controllerFuture = null
                controller = null
                _state.value = _state.value.copy(connected = false)
            }
        }, MoreExecutors.directExecutor())
    }

    fun release() {
        connectGeneration++ // in-flight connect must not resurrect
        pendingActions.clear()
        tickerJob?.cancel()
        // The sleep timer is service-owned and persisted in prefs:
        // releasing the UI must NOT cancel it.
        controller?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        controllerFuture = null
    }

    /** Rebuild the persisted queue into a fresh, empty service. */
    private fun restorePersistedQueue(c: MediaController) {
        val persisted = prefs.loadPersistedQueue() ?: return
        if (persisted.items.isEmpty()) return
        val items = persisted.items.map { item ->
            MediaItem.Builder()
                .setMediaId(item.mediaId)
                .setUri(android.net.Uri.parse(item.uri))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(item.title)
                        .setArtist(item.artist)
                        .setAlbumTitle(item.album)
                        .setDurationMs(item.durationMs.takeIf { it > 0L })
                        .setArtworkUri(
                            item.artworkUri
                                ?.takeUnless { it.endsWith("/albumart/0") }
                                ?.let { android.net.Uri.parse(it) }
                        )
                        .build()
                )
                .build()
        }
        val index = persisted.currentIndex.coerceIn(0, items.lastIndex)
        val duration = persisted.items[index].durationMs
        val position = if (duration > 0L &&
            persisted.positionMs >= duration - 1000L
        ) 0L else persisted.positionMs
        c.shuffleModeEnabled = persisted.shuffleEnabled
        c.repeatMode = persisted.repeatMode
        c.setMediaItems(items, index, position)
        c.prepare()
        // Stay paused: restoring must not start music by itself,
        // it only makes play (in-app and QS) work again.
        c.pause()
    }

    /**
     * Run [action] now when connected; otherwise queue it and
     * (re)connect, so a command tapped during connect / after a
     * disconnect is executed instead of lost.
     */
    private fun runOrQueue(
        kind: PendingKind = PendingKind.OTHER,
        action: (MediaController) -> Unit
    ) {
        val c = controller
        if (c != null && c.isConnected) {
            action(c)
            refresh()
        } else {
            pendingActions.add(PendingAction(kind, action))
            ensureConnected()
        }
    }

    fun playQueue(songs: List<Song>, startIndex: Int) {
        if (songs.isEmpty()) return
        runOrQueue(PendingKind.PLAY_QUEUE) { c ->
            val items = songs.map { mediaItemFor(it) }
            c.setMediaItems(
                items, startIndex.coerceIn(0, items.lastIndex), 0L
            )
            c.prepare()
            c.play()
        }
    }

    fun togglePlayPause() {
        runOrQueue { c -> toggleOn(c) }
    }

    private fun toggleOn(c: MediaController) {
        if (c.mediaItemCount == 0) {
            // Empty service but a persisted queue exists: restore
            // it and play, instead of a dead play button.
            restorePersistedQueue(c)
            if (c.mediaItemCount > 0) c.play()
            refresh()
            return
        }
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0)
            c.play()
        }
        refresh()
    }

    fun next() {
        runOrQueue { it.seekToNextMediaItem() }
    }

    fun previous() {
        runOrQueue { c ->
            // Restart the song if we are well into it, like most players.
            if (c.currentPosition > 3000) {
                c.seekTo(0)
            } else {
                c.seekToPreviousMediaItem()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        runOrQueue { it.seekTo(positionMs) }
    }

    /** Fast-forward / rewind by a relative amount (e.g. +/-10s). */
    fun seekBy(deltaMs: Long) {
        // Delta is applied at execution time, against the position
        // then, so a queued seek-by does not jump to a stale spot.
        runOrQueue { c ->
            val duration = c.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
            c.seekTo(
                (c.currentPosition + deltaMs).coerceIn(0L, duration)
            )
        }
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
        runOrQueue { c ->
            if (c.mediaItemCount == 0) {
                // Idle: start this song. The restore-before-other
                // step may have just restored a paused queue; that
                // only happens when a queue was persisted, in which
                // case inserting after the resumed song is right.
                // With nothing persisted the queue is still empty.
                playQueue(listOf(song), 0)
            } else {
                c.addMediaItem(
                    (c.currentMediaItemIndex + 1)
                        .coerceAtMost(c.mediaItemCount),
                    mediaItemFor(song)
                )
            }
        }
    }

    /** Append to the end of the queue (starts playing if idle). */
    fun addToQueue(song: Song) {
        runOrQueue { c ->
            if (c.mediaItemCount == 0) {
                playQueue(listOf(song), 0)
            } else {
                c.addMediaItem(mediaItemFor(song))
            }
        }
    }

    fun jumpToQueueIndex(index: Int) {
        runOrQueue { c ->
            if (index in 0 until c.mediaItemCount) {
                c.seekTo(index, 0L)
                c.play()
            }
        }
    }

    fun removeQueueIndex(index: Int) {
        runOrQueue { c ->
            // keep current safe
            if (index in 0 until c.mediaItemCount &&
                index != c.currentMediaItemIndex
            ) {
                c.removeMediaItem(index)
            }
        }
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
        runOrQueue { c ->
            c.shuffleModeEnabled = !c.shuffleModeEnabled
        }
    }

    fun cycleRepeat() {
        runOrQueue { c ->
            c.repeatMode = when (c.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                refreshPosition()
                delay(250)
            }
        }
    }

    private fun refreshPosition() {
        val c = controller ?: return
        _state.value = _state.value.copy(
            connected = c.isConnected,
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
            // Truth, not optimism: a disconnected controller must
            // not report connected (commands queue + reconnect).
            connected = c.isConnected,
            currentSongId = c.currentMediaItem?.mediaId?.toLongOrNull(),
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = c.duration.takeIf { it > 0 } ?: 0L,
            shuffleEnabled = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
            title = c.mediaMetadata.title?.toString(),
            artist = c.mediaMetadata.artist?.toString(),
            album = c.mediaMetadata.albumTitle?.toString(),
            currentUri = c.currentMediaItem?.localConfiguration?.uri,
            // Folder / playlist songs have no album-art URI, but
            // their embedded cover is reachable as a thumbnail of
            // the audio URI itself (lock screen / queue decode it
            // that way; a song with no cover falls back to the
            // companion face after the failed thumbnail load).
            // Metadata artworkUri stays null for them, so the
            // media notification never tries to decode the audio
            // file as an image.
            artworkUri = sanitizeArtworkUri(c.mediaMetadata.artworkUri)
                ?: c.currentMediaItem?.localConfiguration?.uri,
            hasArtwork = (sanitizeArtworkUri(
                c.mediaMetadata.artworkUri
            ) ?: c.currentMediaItem?.localConfiguration?.uri) != null,
            sleepTimerEndsAtMs = prefs.sleepEndsAtMs()
                .takeIf { it > System.currentTimeMillis() },
            sleepAtEndOfSong = prefs.sleepAtEndOfSong(),
            queue = (0 until c.mediaItemCount).map { i ->
                val item = c.getMediaItemAt(i)
                val itemArtwork =
                    sanitizeArtworkUri(item.mediaMetadata.artworkUri)
                        ?: item.localConfiguration?.uri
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
