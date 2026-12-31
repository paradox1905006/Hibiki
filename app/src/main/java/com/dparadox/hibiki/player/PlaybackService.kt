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
import com.dparadox.hibiki.data.JioSaavnFallback
import com.dparadox.hibiki.data.OnlineAuthStore
import com.dparadox.hibiki.data.OnlineId
import com.dparadox.hibiki.data.OnlineStsStore
import com.dparadox.hibiki.data.OnlineTrackRegistry
import com.dparadox.hibiki.data.PersistedQueueItem
import com.dparadox.hibiki.data.StatsStore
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
    /** In-place re-resolve attempts spent on [retryingMediaId]. */
    private var retryAttempts = 0
    /** True while an in-place re-resolve is running. */
    private var streamRetryInFlight = false
    /**
     * MediaId whose JioSaavn last-resort fallback (0.5.74)
     * was already tried this visit, so a failing fallback
     * stream can never loop fallback -> fail -> fallback.
     * Cleared on item change and after sustained playing.
     */
    private var jioSaavnTriedMediaId: String? = null
    /** Buffering watchdog (0.5.65): when buffering started. */
    private var bufferingSinceMs = 0L
    private var bufferingMediaId: String? = null
    private var bufferingPositionMs = 0L
    /** Last buffered position seen by the watchdog (0.5.72). */
    private var bufferingBufferedMs = 0L
    /** Elapsed-realtime start of the current unbroken playing run. */
    private var sustainedPlayStartMs = 0L
    /** Song whose stream cache is currently kept (0.5.60). */
    private var cachedSongId: String? = null
    /** Last service tick, for stats elapsed time. */
    private var lastTickElapsedMs = 0L
    /**
     * Stats genuine-play counting (0.5.74): a play is counted
     * only after the song actually plays for a few seconds,
     * never on resolve/retry/swap. The old transition-time
     * count also de-duped every playlist-changed transition
     * of the same id forever, so replaying a song later
     * never counted again (every song stuck at "1 plays").
     */
    private var pendingPlayMediaId: String? = null
    private var pendingPlayTitle = ""
    private var pendingPlayArtist = ""
    private var pendingPlayMs = 0L
    private var pendingPlayThresholdMs = 10_000L
    /**
     * 0.5.60 auto-pause guard: true while a focus-loss pause may
     * still auto-resume; any user pause cancels it.
     */
    private var focusLossResumeArmed = false
    private val focusLossResumeCheck = Runnable {
        if (!focusLossResumeArmed) return@Runnable
        focusLossResumeArmed = false
        val player = exoPlayer ?: return@Runnable
        if (player.playWhenReady || player.mediaItemCount == 0) return@Runnable
        val audio = getSystemService(android.media.AudioManager::class.java)
        // Resume only when nothing else is using audio now: another
        // app playing music, or a call in progress, keeps the pause.
        val busy = audio?.isMusicActive == true ||
            (audio?.mode ?: android.media.AudioManager.MODE_NORMAL) !=
                android.media.AudioManager.MODE_NORMAL
        if (!busy) player.play()
    }
    private val retryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // Endless autoplay (0.5.77) bookkeeping: one fetch at a time,
    // seeded by the last queue item; videoIds already queued by
    // autoplay this session are not queued again.
    private var autoplayInFlight = false
    private var autoplaySeedMediaId: String? = null
    private var autoplayLastAttemptMs = 0L
    private val autoplayQueuedVideoIds = LinkedHashSet<String>()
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
            maybeAutoplay()
            // Stats (0.5.60): real elapsed playing time, split
            // audio/video and in-app/background inside StatsStore.
            val tickNow = android.os.SystemClock.elapsedRealtime()
            val tickDelta = if (lastTickElapsedMs > 0L) {
                tickNow - lastTickElapsedMs
            } else {
                0L
            }
            lastTickElapsedMs = tickNow
            val tickPlayer = exoPlayer
            if (tickPlayer != null && tickPlayer.isPlaying && tickDelta > 0L) {
                val item = tickPlayer.currentMediaItem
                // Genuine-play threshold reached: count once.
                if (pendingPlayMediaId != null &&
                    item?.mediaId == pendingPlayMediaId
                ) {
                    pendingPlayMs += tickDelta.coerceAtMost(10_000L)
                    if (pendingPlayMs >= pendingPlayThresholdMs) {
                        StatsStore.recordPlay(
                            pendingPlayMediaId!!,
                            pendingPlayTitle,
                            pendingPlayArtist
                        )
                        pendingPlayMediaId = null
                        pendingPlayMs = 0L
                    }
                }
                StatsStore.addPlaybackTick(
                    elapsedMs = tickDelta,
                    video = VideoSwitch.active,
                    songKey = item?.mediaId,
                    songTitle = item?.mediaMetadata?.title?.toString().orEmpty(),
                    songArtist = item?.mediaMetadata?.artist?.toString().orEmpty()
                )
            }
            // 0.5.61: the in-place retry budget is replenished
            // after 10 s of unbroken playing. Before this it was
            // spent once per song visit and never refilled, so a
            // song that had already survived a few seek failures
            // skipped to the next song on the next failure even
            // though each individual failure was recoverable.
            if (tickPlayer != null && tickPlayer.isPlaying) {
                if (sustainedPlayStartMs == 0L) {
                    sustainedPlayStartMs = tickNow
                } else if (tickNow - sustainedPlayStartMs >= 10_000L) {
                    retryAttempts = 0
                    jioSaavnTriedMediaId = null
                }
            } else {
                sustainedPlayStartMs = 0L
            }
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
            // Buffering watchdog (0.5.65): a dead/hanging media
            // URL can leave the player in STATE_BUFFERING at
            // 0:00 for minutes — the datasource retries below
            // the player, so onPlayerError never fires and the
            // song looks stuck loading forever. If an online
            // song buffers 20 s without the position moving,
            // treat it as a stream failure: re-resolve in
            // place with a different client, exactly like a
            // player error. Downloaded/device songs and a
            // user pause are never touched.
            val watchPlayer = exoPlayer
            if (watchPlayer != null &&
                watchPlayer.playbackState == Player.STATE_BUFFERING &&
                watchPlayer.playWhenReady &&
                !VideoSwitch.isPlayingVideo()
            ) {
                val watchId = watchPlayer.currentMediaItem?.mediaId
                val watchPos = watchPlayer.currentPosition
                val online = watchPlayer.currentMediaItem
                    ?.localConfiguration?.uri?.scheme
                    ?.startsWith("http") == true
                if (!online || watchId == null) {
                    bufferingSinceMs = 0L
                    bufferingMediaId = null
                    bufferingBufferedMs = 0L
                } else if (bufferingMediaId != watchId ||
                    watchPos > bufferingPositionMs + 1_000L ||
                    // 0.5.72: compare buffered against the last
                    // BUFFERED value, not the play position. The
                    // old check (buffered > position + 5s) was
                    // true on every tick whenever 5s+ was already
                    // buffered, so the watchdog timer reset
                    // forever and a stuck song never re-resolved.
                    watchPlayer.bufferedPosition > bufferingBufferedMs + 5_000L
                ) {
                    bufferingMediaId = watchId
                    bufferingPositionMs = watchPos
                    bufferingBufferedMs = watchPlayer.bufferedPosition
                    bufferingSinceMs = tickNow
                } else if (tickNow - bufferingSinceMs >= 12_000L &&
                    !streamRetryInFlight
                ) {
                    bufferingSinceMs = tickNow
                    com.dparadox.hibiki.data.AppLog.error(
                        "Player",
                        "Buffering watchdog: 12s without progress, " +
                            "re-resolving stream"
                    )
                    handleStreamFailure(watchPlayer)
                }
            } else {
                bufferingSinceMs = 0L
                bufferingMediaId = null
                bufferingBufferedMs = 0L
            }
            handler.postDelayed(this, TICK_MS)
        }
    }

    /**
     * A stream failed (player error, or the buffering
     * watchdog above): re-resolve online items in place,
     * skip anything else. Main thread only.
     */
    private fun handleStreamFailure(
        player: ExoPlayer,
        error: androidx.media3.common.PlaybackException? = null
    ) {
        // 0.5.66: log WHY the fetch/playback failed (error code
        // + cause chain, HTTP status when there is one) so the
        // Logs page shows the real reason instead of only
        // "re-resolve attempt 1".
        if (error != null) {
            val causes = generateSequence(error as Throwable) { it.cause }
                .take(4)
                .joinToString(" <- ") { cause ->
                    val http = (cause as? androidx.media3.datasource
                        .HttpDataSource.InvalidResponseCodeException)
                        ?.responseCode
                    cause.javaClass.simpleName +
                        (if (http != null) " HTTP $http" else "")
                }
            com.dparadox.hibiki.data.AppLog.error(
                "Player",
                "Playback error ${error.errorCodeName}: $causes"
            )
        }
        // A failure arriving while an in-place re-resolve is
        // already running must not spend another retry attempt
        // or queue a second swap (0.5.68).
        if (streamRetryInFlight) return
        consecutivePlayerErrors++
        val wasPlaying = player.playWhenReady
        val erroring = player.currentMediaItem
        val erroringId = erroring?.mediaId
        val erroringIndex = player.currentMediaItemIndex
        // Where the listener was (or had just sought to).
        val erroringPosition = player.currentPosition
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
                // Never leave a silent stuck spinner: when
                // every re-resolve is spent, say so plainly.
                android.widget.Toast.makeText(
                    this@PlaybackService,
                    "Couldn't load this song. Check your " +
                        "connection, then tap play to retry.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
        // 0.5.74 — JIOSAAVN LAST RESORT: every YouTube
        // client has failed (all re-resolves spent). Before
        // skipping, look for the same song on JioSaavn and
        // swap it in at the same position, same mediaId, so
        // queue / Up Next / lyrics / stats never notice.
        // Tried once per song visit; any failure here falls
        // through to the exact old toast + skip.
        fun attemptJioSaavnThenSkip() {
            val track = erroringId?.toLongOrNull()
                ?.takeIf { OnlineId.isOnlineId(it) }
                ?.let { OnlineTrackRegistry.trackForId(it) }
            if (track == null || erroring == null ||
                jioSaavnTriedMediaId == erroringId ||
                !HibikiPrefs(this@PlaybackService)
                    .jioSaavnFallbackEnabled()
            ) {
                if (player.hasNextMediaItem()) {
                    android.widget.Toast.makeText(
                        this@PlaybackService,
                        "Couldn't load this song, moving to next.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
                skipToNext()
                return
            }
            jioSaavnTriedMediaId = erroringId
            streamRetryInFlight = true
            com.dparadox.hibiki.data.AppLog.info(
                "JioSaavn",
                "YouTube fetch failed, trying JioSaavn " +
                    "fallback for ${track.title}"
            )
            retryScope.launch {
                val match = try {
                    withTimeoutOrNull(20_000) {
                        JioSaavnFallback.find(
                            track.title, track.artist,
                            track.durationMs
                        )
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                handler.post {
                    streamRetryInFlight = false
                    val p = exoPlayer ?: return@post
                    // User moved on while searching: never
                    // touch their new song.
                    if (p.currentMediaItem?.mediaId != erroringId ||
                        p.currentMediaItemIndex != erroringIndex
                    ) return@post
                    if (match == null) {
                        com.dparadox.hibiki.data.AppLog.error(
                            "JioSaavn",
                            "No confident match for " +
                                "${track.title}, skipping"
                        )
                        if (p.hasNextMediaItem()) {
                            android.widget.Toast.makeText(
                                this@PlaybackService,
                                "Couldn't load this song, " +
                                    "moving to next.",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                        skipToNext()
                        return@post
                    }
                    val newUri = android.net.Uri.parse(match.url)
                    val replacementBuilder = erroring.buildUpon()
                        .setUri(newUri)
                    val newKey = erroringId?.let {
                        streamCacheKey(it, newUri)
                    }
                    if (newKey != null) {
                        replacementBuilder.setCustomCacheKey(newKey)
                    }
                    val resumeAt = p.currentPosition
                        .takeIf { it > 0L } ?: erroringPosition
                    p.replaceMediaItem(
                        erroringIndex, replacementBuilder.build()
                    )
                    p.seekTo(erroringIndex, resumeAt)
                    p.prepare()
                    if (wasPlaying) p.play() else p.pause()
                    consecutivePlayerErrors = 0
                    // Fresh retry budget for the fallback
                    // stream itself; the tried-flag above
                    // still stops a fallback loop.
                    retryAttempts = 0
                    com.dparadox.hibiki.data.AppLog.success(
                        "JioSaavn",
                        "Playing from JioSaavn: ${match.title} " +
                            "by ${match.artist} " +
                            "(match ${match.score})"
                    )
                    showJioSaavnPopup()
                    HibikiWidgets.refreshAll(this@PlaybackService)
                }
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
        val onlineVideoId = erroringId?.toLongOrNull()
            ?.takeIf { OnlineId.isOnlineId(it) }
            ?.let { OnlineTrackRegistry.trackForId(it)?.videoId }
        // 0.5.60: up to three in-place re-resolves per
        // song visit, not one. A seek forward onto a dead
        // range used to spend the single retry, and the
        // next failure skipped the song; now the same
        // position is retried with a fresh URL first.
        if (retryingMediaId != erroringId) {
            retryingMediaId = erroringId
            retryAttempts = 0
        }
        if (onlineVideoId != null && retryAttempts < MAX_STREAM_RETRIES) {
            retryAttempts++
            // Tell the resolver the URL died: evict the
            // cached URL and exclude its client, so the
            // re-resolve below cannot hand back the
            // same dead URL.
            InnertubeClient.reportPlaybackFailure(onlineVideoId)
            val attempt = retryAttempts
            streamRetryInFlight = true
            com.dparadox.hibiki.data.AppLog.info(
                "Player",
                "Stream failed, re-resolve attempt $attempt of " +
                    "$MAX_STREAM_RETRIES"
            )
            retryScope.launch {
                // Brief back-off between attempts so a
                // flapping connection can settle.
                if (attempt > 1) {
                    kotlinx.coroutines.delay(1_500L * (attempt - 1))
                }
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
                // 0.5.68: a failed re-resolve no longer skips
                // the song on the spot (the mid-song pause ->
                // next-song symptom). Keep re-resolving in
                // place, same position, until the generous
                // retry budget is truly spent; each failure
                // evicts the cached URL and excludes its
                // client, so attempts use working clients.
                var stream: com.dparadox.hibiki.data.OnlineStream? = null
                var attemptNo = attempt
                while (stream == null && attemptNo <= MAX_STREAM_RETRIES) {
                    if (attemptNo > attempt) {
                        com.dparadox.hibiki.data.AppLog.info(
                            "Player",
                            "Stream failed, re-resolve attempt " +
                                "$attemptNo of $MAX_STREAM_RETRIES"
                        )
                        kotlinx.coroutines.delay(1_500L * (attemptNo - 1))
                        handler.post { retryAttempts = attemptNo }
                        InnertubeClient.reportPlaybackFailure(onlineVideoId)
                    }
                    stream = try {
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
                    attemptNo++
                }
                // ExoPlayer may only be touched on the main
                // thread, reads included, so the checks and
                // the swap both run inside this post.
                handler.post {
                    streamRetryInFlight = false
                    val p = exoPlayer ?: return@post
                    // The user may have skipped or tapped
                    // another song while the retry ran.
                    if (p.currentMediaItem?.mediaId != erroringId ||
                        p.currentMediaItemIndex != erroringIndex
                    ) return@post
                    if (stream == null) {
                        com.dparadox.hibiki.data.AppLog.error(
                            "Player",
                            "All $MAX_STREAM_RETRIES re-resolves " +
                                "failed"
                        )
                        attemptJioSaavnThenSkip()
                        return@post
                    }
                    // The fresh URL may be a different
                    // format than the dead one: its cache
                    // key must follow the new format, or
                    // cached ranges of the old file would
                    // be served as the new file (0.5.61).
                    val newUri = android.net.Uri.parse(stream.url)
                    val replacementBuilder = erroring.buildUpon()
                        .setUri(newUri)
                    val newKey = erroringId?.let {
                        streamCacheKey(it, newUri)
                    }
                    if (newKey != null) {
                        replacementBuilder.setCustomCacheKey(newKey)
                    }
                    val replacement = replacementBuilder.build()
                    // Read before the swap: the user may have
                    // sought again while the retry ran.
                    val resumeAt = p.currentPosition
                        .takeIf { it > 0L } ?: erroringPosition
                    p.replaceMediaItem(erroringIndex, replacement)
                    p.seekTo(erroringIndex, resumeAt)
                    p.prepare()
                    if (wasPlaying) p.play() else p.pause()
                    consecutivePlayerErrors = 0
                    com.dparadox.hibiki.data.AppLog.success(
                        "Player", "Re-resolve worked, playback resumed"
                    )
                    HibikiWidgets.refreshAll(this@PlaybackService)
                }
            }
            HibikiWidgets.refreshAll(this@PlaybackService)
            return
        }
        // Online item whose re-resolve budget is already
        // spent: JioSaavn last resort before the skip.
        // Device/downloaded files skip exactly as before.
        if (onlineVideoId != null) {
            attemptJioSaavnThenSkip()
        } else {
            skipToNext()
        }
        HibikiWidgets.refreshAll(this@PlaybackService)
    }

    /**
     * Bottom popup (0.5.74), shown ~3 s when the JioSaavn
     * fallback takes over a song YouTube could not fetch.
     */
    private fun showJioSaavnPopup() {
        val popup = android.widget.Toast.makeText(
            this,
            "This song couldn't be fetched from YouTube, " +
                "so we are playing it from JioSaavn",
            android.widget.Toast.LENGTH_LONG
        )
        popup.setGravity(
            android.view.Gravity.BOTTOM or
                android.view.Gravity.CENTER_HORIZONTAL,
            0, 180
        )
        popup.show()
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
        StatsStore.init(this)
        com.dparadox.hibiki.data.AppLog.init(this)
        StreamCache.init(this)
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
            // Streamed songs go through the temporary cache
            // (StreamCache): the loader fetches ahead while the
            // song plays and the fetched ranges are remembered
            // until the song ends, so seeking forward lands on
            // already-loaded audio. Chunk-by-chunk range fetching
            // is unchanged underneath; local files bypass the cache.
            .setMediaSourceFactory(
                VideoMergeSourceFactory(
                    androidx.media3.exoplayer.source.DefaultMediaSourceFactory(
                        StreamCache.dataSourceFactory(this)
                    ).setLoadErrorHandlingPolicy(
                        // 0.5.71: Media3's default policy RETRIES
                        // a 403 load with backoff — the chunk
                        // layer failed fast and blacklisted the
                        // client, but the loader kept re-opening
                        // the same dead URL at the same byte for
                        // minutes. A 4xx (except 408/429) is a
                        // dead URL: no loader retry, error goes
                        // straight to the in-place re-resolve.
                        object : androidx.media3.exoplayer.upstream
                            .DefaultLoadErrorHandlingPolicy() {
                            override fun getRetryDelayMsFor(
                                loadErrorInfo: androidx.media3.exoplayer
                                    .upstream.LoadErrorHandlingPolicy
                                    .LoadErrorInfo
                            ): Long {
                                val http = generateSequence(
                                    loadErrorInfo.exception as Throwable
                                ) { it.cause }.filterIsInstance<
                                    androidx.media3.datasource.HttpDataSource
                                        .InvalidResponseCodeException>()
                                    .firstOrNull()?.responseCode
                                if (http != null && http in 400..499 &&
                                    http != 408 && http != 429
                                ) {
                                    if (http == 403) {
                                        InnertubeClient
                                            .reportClientMedia403(
                                                loadErrorInfo.loadEventInfo
                                                    .dataSpec.uri
                                                    .getQueryParameter("c")
                                            )
                                    }
                                    return C.TIME_UNSET
                                }
                                return super.getRetryDelayMsFor(loadErrorInfo)
                            }
                        }
                    )
                )
            )
            // Start after half a second of audio. Load as far
            // ahead as possible while playing (up to 10 minutes,
            // capped by a 64 MB in-memory target so video cannot
            // balloon RAM; a normal song fits whole), and keep
            // 60 s behind so skipping back needs no reload.
            .setLoadControl(
                androidx.media3.exoplayer.DefaultLoadControl.Builder()
                    .setBufferDurationsMs(30_000, 600_000, 500, 1_500)
                    .setTargetBufferBytes(64 * 1024 * 1024)
                    // Time wins over the byte cap: keep loading
                    // ahead for the full 10 minutes so a seek
                    // forward lands on cached audio (0.5.61).
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .setBackBuffer(60_000, true)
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
                if (playbackState == Player.STATE_ENDED) {
                    // Song finished: its temporary cache goes too.
                    val endedSongId = cachedSongId
                    handler.postDelayed({
                        if (exoPlayer?.playbackState == Player.STATE_ENDED &&
                            cachedSongId == endedSongId
                        ) {
                            StreamCache.removeSong(endedSongId)
                        }
                    }, 1_000L)
                }
                if (playbackState == Player.STATE_ENDED) {
                    // Queue ran out before the prefetch landed (or
                    // it failed): one last autoplay attempt.
                    maybeAutoplay()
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
                // 0.5.60 auto-pause guard. ExoPlayer pauses on
                // permanent audio-focus loss and never resumes,
                // even when the interrupter was only momentary
                // (a short sound from another app classified as a
                // permanent loss): the song just stops and waits
                // for a manual resume. Arm one delayed check: if
                // nothing is using audio any more, resume. A user
                // pause, a headset unplug (becoming noisy) or
                // another app actually playing music never
                // auto-resumes.
                when {
                    playWhenReady -> {
                        focusLossResumeArmed = false
                        handler.removeCallbacks(focusLossResumeCheck)
                    }
                    reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> {
                        focusLossResumeArmed = true
                        handler.removeCallbacks(focusLossResumeCheck)
                        handler.postDelayed(focusLossResumeCheck, 4_000L)
                    }
                    else -> {
                        focusLossResumeArmed = false
                        handler.removeCallbacks(focusLossResumeCheck)
                    }
                }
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
                handleStreamFailure(player, error)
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
                if (mediaItem?.mediaId != retryingMediaId) {
                    retryingMediaId = null
                    retryAttempts = 0
                }
                if (mediaItem?.mediaId != jioSaavnTriedMediaId) {
                    jioSaavnTriedMediaId = null
                }
                // Temporary stream cache: leaving a song deletes
                // its cached ranges (delayed a little so the old
                // source has closed; re-checked so coming straight
                // back to the same song keeps its cache).
                val newSongId = mediaItem?.mediaId
                val oldSongId = cachedSongId
                if (oldSongId != null && oldSongId != newSongId) {
                    handler.postDelayed({
                        if (cachedSongId != oldSongId) {
                            StreamCache.removeSong(oldSongId)
                        }
                    }, 3_000L)
                }
                if (newSongId != null) cachedSongId = newSongId
                // Stats genuine play (0.5.74): arm a pending
                // count; the service tick counts it only after
                // real playing time. A same-id playlist change
                // (re-resolve swap, video swap) does not re-arm
                // unless playback restarted near zero (the user
                // replayed the song), so swaps never recount
                // and replays always can.
                val statsPlayer = exoPlayer
                if (mediaItem != null &&
                    statsPlayer?.playWhenReady == true
                ) {
                    val restarted = (statsPlayer.currentPosition) < 3_000L
                    val rearm = mediaItem.mediaId != pendingPlayMediaId &&
                        (reason !=
                            Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED ||
                            restarted)
                    if (rearm) {
                        pendingPlayMediaId = mediaItem.mediaId
                        pendingPlayTitle = mediaItem.mediaMetadata
                            .title?.toString().orEmpty()
                        pendingPlayArtist = mediaItem.mediaMetadata
                            .artist?.toString().orEmpty()
                        pendingPlayMs = 0L
                        val duration = statsPlayer.duration
                        pendingPlayThresholdMs = if (duration > 0L) {
                            minOf(10_000L, duration / 2)
                                .coerceAtLeast(2_000L)
                        } else {
                            10_000L
                        }
                    }
                } else if (mediaItem == null) {
                    pendingPlayMediaId = null
                    pendingPlayMs = 0L
                }
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
                ) {
                    // Natural advance: previous errors (if any) were
                    // not consecutive with whatever comes next. An
                    // error skip arrives as SEEK and does not reset.
                    consecutivePlayerErrors = 0
                }
                onSleepTimerTransition(mediaItem, reason)
                maybeAutoplay()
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
    /**
     * Endless autoplay (0.5.77): when the current song is the
     * last one in the queue (nothing after it), fetch related
     * songs from YouTube Music and append them, so playback
     * never stops until the user stops it. Runs in the service,
     * so it works with the UI gone / screen off.
     *
     * Repeat (one/all) and the end-of-song sleep timer win over
     * autoplay. A user pause wins too: nothing is fetched while
     * paused, and an ended queue the user paused is left alone.
     * If the user replaces or edits the queue while a fetch is
     * running, the fetch is abandoned - their queue wins.
     */
    private fun maybeAutoplay() {
        val player = exoPlayer ?: return
        if (autoplayInFlight) return
        val prefs = HibikiPrefs(this)
        if (!prefs.autoplayEnabled()) return
        if (player.repeatMode != Player.REPEAT_MODE_OFF) return
        if (prefs.sleepAtEndOfSong()) return
        if (!player.playWhenReady) return
        if (player.mediaItemCount == 0) return
        val ended = player.playbackState == Player.STATE_ENDED
        if (!ended && player.hasNextMediaItem()) return
        val seed = player.currentMediaItem ?: return
        val seedMediaId = seed.mediaId
        val now = System.currentTimeMillis()
        // One fetch per seed song per minute: a failed/empty
        // fetch (offline, no related) retries after 60 s instead
        // of never, and a successful one is not repeated while
        // its appended songs are still queued (hasNext above).
        if (seedMediaId == autoplaySeedMediaId &&
            now - autoplayLastAttemptMs < 60_000L
        ) {
            return
        }
        autoplaySeedMediaId = seedMediaId
        autoplayLastAttemptMs = now
        autoplayInFlight = true
        val queueIdsAtStart = (0 until player.mediaItemCount).map {
            player.getMediaItemAt(it).mediaId
        }
        val seedTitle = seed.mediaMetadata.title?.toString().orEmpty()
        val seedArtist = seed.mediaMetadata.artist?.toString().orEmpty()
        retryScope.launch {
            try {
                // Let the seed song's own first fetch win the
                // network; related songs are not urgent yet.
                if (!ended) kotlinx.coroutines.delay(4_000L)
                val auth = OnlineAuthStore.current()
                val seedVideoId = seedMediaId.toLongOrNull()
                    ?.takeIf { OnlineId.isOnlineId(it) }
                    ?.let { OnlineTrackRegistry.trackForId(it)?.videoId }
                    ?: run {
                        // Device song: find it on YouTube Music
                        // first, then take its related songs.
                        val query = listOf(seedTitle, seedArtist)
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                        if (query.isBlank()) {
                            null
                        } else {
                            // Strict match only (0.5.78): the
                            // first search hit can be a cover /
                            // karaoke / different artist, and
                            // queueing its relatives is worse
                            // than not autoplaying at all.
                            fun norm(v: String) = v.lowercase()
                                .filter { it.isLetterOrDigit() }
                            val wantTitle = norm(seedTitle)
                            val wantArtist = norm(seedArtist)
                            InnertubeClient.search(query, auth)
                                .firstOrNull { hit ->
                                    val t = norm(hit.title)
                                    val a = norm(hit.artist)
                                    wantTitle.isNotEmpty() &&
                                        (t == wantTitle ||
                                            t.contains(wantTitle) ||
                                            wantTitle.contains(t)) &&
                                        (wantArtist.isEmpty() ||
                                            a.contains(wantArtist) ||
                                            wantArtist.contains(a))
                                }?.videoId
                        }
                    }
                if (seedVideoId == null) return@launch
                // Never queue a song already in the user's
                // queue (0.5.78), not just ones autoplay added.
                val queuedVideoIds = queueIdsAtStart.mapNotNull { id ->
                    id.toLongOrNull()
                        ?.takeIf { OnlineId.isOnlineId(it) }
                        ?.let { OnlineTrackRegistry.trackForId(it)?.videoId }
                }.toSet()
                val related = InnertubeClient.relatedTracks(
                    seedVideoId, auth
                ).filter {
                    it.videoId != seedVideoId &&
                        it.videoId !in autoplayQueuedVideoIds &&
                        it.videoId !in queuedVideoIds
                }
                if (related.isEmpty()) return@launch
                var appended = 0
                for (candidate in related) {
                    if (appended >= AUTOPLAY_BATCH) break
                    val stream = try {
                        withTimeoutOrNull(30_000) {
                            InnertubeClient.streamUrl(
                                candidate.videoId, auth,
                                OnlineStsStore.currentOrFallback()
                            )
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    } ?: continue
                    // Append on the main thread, re-checking that
                    // the user's queue is still the one we seeded
                    // from (prefix unchanged) and still ends here.
                    val didAppend = kotlinx.coroutines.suspendCancellableCoroutine<Boolean> { cont ->
                        handler.post {
                            val p = exoPlayer
                            val ok = p != null &&
                                p.repeatMode == Player.REPEAT_MODE_OFF &&
                                HibikiPrefs(this@PlaybackService)
                                    .autoplayEnabled() &&
                                !HibikiPrefs(this@PlaybackService)
                                    .sleepAtEndOfSong() &&
                                p.mediaItemCount >= queueIdsAtStart.size &&
                                queueIdsAtStart.indices.all { i ->
                                    p.getMediaItemAt(i).mediaId ==
                                        queueIdsAtStart[i]
                                } &&
                                (p.playbackState == Player.STATE_ENDED ||
                                    p.currentMediaItemIndex >=
                                    queueIdsAtStart.lastIndex)
                            if (ok && p != null) {
                                val wasEnded =
                                    p.playbackState == Player.STATE_ENDED
                                if (wasEnded && !p.playWhenReady) {
                                    cont.resume(false) { }
                                    return@post
                                }
                                val songId = OnlineId.idFor(
                                    candidate.videoId
                                )
                                val uri = android.net.Uri.parse(
                                    stream.url
                                )
                                OnlineTrackRegistry.register(
                                    this@PlaybackService, candidate
                                )
                                p.addMediaItem(
                                    MediaItem.Builder()
                                        .setMediaId(songId.toString())
                                        .setUri(uri)
                                        .setCustomCacheKey(
                                            streamCacheKey(
                                                songId.toString(), uri
                                            )
                                        )
                                        .setMediaMetadata(
                                            MediaMetadata.Builder()
                                                .setTitle(candidate.title)
                                                .setArtist(candidate.artist)
                                                .setAlbumTitle(candidate.album)
                                                .setDurationMs(
                                                    candidate.durationMs
                                                        .takeIf { it > 0L }
                                                )
                                                .setArtworkUri(
                                                    candidate.thumbnailUrl
                                                        ?.let {
                                                            android.net.Uri
                                                                .parse(it)
                                                        }
                                                )
                                                .build()
                                        )
                                        .build()
                                )
                                if (wasEnded) {
                                    p.seekTo(p.mediaItemCount - 1, 0L)
                                    p.prepare()
                                    p.play()
                                }
                                cont.resume(true) { }
                            } else {
                                cont.resume(false) { }
                            }
                        }
                    }
                    if (!didAppend) break
                    autoplayQueuedVideoIds.add(candidate.videoId)
                    if (autoplayQueuedVideoIds.size > 200) {
                        autoplayQueuedVideoIds.clear()
                        autoplayQueuedVideoIds.add(candidate.videoId)
                    }
                    appended++
                    // Pace resolves so they never hammer YouTube
                    // while the current song is loading.
                    kotlinx.coroutines.delay(2_000L)
                }
                if (appended > 0) {
                    com.dparadox.hibiki.data.AppLog.info(
                        "Autoplay",
                        "Queued $appended related songs after " +
                            seedTitle.ifBlank { "the last song" }
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Autoplay is best-effort: a failed fetch just
                // means the queue ends like it used to.
                com.dparadox.hibiki.data.AppLog.error(
                    "Autoplay", "Related fetch failed: " +
                        (e.message ?: e.javaClass.simpleName)
                )
            } finally {
                handler.post { autoplayInFlight = false }
            }
        }
    }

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
                    .setCustomCacheKey(
                        streamCacheKey(item.mediaId, android.net.Uri.parse(item.uri))
                    )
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
        // Playback is ending: the temporary cache goes with it.
        StreamCache.removeSong(cachedSongId)
        cachedSongId = null
        focusLossResumeArmed = false
        handler.removeCallbacks(focusLossResumeCheck)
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

        /** Related songs appended per autoplay batch (0.5.77). */
        private const val AUTOPLAY_BATCH = 8

        /** In-place stream re-resolves per song visit (0.5.60). */
        private const val MAX_STREAM_RETRIES = 6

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
