package com.dparadox.hibiki.player

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import com.dparadox.hibiki.LockScreenActivity
import com.dparadox.hibiki.R
import com.dparadox.hibiki.audio.DspEqAudioProcessor
import com.dparadox.hibiki.audio.EqualizerManager
import com.dparadox.hibiki.data.CrashReporter
import com.dparadox.hibiki.data.HibikiPrefs
import com.dparadox.hibiki.data.InnertubeClient
import com.dparadox.hibiki.data.OnlineAuthStore
import com.dparadox.hibiki.data.OnlineId
import com.dparadox.hibiki.data.OnlineStsStore
import com.dparadox.hibiki.data.OnlineTrackRegistry
import com.dparadox.hibiki.data.PersistedQueueItem
import com.dparadox.hibiki.data.VisualizerSettingsStore
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Background playback service. Media3 handles the media notification,
 * lock-screen controls and foreground-service lifecycle.
 *
 * Lock-screen visualizer: when the screen turns off while music is
 * playing (and the setting is on), we bring up [LockScreenActivity]
 * over the keyguard through exactly one launch path: the silent
 * full-screen-intent notification when Android 14+ says we may use it
 * (canUseFullScreenIntent), otherwise a direct activity start. Never
 * both, so the activity cannot be launched twice. On Android 14+ the
 * full-screen intent permission is only auto-granted to calling/alarm
 * apps; other users can grant it in system settings (Apps > Hibiki >
 * Full-screen notifications). The activity itself uses showWhenLocked,
 * so it displays over a secure PIN/pattern lock without unlocking the
 * phone. No overlay permission is needed.
 *
 * Sleep timer: owned here, persisted in HibikiPrefs by the UI. A 2s
 * poll pauses when the timed deadline passes and arms
 * pause-at-end-of-media-items for the end-of-song mode, so the timer
 * survives the UI being released and is restored on service create.
 * The same poll pushes a partial widget progress update while playing.
 *
 * Queue persistence: owned here too, because the service sees every
 * queue change whoever made it (UI, widget, notification). The queue
 * (ids, URIs, titles, artists, albums, durations, artwork) plus index,
 * position, shuffle and repeat are persisted in HibikiPrefs, so after
 * process death a widget play / next / previous press can rebuild the
 * queue into a fresh service and resume where playback left off (see
 * HibikiWidgets). Nothing is auto-restored on service create: opening
 * the app must not suddenly resurrect a queue / notification.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    /** True while pause-at-end-of-media-items is armed on the player. */
    private var pauseAtEndArmed = false
    private var consecutivePlayerErrors = 0
    /**
     * True between an error-driven skip and its media-item
     * transition, so that transition is not mistaken for a manual
     * skip that cancels the end-of-song sleep timer.
     */
    private var errorSkipInProgress = false
    /**
     * In-place retry bookkeeping (0.5.39): the mediaId of the
     * Online item whose failed URL is currently being
     * re-resolved. One retry per item — a second failure on the
     * same item falls through to the skip below instead of
     * retrying forever.
     */
    private var retryingMediaId: String? = null
    private val retryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Last lock-visualizer launch, to avoid double launches. */
    private var lastLockLaunchMs = 0L
    private val handler = Handler(Looper.getMainLooper())

    // Persisted-queue bookkeeping (see persistQueueState).
    /** True once this service instance has held a non-empty queue. */
    private var hadQueue = false
    /** Signature of the queue items last written to prefs. */
    private var persistedQueueSignature: Long? = null
    /**
     * Window of the live queue that is persisted: items
     * [persistedWindowStart, persistedWindowStart + persistedWindowSize).
     * The whole queue normally; a slice around the current song when
     * the queue is larger than MAX_PERSISTED_QUEUE_ITEMS.
     */
    private var persistedWindowStart = 0
    private var persistedWindowSize = 0
    /** Service ticks so far; position is persisted every few ticks. */
    private var tickCount = 0

    /**
     * 2s service tick: sleep timer poll (timed deadline + end-of-song
     * arming) and partial widget progress while playing. Runs for the
     * whole service lifetime; the sleep timer must fire even when the
     * UI is gone and playback is paused (to clear an expired timer).
     */
    private val serviceTick = object : Runnable {
        override fun run() {
            pollSleepTimer()
            val player = exoPlayer
            if (player != null && player.isPlaying) {
                HibikiWidgets.updateProgress(
                    this@PlaybackService,
                    player.currentPosition.coerceAtLeast(0L),
                    player.duration.takeIf { it > 0 } ?: 0L
                )
                // Keep the persisted position fresh enough that a
                // hard kill loses at most a few seconds, without
                // rewriting prefs on every 2s tick.
                tickCount++
                if (tickCount % POSITION_PERSIST_EVERY_TICKS == 0) {
                    persistQueueState(itemsMayHaveChanged = false)
                }
            }
            handler.postDelayed(this, TICK_MS)
        }
    }

    private val dspEqProcessor = DspEqAudioProcessor()
    private lateinit var fftProcessor: FftAudioProcessor

    private var lockArmed = false
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val player = mediaSession?.player ?: return
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    // Put the player up now, so it is already there
                    // when the user turns the screen on.
                    cancelLockNotification()
                    // A video still loading counts as playing.
                    lockArmed = (player.isPlaying ||
                        (VideoSwitch.active && player.playWhenReady)) &&
                        lockVisualizerWanted()
                    if (lockArmed) {
                        lastLockLaunchMs = 0L
                        showLockScreenVisualizer(screenGoingOff = true)
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    if (lockArmed && player.playWhenReady &&
                        lockVisualizerWanted()) {
                        lockArmed = false
                        showLockScreenVisualizer()
                    }
                }
                Intent.ACTION_USER_PRESENT -> {
                    lockArmed = false
                    // A pending full-screen intent must not open
                    // the app after unlock.
                    cancelLockNotification()
                }
            }
        }
    }

    private fun cancelLockNotification() {
        getSystemService(NotificationManager::class.java)
            ?.cancel(LOCK_NOTIFICATION_ID)
    }

    /** Lock screen player allowed: its own toggle. */
    private fun lockVisualizerWanted(): Boolean {
        // The lock screen is a player, so it has its own switch only;
        // the visualizer setting just controls the wave drawn on it.
        // A playing video always moves to the lock screen.
        return VideoSwitch.active || HibikiPrefs(this).lockVisualizerEnabled()
    }

    /**
     * Playback starting while the screen is already off (headset /
     * Bluetooth / widget play) must also bring up the lock
     * visualizer; previously only the screen-off-while-playing
     * event did, so starting music on a dark screen never showed it.
     */
    private fun maybeShowLockOnPlaybackStart() {
        val power = getSystemService(PowerManager::class.java)
        // Never wake the display: only show when user already woke it.
        if (power?.isInteractive != true) return
        val keyguard = getSystemService(android.app.KeyguardManager::class.java)
        if (keyguard?.isKeyguardLocked != true) return
        if (lockVisualizerWanted()) showLockScreenVisualizer()
    }

    override fun onCreate() {
        super.onCreate()
        EqualizerManager.init(this)
        VisualizerSettingsStore.init(this)
        FloatingVisualizer.init(this)
        fftProcessor = FftAudioProcessor(this)

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    // DSP EQ first, FFT tap second, so the visualizer
                    // shows the EQ'd audio the user actually hears.
                    .setAudioProcessors(arrayOf(dspEqProcessor, fftProcessor))
                    .build()
            }
        }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true // handle audio focus
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            // Online audio is fetched in short ranges (see
            // ChunkedStreamDataSource); local files are unaffected.
            .setMediaSourceFactory(
                VideoMergeSourceFactory(
                    androidx.media3.exoplayer.source.DefaultMediaSourceFactory(
                    androidx.media3.datasource.DefaultDataSource.Factory(
                        this,
                        ChunkedStreamDataSource.Factory(
                            androidx.media3.datasource.DefaultHttpDataSource.Factory()
                                .setAllowCrossProtocolRedirects(true)
                        )
                    )
                )
                )
            )
            // Start after half a second of audio; keep 30 s behind
            // so skipping back needs no reload.
            .setLoadControl(
                androidx.media3.exoplayer.DefaultLoadControl.Builder()
                    .setBufferDurationsMs(30_000, 120_000, 500, 1_500)
                    .setBackBuffer(30_000, true)
                    .build()
            )
            .build()

        VideoSwitch.bind(player)
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                VideoSwitch.sync()
            }
            override fun onTimelineChanged(
                timeline: androidx.media3.common.Timeline,
                reason: Int
            ) {
                VideoSwitch.sync()
            }
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                VideoSwitch.onVideoSize(
                    videoSize.width, videoSize.height, videoSize.pixelWidthHeightRatio
                )
            }
        })

        // Temporary speed check: how long the audio took to load.
        player.addListener(object : androidx.media3.common.Player.Listener {
            private var startMs = 0L
            override fun onMediaItemTransition(
                item: androidx.media3.common.MediaItem?, reason: Int
            ) {
                val online = item?.localConfiguration?.uri?.scheme?.startsWith("http") == true
                startMs = if (online) android.os.SystemClock.elapsedRealtime() else 0L
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state != androidx.media3.common.Player.STATE_READY || startMs == 0L) return
                val ms = android.os.SystemClock.elapsedRealtime() - startMs
                startMs = 0L
                android.widget.Toast.makeText(
                    this@PlaybackService, "Audio ${ms / 100 / 10.0}s",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        })

        // The 10-band EQ / bass / loudness run as DSP in the PCM
        // pipeline above (audiofx Equalizer had no audible effect on
        // this phone), so they need no session and work immediately.
        // attach() now only wires the audiofx Virtualizer, which does
        // need the real session id - generated once playback creates
        // its AudioTrack - so it is (re)attached from the listener
        // below; attach() ignores 0/unset ids.
        EqualizerManager.attach(player.audioSessionId)

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                EqualizerManager.attach(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    consecutivePlayerErrors = 0
                    maybeShowLockOnPlaybackStart()
                }
                // Belt and braces: session may already exist by now.
                if (isPlaying) EqualizerManager.attach(player.audioSessionId)
                if (!isPlaying) VisualizerBus.clear()
                FloatingVisualizer.setPlaying(isPlaying)
                HibikiTileService.requestUpdate(this@PlaybackService)
                HibikiWidgets.refreshAll(this@PlaybackService)
                // Pause captures the exact resume position; play
                // refreshes index/shuffle/repeat alongside it.
                persistQueueState(itemsMayHaveChanged = false)
            }

            override fun onTimelineChanged(
                timeline: androidx.media3.common.Timeline,
                reason: Int
            ) {
                // Queue set / added to / removed from / moved, whoever
                // did it (UI playQueue, play-next, widget restore).
                persistQueueState(itemsMayHaveChanged = true)
            }

            override fun onShuffleModeEnabledChanged(
                shuffleModeEnabled: Boolean
            ) {
                persistQueueState(itemsMayHaveChanged = false)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                persistQueueState(itemsMayHaveChanged = false)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    // READY only means prepared, not played: a
                    // broken song can reach READY and then error,
                    // so READY must not reset the error-skip cap
                    // (that let READY-then-error queues loop past
                    // the cap forever). Actual playback
                    // (onIsPlayingChanged) and natural advance
                    // (AUTO/REPEAT transition) reset it instead.
                    EqualizerManager.attach(player.audioSessionId)
                }
                if (playbackState == Player.STATE_ENDED &&
                    HibikiPrefs(this@PlaybackService).sleepAtEndOfSong()
                ) {
                    // End-of-song timer on the last queue item: the
                    // queue ended, so the timer has done its job.
                    clearSleepEndOfSong()
                }
            }

            override fun onPlayWhenReadyChanged(
                playWhenReady: Boolean,
                reason: Int
            ) {
                if (!playWhenReady &&
                    reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM &&
                    HibikiPrefs(this@PlaybackService).sleepAtEndOfSong()
                ) {
                    // Pause-at-end fired: clear the persisted flag so
                    // resuming plays the next song normally. The UI
                    // state re-syncs from prefs on its ticker.
                    clearSleepEndOfSong()
                    HibikiWidgets.refreshAll(this@PlaybackService)
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                // A seek jumps the progress bar; re-render widgets now
                // instead of waiting for the next 2s progress tick.
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    HibikiWidgets.refreshAll(this@PlaybackService)
                    persistQueueState(itemsMayHaveChanged = false)
                }
            }

            override fun onPlayerError(
                error: androidx.media3.common.PlaybackException
            ) {
                // A failed video goes back to audio at the same spot.
                if (VideoSwitch.isPlayingVideo()) {
                    VideoSwitch.stop()
                    player.prepare()
                    android.widget.Toast.makeText(
                        this@PlaybackService, "Video could not play, back to audio",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    return
                }
                // Deleted/corrupt/permission-lost song: skip it
                // instead of stalling the queue in error state.
                // Cap consecutive skips so an all-broken queue
                // pauses instead of looping forever.
                consecutivePlayerErrors++
                val wasPlaying = player.playWhenReady
                // Skip to the next item (the old behaviour), used
                // only when the in-place retry below cannot save
                // this item.
                fun skipToNext() {
                    if (player.hasNextMediaItem() &&
                        consecutivePlayerErrors <= player.mediaItemCount
                    ) {
                        // Mark before seeking: the resulting transition
                        // must re-arm (not cancel) end-of-song sleep.
                        errorSkipInProgress = true
                        player.seekToNextMediaItem()
                        player.prepare()
                        // Only resume if it was playing: a paused
                        // restore hitting a deleted file must not
                        // suddenly start audible playback.
                        if (wasPlaying) player.play() else player.pause()
                    } else {
                        // No skip, so no media-item transition is
                        // coming to clear this: a stale flag would
                        // make the next manual transition look like
                        // an error skip (sleep timer re-armed instead
                        // of cancelled). Clear it here.
                        errorSkipInProgress = false
                        player.pause()
                    }
                }
                // 0.5.39 — IN-PLACE RETRY (Metrolist's
                // reportPlaybackFailure + refresh): an Online
                // item whose stream URL just failed (dead /
                // expired / 403 URL from the resolver race) is
                // re-resolved ONCE, in place, with the client
                // that produced the dead URL excluded — the
                // player then plays the SAME song instead of
                // silently moving on to another one. This is
                // the fix for "tapped song doesn't play, but
                // pressing Next plays it": Next worked because
                // it re-resolved; now the retry happens
                // automatically, in place, and the tapped song
                // stays the current song. A downloaded / device
                // file, or a second failure on the same item,
                // skips as before — a broken file must never
                // retry forever.
                val erroring = player.currentMediaItem
                val erroringId = erroring?.mediaId
                val erroringIndex = player.currentMediaItemIndex
                // Where the listener was (or had just sought to).
                val erroringPosition = player.currentPosition
                val onlineVideoId = erroringId?.toLongOrNull()
                    ?.takeIf { OnlineId.isOnlineId(it) }
                    ?.let { OnlineTrackRegistry.trackForId(it)?.videoId }
                if (onlineVideoId != null && retryingMediaId != erroringId) {
                    retryingMediaId = erroringId
                    // Tell the resolver the URL died: evict the
                    // cached URL and exclude its client, so the
                    // re-resolve below cannot hand back the
                    // same dead URL.
                    InnertubeClient.reportPlaybackFailure(onlineVideoId)
                    retryScope.launch {
                        // Bounded: the old 6 s cap was shorter
                        // than a single slow resolve (a healthy
                        // one lands in <1 s, a slow one can take
                        // 30 s), so the retry almost always
                        // expired and the player skipped to the
                        // next song — the user saw "my tap
                        // didn't play, something else played".
                        // 0.5.40: 30 s (Metrolist's refresh uses
                        // the full resolve timeout); a retry that
                        // still cannot answer falls through to
                        // the skip below instead of leaving the
                        // player paused in error state.
                        // 0.5.41: the resolve can still throw
                        // (auth / sts read, a cancelled flight) —
                        // an uncaught throw here kills the service
                        // process, i.e. the app, mid-playback. A
                        // failed retry falls through to the skip
                        // below instead.
                        val stream = try {
                            withTimeoutOrNull(30_000) {
                                InnertubeClient.streamUrl(
                                    onlineVideoId,
                                    OnlineAuthStore.current(),
                                    OnlineStsStore.currentOrFallback()
                                )
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            null
                        }
                        // ExoPlayer may only be touched on the main
                        // thread, reads included, so the checks and
                        // the swap both run inside this post.
                        handler.post {
                            val p = exoPlayer ?: return@post
                            // The user may have skipped or tapped
                            // another song while the retry ran.
                            if (p.currentMediaItem?.mediaId != erroringId ||
                                p.currentMediaItemIndex != erroringIndex
                            ) return@post
                            if (stream == null) {
                                // Retry failed too: skip.
                                skipToNext()
                                return@post
                            }
                            val replacement = erroring.buildUpon()
                                .setUri(android.net.Uri.parse(stream.url))
                                .build()
                            // Read before the swap: the user may have
                            // sought again while the retry ran.
                            val resumeAt = p.currentPosition
                                .takeIf { it > 0L } ?: erroringPosition
                            p.replaceMediaItem(erroringIndex, replacement)
                            p.seekTo(erroringIndex, resumeAt)
                            p.prepare()
                            if (wasPlaying) p.play() else p.pause()
                            consecutivePlayerErrors = 0
                            HibikiWidgets.refreshAll(this@PlaybackService)
                        }
                    }
                    HibikiWidgets.refreshAll(this@PlaybackService)
                    return
                }
                skipToNext()
                HibikiWidgets.refreshAll(this@PlaybackService)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // 0.5.41: remember what is playing for the crash
                // report (CrashReporter): if the app dies on the
                // next track, the next launch can say which song.
                CrashReporter.playingInfo = mediaItem?.let {
                    val title = it.mediaMetadata.title?.toString().orEmpty()
                    val artist = it.mediaMetadata.artist?.toString().orEmpty()
                    listOf(title, artist).filter { s -> s.isNotBlank() }
                        .joinToString(" — ").takeIf { s -> s.isNotBlank() }
                }
                // A retry belongs to one item only: once playback
                // has moved to a different item, that item may
                // retry again if it fails later.
                if (mediaItem?.mediaId != retryingMediaId) retryingMediaId = null
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
                ) {
                    // Natural advance: previous errors (if any) were
                    // not consecutive with whatever comes next. An
                    // error skip arrives as SEEK and does not reset.
                    consecutivePlayerErrors = 0
                }
                onSleepTimerTransition(mediaItem, reason)
                HibikiTileService.requestUpdate(this@PlaybackService)
                HibikiWidgets.refreshAll(this@PlaybackService)
                // New current index; itemsMayHaveChanged also covers
                // a playlist replacement whose timeline callback has
                // not run yet (the signature check keeps it cheap).
                persistQueueState(itemsMayHaveChanged = true)
            }
        })

        exoPlayer = player
        mediaSession = MediaSession.Builder(this, player)
            .setCallback(sessionCallback)
            .build()
        registerReceiver(screenOffReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        restoreSleepTimer()
        handler.postDelayed(serviceTick, TICK_MS)
    }

    /**
     * Restore a persisted sleep timer on service create: an already
     * expired timed deadline is cleared (nothing to pause yet), a
     * future one is left for the poll, and an armed end-of-song timer
     * re-arms pause-at-end-of-media-items.
     */
    private fun restoreSleepTimer() {
        val prefs = HibikiPrefs(this)
        val endsAt = prefs.sleepEndsAtMs()
        if (endsAt in 1..System.currentTimeMillis()) {
            prefs.setSleepEndsAtMs(0L)
        }
        pollSleepTimer()
    }

    /**
     * Persist the live queue + playback state for widget restore
     * after process death. The item list (JSON) is rewritten only
     * when the queue signature changes or the current song moved
     * outside the persisted window; index / position / shuffle /
     * repeat / current-favorite are cheap primitives saved on every
     * call. Calls before any queue was loaded in this service
     * instance are no-ops, so a fresh service (e.g. a widget refresh
     * connecting after process death) never wipes the saved queue
     * before the widget gets to restore it. A queue that becomes
     * empty while the service is alive does clear the saved copy.
     *
     * Very large queues (whole-library play) are windowed to
     * [MAX_PERSISTED_QUEUE_ITEMS] songs around the current one so
     * the prefs JSON stays bounded; next/previous around the resume
     * point still work, songs far outside the window are dropped
     * from the restored queue. The saved index is relative to the
     * window, matching HibikiPrefs.loadPersistedQueue().
     */
    private fun persistQueueState(itemsMayHaveChanged: Boolean) {
        val player = exoPlayer ?: return
        val prefs = HibikiPrefs(this)
        if (player.mediaItemCount == 0) {
            if (hadQueue) {
                hadQueue = false
                persistedQueueSignature = null
                persistedWindowStart = 0
                persistedWindowSize = 0
                prefs.clearPersistedQueue()
            }
            return
        }
        hadQueue = true
        val count = player.mediaItemCount
        val index = player.currentMediaItemIndex.coerceIn(0, count - 1)
        val inWindow = persistedWindowSize > 0 &&
            index >= persistedWindowStart &&
            index < persistedWindowStart + persistedWindowSize
        if (itemsMayHaveChanged || !inWindow) {
            // Rolling signature over id + URI: cheap change check so
            // timeline noise (prepare, buffering) does not rewrite
            // the JSON. Metadata-only changes keep the old copy,
            // which is fine for restore purposes.
            var signature = count.toLong()
            var restorable = true
            for (i in 0 until count) {
                val item = player.getMediaItemAt(i)
                val uri = item.localConfiguration?.uri?.toString()
                if (uri.isNullOrBlank()) {
                    // No playable URI (never happens for queues built
                    // by PlayerController / widget restore): persisting
                    // a partial list would shift every index, so keep
                    // the previous saved queue untouched instead.
                    restorable = false
                    break
                }
                signature = signature * 31 + item.mediaId.hashCode()
                signature = signature * 31 + uri.hashCode()
            }
            if (!restorable) return
            if (signature != persistedQueueSignature || !inWindow) {
                val windowSize = minOf(count, MAX_PERSISTED_QUEUE_ITEMS)
                val windowStart = (index - windowSize / 2)
                    .coerceIn(0, count - windowSize)
                val items = (windowStart until windowStart + windowSize)
                    .map { i ->
                        val item = player.getMediaItemAt(i)
                        val metadata = item.mediaMetadata
                        PersistedQueueItem(
                            mediaId = item.mediaId,
                            // Checked non-blank in the signature pass.
                            uri = metadata.extras
                                ?.getString("hibiki_original_uri")
                                ?: item.localConfiguration?.uri
                                    ?.toString() ?: "",
                            title = metadata.title?.toString()
                                ?.takeIf { it.isNotBlank() }
                                ?: "Unknown title",
                            artist = metadata.artist?.toString() ?: "",
                            album = metadata.albumTitle?.toString() ?: "",
                            durationMs = if (i == index) {
                                player.duration.takeIf { it > 0 }
                                    ?: metadata.durationMs ?: 0L
                            } else {
                                metadata.durationMs ?: 0L
                            },
                            artworkUri = metadata.artworkUri?.toString()
                        )
                    }
                prefs.savePersistedQueueItems(items)
                persistedQueueSignature = signature
                persistedWindowStart = windowStart
                persistedWindowSize = windowSize
            }
        }
        val currentSongId =
            player.currentMediaItem?.mediaId?.toLongOrNull()
        prefs.savePersistedQueueState(
            currentIndex = index - persistedWindowStart,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            currentIsFavorite = currentSongId != null &&
                currentSongId in prefs.favorites()
        )
    }

    /**
     * Sleep timer poll (every [TICK_MS]): fire an expired timed
     * timer, and keep pause-at-end-of-media-items in sync with the
     * persisted end-of-song flag (arm on set, disarm on cancel).
     */
    private fun pollSleepTimer() {
        val player = exoPlayer ?: return
        val prefs = HibikiPrefs(this)
        val endsAt = prefs.sleepEndsAtMs()
        if (endsAt > 0L && System.currentTimeMillis() >= endsAt) {
            prefs.setSleepEndsAtMs(0L)
            player.pause()
            HibikiWidgets.refreshAll(this@PlaybackService)
        }
        val armed = prefs.sleepAtEndOfSong()
        if (armed && prefs.sleepEndSongId() == -1L) {
            // Armed before a song was known: adopt the current one.
            player.currentMediaItem?.mediaId?.toLongOrNull()?.let {
                prefs.setSleepEndSongId(it)
            }
        }
        if (armed != pauseAtEndArmed) {
            pauseAtEndArmed = armed
            player.setPauseAtEndOfMediaItems(armed)
        }
    }

    /** Clear the end-of-song flag and disarm pause-at-end. */
    private fun clearSleepEndOfSong() {
        HibikiPrefs(this).clearSleepTimer()
        if (pauseAtEndArmed) {
            pauseAtEndArmed = false
            exoPlayer?.setPauseAtEndOfMediaItems(false)
        }
    }

    /**
     * End-of-song sleep timer vs media item transitions. Normally
     * pause-at-end stops playback before any transition; these cases
     * cover the gaps (armed less than one poll before the song ended,
     * manual skips, a new queue replacing the armed song).
     */
    private fun onSleepTimerTransition(mediaItem: MediaItem?, reason: Int) {
        val prefs = HibikiPrefs(this)
        if (errorSkipInProgress) {
            errorSkipInProgress = false
            // The armed song was broken and got skipped: keep the
            // timer and re-arm it on the song we landed on, so it
            // pauses at the end of that one instead of cancelling.
            if (prefs.sleepAtEndOfSong()) {
                mediaItem?.mediaId?.toLongOrNull()?.let {
                    prefs.setSleepEndSongId(it)
                }
            }
            return
        }
        if (!prefs.sleepAtEndOfSong()) return
        when (reason) {
            // Song finished on its own (or repeat-one looped) before
            // pause-at-end was armed: pause here instead.
            Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
            Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> {
                clearSleepEndOfSong()
                exoPlayer?.pause()
            }
            // Manual skip to another song: the user chose to keep
            // listening, so disarm. Seeking within / back to the
            // armed song keeps the timer.
            Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> {
                val id = mediaItem?.mediaId?.toLongOrNull()
                if (id == null || id != prefs.sleepEndSongId()) {
                    clearSleepEndOfSong()
                }
            }
            // A new playlist replaced the armed song: disarm.
            // Widget queue-restore also lands here, but it restores
            // the same armed song, so keep the timer then.
            Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED -> {
                val id = mediaItem?.mediaId?.toLongOrNull()
                if (id == null || id != prefs.sleepEndSongId()) {
                    clearSleepEndOfSong()
                }
            }
            else -> Unit
        }
    }

    private fun showLockScreenVisualizer(screenGoingOff: Boolean = false) {
        // With the screen on, only show over a locked phone. At screen
        // off the keyguard may not be locked yet (lock delay).
        if (!screenGoingOff) {
            val power = getSystemService(PowerManager::class.java)
            if (power?.isInteractive != true) return
            val keyguard = getSystemService(android.app.KeyguardManager::class.java)
            if (keyguard?.isKeyguardLocked != true) return
        }
        // Screen-off broadcast + playback-start can race; one
        // launch per few seconds is plenty.
        val now = System.currentTimeMillis()
        if (now - lastLockLaunchMs < 3_000L) return
        lastLockLaunchMs = now
        val intent = Intent(this, LockScreenActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
        val manager = getSystemService(NotificationManager::class.java)
        // Before Android 14 the FSI permission is auto-granted;
        // on 14+ it must be granted by the user (Settings toggle
        // offers the grant screen). Use FSI in both cases.
        val canFullScreen = Build.VERSION.SDK_INT <
            Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            manager.canUseFullScreenIntent()
        // "Display over other apps" allows a direct start from the
        // background, which is the reliable path on most phones.
        val canOverlay = android.provider.Settings.canDrawOverlays(this)
        if (canOverlay || !canFullScreen) {
            // Single launch path: direct start only. Works on some
            // OEMs / when background-launch exempt; if blocked, the
            // visualizer simply does not appear and music plays on.
            try {
                startActivity(intent)
            } catch (e: Exception) {
                // Blocked by background-activity-launch rules.
            }
            return
        }
        // Single launch path: silent full-screen intent only (no
        // direct start, so the activity cannot launch twice). The
        // channel is high importance because Android only honours a
        // full-screen intent from a high-importance notification, but
        // it makes no sound and does not vibrate. A fresh channel id
        // is used because channel sound/vibration cannot be changed
        // after creation on devices that already have the old one.
        try {
            manager.createNotificationChannel(
                NotificationChannel(
                    LOCK_CHANNEL_ID,
                    "Lock screen visualizer",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                }
            )
            val pendingIntent = PendingIntent.getActivity(
                this,
                2001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(this, LOCK_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Hibiki")
                .setContentText("Now playing")
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setFullScreenIntent(pendingIntent, true)
                .setSound(null)
                .setVibrate(null)
                .setAutoCancel(true)
                .setTimeoutAfter(10_000)
                .build()
            manager.notify(LOCK_NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            // Notification permission / FSI restriction: music keeps
            // playing, the visualizer simply does not appear.
        }
    }

    /**
     * Playback resumption: after process death, a headset /
     * Bluetooth media-button play (or the system media controls)
     * reaches a fresh service with an empty queue. Returning the
     * persisted queue here lets Media3 prepare it and start
     * playback at the saved song/position instead of doing
     * nothing. Shuffle/repeat are re-applied to the player first.
     */
    private val sessionCallback = object : MediaSession.Callback {
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val player = mediaSession.player
            if (player.mediaItemCount > 0) {
                // Queue already live: resume it as-is.
                val items = (0 until player.mediaItemCount).map {
                    player.getMediaItemAt(it)
                }
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(
                        items,
                        player.currentMediaItemIndex
                            .coerceIn(0, items.lastIndex),
                        player.currentPosition.coerceAtLeast(0L)
                    )
                )
            }
            val persisted = HibikiPrefs(this@PlaybackService)
                .loadPersistedQueue()
            if (persisted == null || persisted.items.isEmpty()) {
                return Futures.immediateFailedFuture(
                    UnsupportedOperationException(
                        "No persisted queue to resume"
                    )
                )
            }
            val items = persisted.items.map { item ->
                MediaItem.Builder()
                    .setMediaId(item.mediaId)
                    .setUri(android.net.Uri.parse(item.uri))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(item.title)
                            .setArtist(item.artist)
                            .setAlbumTitle(item.album)
                            .setDurationMs(
                                item.durationMs.takeIf { it > 0L }
                            )
                            .setArtworkUri(
                                item.artworkUri
                                    ?.takeUnless {
                                        it.endsWith("/albumart/0")
                                    }
                                    ?.let { android.net.Uri.parse(it) }
                            )
                            .build()
                    )
                    .build()
            }
            val index = persisted.currentIndex
                .coerceIn(0, items.lastIndex)
            val duration = persisted.items[index].durationMs
            val position = if (duration > 0L &&
                persisted.positionMs >= duration - 1000L
            ) 0L else persisted.positionMs.coerceAtLeast(0L)
            player.shuffleModeEnabled = persisted.shuffleEnabled
            player.repeatMode = persisted.repeatMode
            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(
                    items, index, position
                )
            )
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Swipe-away may be the last chance before process death:
        // save the exact resume point first.
        persistQueueState(itemsMayHaveChanged = false)
        val player = mediaSession?.player
        // Keep the session (and its QS / notification controls)
        // alive while a queue exists, even paused: stopping here
        // left a stale QS tile whose play button did nothing
        // after the app was closed / backgrounded. Only stop
        // when there is nothing to resume.
        if (player == null || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        // Final resume point while the player is still readable.
        // The persisted queue itself is deliberately kept: widget
        // play/next/previous restores it into the next service.
        persistQueueState(itemsMayHaveChanged = false)
        handler.removeCallbacks(serviceTick)
        retryScope.cancel()
        // The persisted sleep timer is deliberately left in prefs:
        // restoreSleepTimer() picks it up on the next service create.
        exoPlayer = null
        VideoSwitch.unbind()
        pauseAtEndArmed = false
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (e: Exception) {
            // Already unregistered.
        }
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        FloatingVisualizer.setPlaying(false)
        FloatingVisualizer.hide()
        EqualizerManager.detach()
        VisualizerBus.clear()
        super.onDestroy()
    }

    companion object {
        // New id vs the old audible channel: channel sound/vibration
        // settings are immutable after creation.
        private const val LOCK_CHANNEL_ID = "hibiki_lock_visualizer_silent"
        private const val LOCK_NOTIFICATION_ID = 2001
        private const val TICK_MS = 2_000L

        /** Persist position every Nth 2s tick while playing (~10s). */
        private const val POSITION_PERSIST_EVERY_TICKS = 5

        /**
         * Cap on persisted queue items; larger queues persist a
         * window around the current song (see persistQueueState).
         */
        private const val MAX_PERSISTED_QUEUE_ITEMS = 1000

        fun sessionToken(context: Context): SessionToken {
            return SessionToken(
                context,
                ComponentName(context, PlaybackService::class.java)
            )
        }
    }
}
