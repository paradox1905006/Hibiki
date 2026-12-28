package com.dparadox.hibiki.player

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.util.Size
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.dparadox.hibiki.MainActivity
import com.dparadox.hibiki.R
import com.dparadox.hibiki.data.HibikiPrefs
import com.dparadox.hibiki.data.PersistedQueue
import com.dparadox.hibiki.data.PersistedQueueItem
import com.dparadox.hibiki.ui.expressionForHour
import com.dparadox.hibiki.ui.resolveCompanion
import com.google.common.util.concurrent.MoreExecutors
import java.util.Calendar
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

/**
 * Home-screen widgets (RemoteViews): Main 4x2, Compact bar 4x1,
 * Square mini 2x2 and Waifu 4x2.
 *
 * Playback control reuses the Quick Settings tile pattern: a short-lived
 * [MediaController] to [PlaybackService] (see HibikiTileService). Every
 * refresh connects live, reads title/artist/queue/progress, renders,
 * then releases the controller. PlaybackService persists the queue
 * (songs, index, position, shuffle/repeat) in HibikiPrefs, so when no
 * live queue exists - after process death, swipe-away or a reboot -
 * the widgets render that saved queue as paused, and play / next /
 * previous rebuild it into the (fresh) service and resume at the saved
 * position instead of doing nothing. Only with no saved queue at all
 * do they show the Hibiki placeholder with the companion face;
 * tapping the widget body still opens the app.
 *
 * Update model: PlaybackService calls [refreshAll] on play/pause,
 * track change and seek, and [updateProgress] every 2s while playing
 * (partial update of the Main widget progress bar only). Button
 * presses re-render after the action settles, the Settings opacity
 * slider and companion change call [refreshAll], and the system
 * periodic update (30 min, the platform minimum) is the backstop.
 * A generation counter drops stale renders: if a newer refresh has
 * started, an older one finishing late must not overwrite it. A
 * refresh that times out keeps the previous render instead of
 * flashing the placeholder, but its button action still runs.
 */
object HibikiWidgets {
    /** Same SharedPreferences file HibikiPrefs uses (data/MusicData.kt). */
    const val PREFS_NAME = "hibiki_prefs"
    const val KEY_BG_OPACITY = "widget_bg_opacity"
    const val DEFAULT_BG_OPACITY = 0.85f

    /** Widget background opacity, 0f (transparent) .. 1f (solid). */
    fun backgroundOpacity(context: Context): Float =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_BG_OPACITY, DEFAULT_BG_OPACITY)
            .coerceIn(0f, 1f)

    /**
     * Ask placed Hibiki widgets to re-render (e.g. opacity change).
     * Only the first placed provider is broadcast to: one refresh
     * renders every widget kind (see renderAll), so broadcasting to
     * all four would just start four competing refreshes.
     */
    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        for (provider in PROVIDERS) {
            try {
                val ids = manager.getAppWidgetIds(
                    ComponentName(appContext, provider)
                )
                if (ids.isEmpty()) continue
                appContext.sendBroadcast(
                    Intent(appContext, provider).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                )
                return
            } catch (e: Exception) {
                // OEM quirk on this provider: try the next one.
            }
        }
    }

    /**
     * Monotonic refresh generation. Every full refresh takes the next
     * value; only the newest generation may render, so a slow older
     * refresh (artwork decode, slow connect) cannot overwrite a newer
     * render with stale state.
     */
    internal val generation = AtomicInteger(0)

    /**
     * Partial update: only the Main widget progress bar, called by
     * PlaybackService every 2s while playing. Cheap enough to tick;
     * everything else (title, art, upcoming) changes on [refreshAll].
     */
    fun updateProgress(context: Context, positionMs: Long, durationMs: Long) {
        val appContext = context.applicationContext
        try {
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(
                ComponentName(appContext, HibikiMainWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            val progress = if (durationMs > 0) {
                ((positionMs.toFloat() / durationMs) * 1000)
                    .toInt().coerceIn(0, 1000)
            } else {
                0
            }
            val views = RemoteViews(appContext.packageName, R.layout.widget_main)
            views.setProgressBar(R.id.widget_progress, 1000, progress, false)
            for (id in ids) {
                try {
                    manager.partiallyUpdateAppWidget(id, views)
                } catch (e: Exception) {
                    // One bad widget instance must not block the rest.
                }
            }
        } catch (e: Exception) {
            // No widgets placed / OEM quirk: nothing to update.
        }
    }

    internal val PROVIDERS: List<Class<out HibikiWidgetProvider>> = listOf(
        HibikiMainWidgetProvider::class.java,
        HibikiCompactWidgetProvider::class.java,
        HibikiSquareWidgetProvider::class.java,
        HibikiWaifuWidgetProvider::class.java
    )
}

internal enum class WidgetKind { MAIN, COMPACT, SQUARE, WAIFU }

class HibikiMainWidgetProvider : HibikiWidgetProvider(WidgetKind.MAIN)
class HibikiCompactWidgetProvider : HibikiWidgetProvider(WidgetKind.COMPACT)
class HibikiSquareWidgetProvider : HibikiWidgetProvider(WidgetKind.SQUARE)
class HibikiWaifuWidgetProvider : HibikiWidgetProvider(WidgetKind.WAIFU)

/** One upcoming queue entry for the Main widget rows. */
private data class UpcomingItem(
    val text: String,
    val artworkUri: Uri?
)

/** Snapshot of playback state a widget render needs. */
private data class WidgetState(
    val title: String? = null,
    val artist: String? = null,
    val isPlaying: Boolean = false,
    val hasItem: Boolean = false,
    val isFavorite: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val artworkUri: Uri? = null,
    val upcoming: List<UpcomingItem> = emptyList()
)

/** Bitmaps decoded off the main thread for one render. */
private class WidgetBitmaps(
    val artwork: Bitmap?,
    val face: Bitmap?,
    val upcomingThumbs: List<Bitmap?>,
    val pose: Bitmap?
)

abstract class HibikiWidgetProvider internal constructor(
    private val kind: WidgetKind
) : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != AppWidgetManager.ACTION_APPWIDGET_UPDATE &&
            action != AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED &&
            action !in CONTROL_ACTIONS
        ) {
            // APPWIDGET_ENABLED / DELETED / OPTIONS_CHANGED etc.
            super.onReceive(context, intent)
            return
        }
        // Connecting a MediaController is async; goAsync keeps this
        // process alive until finish() (well inside the ~10s limit).
        val pending = goAsync()
        refresh(context.applicationContext, action) { pending.finish() }
    }

    /**
     * Connect, optionally run [action], snapshot state, render every
     * placed Hibiki widget (all four kinds stay in sync), then release.
     * Always calls [done] exactly once, even on failure/timeout.
     *
     * Timeout / connect failure keeps the previous render (no
     * placeholder flash), but a pending button action is still
     * performed when the controller eventually connects. Only the
     * newest generation renders; stale refreshes finish silently.
     */
    private fun refresh(context: Context, action: String?, done: () -> Unit) {
        val gen = HibikiWidgets.generation.incrementAndGet()
        val handler = Handler(Looper.getMainLooper())
        var doneCalled = false
        var timedOut = false
        var actionPerformed = action == null ||
            action == AppWidgetManager.ACTION_APPWIDGET_UPDATE ||
            action == AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED
        var controller: MediaController? = null
        var future: com.google.common.util.concurrent.ListenableFuture<MediaController>? =
            null

        fun releaseController() {
            try {
                future?.let { MediaController.releaseFuture(it) }
            } catch (e: Exception) {
                // Already released.
            }
            controller = null
            future = null
        }

        fun finishOnce() {
            if (!doneCalled) {
                doneCalled = true
                done()
            }
            // Keep the controller alive past a timeout until a pending
            // button action has actually been performed.
            if (actionPerformed) releaseController()
        }

        fun isCurrent(): Boolean =
            !timedOut && gen == HibikiWidgets.generation.get()

        fun renderAndFinish(state: WidgetState) {
            if (!isCurrent()) {
                finishOnce()
                return
            }
            // Artwork / thumbnail / pose decode is IO: off the main
            // thread, then render if still the newest generation.
            Thread {
                val bitmaps = loadBitmaps(context, state)
                handler.post {
                    if (isCurrent()) {
                        renderAll(context, state, bitmaps)
                    }
                    finishOnce()
                }
            }.start()
        }

        // Safety net: never hold the broadcast open (slow service,
        // stuck artwork provider). Keep the previous render instead
        // of flashing the placeholder; a button action that has not
        // run yet still runs when the controller connects.
        handler.postDelayed({
            if (!doneCalled) {
                timedOut = true
                finishOnce()
            }
        }, TIMEOUT_MS)

        try {
            val built = MediaController.Builder(
                context,
                PlaybackService.sessionToken(context)
            ).buildAsync()
            future = built
            built.addListener({
                handler.post {
                    val c = try {
                        built.get()
                    } catch (e: Exception) {
                        null
                    }
                    if (c == null) {
                        // Connect failed: keep the previous render.
                        actionPerformed = true
                        finishOnce()
                        return@post
                    }
                    controller = c
                    val settleMs = performAction(context, c, action)
                    actionPerformed = true
                    if (!isCurrent()) {
                        // Timed out or superseded: the action above
                        // still ran; a newer refresh owns the render.
                        finishOnce()
                        return@post
                    }
                    // Give play/pause/track changes a moment to land in
                    // the metadata before snapshotting for the render.
                    handler.postDelayed({
                        if (isCurrent()) {
                            renderAndFinish(snapshot(context, c))
                        } else {
                            finishOnce()
                        }
                    }, settleMs)
                }
            }, MoreExecutors.directExecutor())
        } catch (e: Exception) {
            // Keep the previous render on failure.
            actionPerformed = true
            finishOnce()
        }
    }

    /**
     * Decode the bitmaps one render needs: current artwork (~256px),
     * the circular companion face, upcoming thumbnails (~96px, Main
     * only) and the focal-cropped circular companion pose (Waifu
     * only). Every foreground image is circle-masked here because
     * RemoteViews ImageViews cannot reliably clip to a circle on all
     * launchers. Any failure yields null and the render falls back
     * to the bundled circular placeholder.
     */
    private fun loadBitmaps(context: Context, state: WidgetState): WidgetBitmaps {
        val manager = AppWidgetManager.getInstance(context)
        fun placed(provider: Class<out HibikiWidgetProvider>): Boolean = try {
            manager.getAppWidgetIds(ComponentName(context, provider)).isNotEmpty()
        } catch (e: Exception) {
            false
        }
        val companion = resolveCompanion(
            HibikiPrefs(context).companionChoice()
        )
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val face = loadResourceBitmap(
            context,
            companion.faceResFor(expressionForHour(hour)),
            256
        )?.let(::circleMask)
        val artwork = state.artworkUri
            ?.let { loadArtwork(context, it, 256) }
            ?.let(::circleMask)
        val thumbs = if (placed(HibikiMainWidgetProvider::class.java)) {
            state.upcoming.map { item ->
                item.artworkUri
                    ?.let { loadArtwork(context, it, 96) }
                    ?.let(::circleMask)
            }
        } else {
            emptyList()
        }
        val pose = if (placed(HibikiWaifuWidgetProvider::class.java)) {
            loadPoseFocalCrop(
                context, companion.poseRes, companion.poseFocalY
            )?.let(::circleMask)
        } else {
            null
        }
        return WidgetBitmaps(artwork, face, thumbs, pose)
    }

    /**
     * Run a button action; returns how long to wait before re-rendering.
     * Mirrors HibikiTileService / PlayerController behaviour.
     */
    private fun performAction(
        context: Context,
        controller: MediaController,
        action: String?
    ): Long {
        // Refresh-only broadcasts (update / options changed) must
        // never start playback, restore included.
        if (action == null || action !in CONTROL_ACTIONS) {
            return 0L
        }
        if (controller.mediaItemCount == 0) {
            // No live queue (process death / swipe-away / reboot):
            // restore the persisted queue and play, instead of the
            // old dead buttons. With nothing persisted this is a
            // no-op and the widget body tap opens Hibiki to pick a
            // song (starting an activity from this receiver would
            // hit background-launch limits).
            return try {
                restorePersistedQueue(context, controller, action)
            } catch (e: Exception) {
                0L
            }
        }
        return try {
            when (action) {
                ACTION_TOGGLE -> {
                    if (controller.isPlaying) {
                        controller.pause()
                    } else {
                        if (controller.playbackState == Player.STATE_ENDED) {
                            controller.seekTo(0)
                        }
                        controller.play()
                    }
                    350L
                }
                ACTION_NEXT -> {
                    controller.seekToNextMediaItem()
                    700L
                }
                ACTION_PREVIOUS -> {
                    // Restart if well into the song, like PlayerController.
                    if (controller.currentPosition > 3_000L) {
                        controller.seekTo(0)
                    } else {
                        controller.seekToPreviousMediaItem()
                    }
                    700L
                }
                ACTION_FAVORITE -> {
                    val songId =
                        controller.currentMediaItem?.mediaId?.toLongOrNull()
                    if (songId != null) {
                        val prefs = HibikiPrefs(context)
                        prefs.setFavorite(
                            songId,
                            songId !in prefs.favorites()
                        )
                    }
                    150L
                }
                else -> 0L
            }
        } catch (e: Exception) {
            0L
        }
    }

    /**
     * Rebuild the persisted queue into the connected (fresh) service
     * and play. Play resumes the saved song at the saved position;
     * next / previous step from the saved index (previous restarts
     * the saved song first when it was well into it, mirroring the
     * live behaviour) and start that song from 0. Stepping past
     * either end wraps, so a press always plays something even with
     * repeat off. Shuffle/repeat are re-applied before the items are
     * set; with shuffle on, playback still starts at the chosen
     * index and ExoPlayer shuffles the rest (the exact pre-death
     * shuffle order is not persisted). Favorite toggles the saved
     * current song without starting playback. Returns the settle
     * delay before re-rendering, like [performAction].
     *
     * PlaybackService observes the restored queue through its normal
     * listeners and re-persists it, so the saved state stays current
     * from here on. A song whose file/permission is gone surfaces as
     * a player error on that item; the rest of the queue still works.
     */
    private fun restorePersistedQueue(
        context: Context,
        controller: MediaController,
        action: String
    ): Long {
        val prefs = HibikiPrefs(context)
        val persisted = prefs.loadPersistedQueue() ?: return 0L
        if (persisted.items.isEmpty()) return 0L
        val savedIndex = persisted.currentIndex
            .coerceIn(0, persisted.items.lastIndex)
        if (action == ACTION_FAVORITE) {
            val songId = persisted.items[savedIndex].songId
            if (songId != null) {
                prefs.setFavorite(songId, songId !in prefs.favorites())
            }
            return 150L
        }
        val size = persisted.items.size
        val (startIndex, startPositionMs) = when (action) {
            ACTION_NEXT -> (savedIndex + 1) % size to 0L
            ACTION_PREVIOUS -> if (persisted.positionMs > 3_000L) {
                savedIndex to 0L
            } else {
                (savedIndex - 1 + size) % size to 0L
            }
            // ACTION_TOGGLE: resume exactly where playback left off,
            // unless that was effectively the end of the song.
            else -> savedIndex to resumePositionMs(persisted, savedIndex)
        }
        controller.shuffleModeEnabled = persisted.shuffleEnabled
        controller.repeatMode = persisted.repeatMode
        controller.setMediaItems(
            persisted.items.map { mediaItemFor(it) },
            startIndex,
            startPositionMs
        )
        controller.prepare()
        controller.play()
        return 700L
    }

    /**
     * Saved position clamped for resume: a position at (or within a
     * second of) the known end restarts the song instead of ending
     * instantly; unknown duration keeps the saved position as-is.
     */
    private fun resumePositionMs(
        persisted: PersistedQueue,
        index: Int
    ): Long {
        val position = persisted.positionMs.coerceAtLeast(0L)
        val duration = persisted.items.getOrNull(index)?.durationMs ?: 0L
        return if (duration > 0L && position >= duration - 1_000L) {
            0L
        } else {
            position
        }
    }

    /** Rebuild one MediaItem exactly as PlayerController built it. */
    private fun mediaItemFor(item: PersistedQueueItem): MediaItem =
        MediaItem.Builder()
            .setMediaId(item.mediaId)
            .setUri(Uri.parse(item.uri))
            .setCustomCacheKey(streamCacheKey(item.mediaId, Uri.parse(item.uri)))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(item.title)
                    .setArtist(item.artist)
                    .setAlbumTitle(item.album)
                    .setDurationMs(item.durationMs.takeIf { it > 0L })
                    .setArtworkUri(sanitizeArtworkUri(item.artworkUri))
                    .build()
            )
            .build()

    /**
     * Drop bogus MediaStore album-art URIs (".../albumart/0" or a
     * negative id) an older saved queue may still carry, same rule
     * as PlayerController: treated as no artwork, so every surface
     * uses the companion face fallback.
     */
    private fun sanitizeArtworkUri(uri: Uri?): Uri? {
        if (uri == null) return null
        val path = uri.path ?: return uri
        if (path.contains("/albumart")) {
            val albumId = uri.lastPathSegment?.toLongOrNull()
            if (albumId != null && albumId <= 0L) return null
        }
        return uri
    }

    private fun sanitizeArtworkUri(uri: String?): Uri? =
        uri?.takeIf { it.isNotBlank() }
            ?.let { sanitizeArtworkUri(Uri.parse(it)) }

    private fun snapshot(context: Context, c: MediaController): WidgetState {
        if (c.mediaItemCount == 0) {
            // No live queue: render the persisted queue as paused so
            // the widget still shows the last song (and its favorite
            // state / progress) that play/next/previous will restore.
            persistedSnapshot(context)?.let { return it }
        }
        val songId = c.currentMediaItem?.mediaId?.toLongOrNull()
        // Upcoming via nextMediaItemIndex: repeat-one reports the
        // current song again, repeat-all wraps to the start, shuffle
        // follows the shuffled order, repeat-off at the end reports
        // INDEX_UNSET. The second row chains one more step through
        // the timeline with the same repeat/shuffle rules. Indices
        // already seen (starting with the current song) stop the
        // chain, so repeat-one and a single-song queue show no
        // upcoming rows instead of listing the playing song again,
        // and a two-song queue lists only the other song once.
        val upcoming = mutableListOf<UpcomingItem>()
        val seenIndices = mutableSetOf(c.currentMediaItemIndex)
        var index = c.nextMediaItemIndex
        while (index != androidx.media3.common.C.INDEX_UNSET &&
            index in 0 until c.mediaItemCount &&
            index !in seenIndices &&
            upcoming.size < 2
        ) {
            seenIndices.add(index)
            val item = c.getMediaItemAt(index)
            val title = item.mediaMetadata.title?.toString()
            val artist = item.mediaMetadata.artist?.toString()
            upcoming.add(
                UpcomingItem(
                    text = when {
                        title.isNullOrBlank() -> "Unknown title"
                        artist.isNullOrBlank() -> title
                        else -> "$title - $artist"
                    },
                    // No album-art URI (folder/playlist song):
                    // thumbnail of the audio URI finds the
                    // embedded cover (see loadArtwork).
                    artworkUri = sanitizeArtworkUri(
                        item.mediaMetadata.artworkUri
                    ) ?: item.localConfiguration?.uri
                )
            )
            index = try {
                c.currentTimeline.getNextWindowIndex(
                    index, c.repeatMode, c.shuffleModeEnabled
                )
            } catch (e: Exception) {
                androidx.media3.common.C.INDEX_UNSET
            }
        }
        return WidgetState(
            title = c.mediaMetadata.title?.toString(),
            artist = c.mediaMetadata.artist?.toString(),
            isPlaying = c.isPlaying,
            hasItem = c.mediaItemCount > 0,
            isFavorite = songId != null &&
                songId in HibikiPrefs(context).favorites(),
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = c.duration.takeIf { it > 0 } ?: 0L,
            artworkUri = sanitizeArtworkUri(c.mediaMetadata.artworkUri)
                ?: c.currentMediaItem?.localConfiguration?.uri,
            upcoming = upcoming
        )
    }

    /**
     * Widget state from the persisted queue (no live session): the
     * saved song as paused, with the following queue songs as
     * upcoming. Upcoming follows plain queue order (the pre-death
     * shuffle order is not persisted) and wraps only under
     * repeat-all, never listing the saved song again. Favorite comes
     * from the live favorites set, not the saved snapshot flag.
     * Null when nothing is persisted (placeholder render).
     */
    private fun persistedSnapshot(context: Context): WidgetState? {
        val prefs = HibikiPrefs(context)
        val persisted = prefs.loadPersistedQueue() ?: return null
        val current = persisted.currentItem ?: return null
        val upcoming = mutableListOf<UpcomingItem>()
        var offset = 1
        while (upcoming.size < 2 && offset < persisted.items.size) {
            val rawIndex = persisted.currentIndex + offset
            if (rawIndex >= persisted.items.size &&
                persisted.repeatMode != Player.REPEAT_MODE_ALL
            ) {
                break
            }
            // Plain index, or wrapped under repeat-all.
            val index = rawIndex % persisted.items.size
            if (index == persisted.currentIndex) break
            val item = persisted.items[index]
            upcoming.add(
                UpcomingItem(
                    text = if (item.artist.isBlank()) {
                        item.title
                    } else {
                        "${item.title} - ${item.artist}"
                    },
                    artworkUri = sanitizeArtworkUri(item.artworkUri)
                        ?: Uri.parse(item.uri)
                )
            )
            offset++
        }
        return WidgetState(
            title = current.title,
            artist = current.artist,
            isPlaying = false,
            hasItem = true,
            isFavorite = current.songId != null &&
                current.songId in prefs.favorites(),
            positionMs = resumePositionMs(
                persisted, persisted.currentIndex
            ),
            durationMs = current.durationMs,
            artworkUri = sanitizeArtworkUri(current.artworkUri)
                ?: Uri.parse(current.uri),
            upcoming = upcoming
        )
    }

    private fun renderAll(
        context: Context,
        state: WidgetState,
        bitmaps: WidgetBitmaps
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val kinds = listOf(
            WidgetKind.MAIN to HibikiMainWidgetProvider::class.java,
            WidgetKind.COMPACT to HibikiCompactWidgetProvider::class.java,
            WidgetKind.SQUARE to HibikiSquareWidgetProvider::class.java,
            WidgetKind.WAIFU to HibikiWaifuWidgetProvider::class.java
        )
        for ((widgetKind, provider) in kinds) {
            val ids = try {
                manager.getAppWidgetIds(ComponentName(context, provider))
            } catch (e: Exception) {
                IntArray(0)
            }
            for (id in ids) {
                try {
                    manager.updateAppWidget(
                        id,
                        buildViews(context, widgetKind, state, bitmaps)
                    )
                } catch (e: Exception) {
                    // One bad widget instance must not block the rest.
                }
            }
        }
    }

    private fun buildViews(
        context: Context,
        widgetKind: WidgetKind,
        state: WidgetState,
        bitmaps: WidgetBitmaps
    ): RemoteViews {
        val layoutRes = when (widgetKind) {
            WidgetKind.MAIN -> R.layout.widget_main
            WidgetKind.COMPACT -> R.layout.widget_compact
            WidgetKind.SQUARE -> R.layout.widget_square
            WidgetKind.WAIFU -> R.layout.widget_waifu
        }
        val views = RemoteViews(context.packageName, layoutRes)
        val opacity = HibikiWidgets.backgroundOpacity(context)
        val companion = resolveCompanion(
            HibikiPrefs(context).companionChoice()
        )

        // Background panel: a fully opaque rounded-rect bitmap whose
        // visibility is set with setImageAlpha (RemoteViews cannot
        // alpha a shape drawable directly, but ImageView alpha works
        // on the bitmap). Higher Settings opacity = more solid panel.
        views.setImageViewBitmap(R.id.widget_bg, backgroundBitmap())
        if (widgetKind == WidgetKind.WAIFU) {
            // Waifu: the pose itself takes the Settings opacity
            // (higher = pose stronger, same direction as the other
            // widgets, not inverted). The scrim over it scales with
            // the same opacity: a faint pose needs almost no scrim,
            // a solid pose gets the full scrim so text stays
            // readable. A fixed scrim would leave a dark panel
            // floating over a nearly transparent pose.
            views.setInt(
                R.id.widget_bg, "setImageAlpha",
                (WAIFU_SCRIM_ALPHA * opacity).toInt().coerceIn(0, 255)
            )
            val pose = bitmaps.pose
            if (pose != null) {
                // Focal-cropped circular pose bitmap (see
                // loadPoseFocalCrop and circleMask).
                views.setImageViewBitmap(R.id.widget_pose, pose)
            } else if (bitmaps.face != null) {
                // Decode failed: circular companion face, never the
                // square full pose resource.
                views.setImageViewBitmap(R.id.widget_pose, bitmaps.face)
            } else {
                views.setImageViewResource(
                    R.id.widget_pose, R.drawable.widget_pose_circle
                )
            }
            views.setInt(
                R.id.widget_pose, "setImageAlpha",
                (opacity * 255).toInt().coerceIn(0, 255)
            )
            views.setTextViewText(
                R.id.widget_greeting,
                "${companion.voiceGreeting} (${companion.shortName})"
            )
        } else {
            views.setInt(
                R.id.widget_bg, "setImageAlpha",
                (opacity * 255).toInt().coerceIn(0, 255)
            )
        }

        // Face / album art: real art when it decoded, companion face
        // otherwise. Both bitmaps are already circle-masked; the
        // bundled fallback is circular too.
        val artwork = bitmaps.artwork
        if (artwork != null && widgetKind != WidgetKind.WAIFU) {
            views.setImageViewBitmap(R.id.widget_face, artwork)
        } else if (bitmaps.face != null) {
            views.setImageViewBitmap(R.id.widget_face, bitmaps.face)
        } else {
            views.setImageViewResource(
                R.id.widget_face, R.drawable.widget_face_circle
            )
        }

        views.setTextViewText(
            R.id.widget_title,
            state.title?.takeIf { it.isNotBlank() }
                ?: if (state.hasItem) "Unknown title" else "Hibiki"
        )
        views.setTextViewText(
            R.id.widget_artist,
            state.artist?.takeIf { it.isNotBlank() }
                ?: if (state.hasItem) "" else "Tap to open and play"
        )

        views.setImageViewResource(
            R.id.widget_play,
            if (state.isPlaying) R.drawable.widget_ic_pause
            else R.drawable.widget_ic_play
        )
        views.setContentDescription(
            R.id.widget_play,
            if (state.isPlaying) "Pause" else "Play"
        )

        if (widgetKind == WidgetKind.MAIN) {
            views.setImageViewResource(
                R.id.widget_favorite,
                if (state.isFavorite) R.drawable.widget_ic_favorite
                else R.drawable.widget_ic_favorite_border
            )
            views.setContentDescription(
                R.id.widget_favorite,
                if (state.isFavorite) "Remove from favorites"
                else "Add to favorites"
            )
            val progress = if (state.durationMs > 0) {
                ((state.positionMs.toFloat() / state.durationMs) * 1000)
                    .toInt().coerceIn(0, 1000)
            } else {
                0
            }
            views.setProgressBar(R.id.widget_progress, 1000, progress, false)
            // Two upcoming rows with 32dp thumbnails. A row with no
            // upcoming song is hidden, except the first row keeps the
            // "nothing queued" message when the queue has no next.
            val rowIds = listOf(
                Triple(
                    R.id.widget_up_next_row_1,
                    R.id.widget_up_next_thumb_1,
                    R.id.widget_up_next_1
                ),
                Triple(
                    R.id.widget_up_next_row_2,
                    R.id.widget_up_next_thumb_2,
                    R.id.widget_up_next_2
                )
            )
            val prefixes = listOf("Up next: ", "Then: ")
            for (i in rowIds.indices) {
                val (rowId, thumbId, textId) = rowIds[i]
                val item = state.upcoming.getOrNull(i)
                if (item == null && i > 0) {
                    views.setViewVisibility(rowId, View.GONE)
                    continue
                }
                views.setViewVisibility(rowId, View.VISIBLE)
                val thumb = bitmaps.upcomingThumbs.getOrNull(i)
                if (thumb != null) {
                    views.setImageViewBitmap(thumbId, thumb)
                } else if (bitmaps.face != null) {
                    // No artwork (or decode failed): circular face.
                    views.setImageViewBitmap(thumbId, bitmaps.face)
                } else {
                    views.setImageViewResource(
                        thumbId, R.drawable.widget_face_circle
                    )
                }
                views.setTextViewText(
                    textId,
                    item?.let { prefixes[i] + it.text }
                        ?: "Up next: nothing queued"
                )
            }
        }

        // Tapping the widget body (or face/title) opens Hibiki; the
        // control buttons below override with their own PendingIntents.
        val openIntent = openAppPendingIntent(context, widgetKind)
        views.setOnClickPendingIntent(R.id.widget_root, openIntent)
        views.setOnClickPendingIntent(R.id.widget_face, openIntent)
        views.setOnClickPendingIntent(R.id.widget_title, openIntent)

        // Every widget kind has previous + play/pause + next.
        views.setOnClickPendingIntent(
            R.id.widget_prev,
            controlPendingIntent(context, widgetKind, ACTION_PREVIOUS)
        )
        views.setOnClickPendingIntent(
            R.id.widget_play,
            controlPendingIntent(context, widgetKind, ACTION_TOGGLE)
        )
        views.setOnClickPendingIntent(
            R.id.widget_next,
            controlPendingIntent(context, widgetKind, ACTION_NEXT)
        )
        if (widgetKind == WidgetKind.MAIN) {
            views.setOnClickPendingIntent(
                R.id.widget_favorite,
                controlPendingIntent(context, widgetKind, ACTION_FAVORITE)
            )
        }
        return views
    }

    private fun openAppPendingIntent(
        context: Context,
        widgetKind: WidgetKind
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            data = Uri.parse("hibiki://widget/${widgetKind.name}/open")
        }
        return PendingIntent.getActivity(
            context,
            widgetKind.ordinal * 100,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun controlPendingIntent(
        context: Context,
        widgetKind: WidgetKind,
        action: String
    ): PendingIntent {
        val provider = when (widgetKind) {
            WidgetKind.MAIN -> HibikiMainWidgetProvider::class.java
            WidgetKind.COMPACT -> HibikiCompactWidgetProvider::class.java
            WidgetKind.SQUARE -> HibikiSquareWidgetProvider::class.java
            WidgetKind.WAIFU -> HibikiWaifuWidgetProvider::class.java
        }
        val intent = Intent(context, provider).apply {
            this.action = action
            // Distinct data per kind+action: PendingIntent equality
            // ignores extras, so this keeps the buttons separate.
            data = Uri.parse("hibiki://widget/${widgetKind.name}/$action")
        }
        val requestCode = widgetKind.ordinal * 100 +
            (CONTROL_ACTIONS.indexOf(action) + 1)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Rounded dark panel bitmap, fully opaque: visibility comes from
     * setImageAlpha on the ImageView, so one bitmap serves every
     * opacity (panel, and the opacity-scaled Waifu scrim).
     */
    private fun backgroundBitmap(): Bitmap {
        val width = 192
        val height = 192
        val bitmap = Bitmap.createBitmap(
            width, height, Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0x1C, 0x17, 0x29)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(0f, 0f, width.toFloat(), height.toFloat()),
            36f, 36f, paint
        )
        return bitmap
    }

    /**
     * Sampled album-art decode (largest side about [maxPx] or above,
     * power-of-two sampling); null on any failure. Upcoming
     * thumbnails pass ~96, the main artwork ~256.
     */
    private fun loadArtwork(context: Context, uri: Uri, maxPx: Int): Bitmap? {
        // Embedded cover first: for folder / playlist songs the
        // artwork URI is the audio URI itself, and loadThumbnail
        // extracts its embedded picture (stream-decoding the audio
        // file never would). Album-art URIs thumbnail fine too.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                return context.contentResolver.loadThumbnail(
                    uri, Size(maxPx, maxPx), null
                )
            } catch (e: Exception) {
                // No thumbnail (no embedded cover / provider does
                // not support it): fall through to stream decode.
            }
        }
        return try {
            val bounds = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return null
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Sampled drawable decode; null on any failure. */
    private fun loadResourceBitmap(
        context: Context,
        resId: Int,
        maxPx: Int
    ): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeResource(context.resources, resId, bounds)
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) /
                (sample * 2) >= maxPx
            ) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
            }
            BitmapFactory.decodeResource(
                context.resources, resId, options
            )
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Center-crop [source] to a square and mask it to a circle.
     * Widget artwork, companion faces, upcoming thumbnails and the
     * Waifu pose all go through here: no square/boxy widget images.
     */
    private fun circleMask(source: Bitmap): Bitmap {
        val cropSize = minOf(source.width, source.height)
            .coerceAtLeast(1)
        // Cap RemoteViews bitmap size: several masked images can be
        // sent in one update, and Binder transactions are limited.
        val size = minOf(cropSize, 256)
        val left = (source.width - cropSize) / 2
        val top = (source.height - cropSize) / 2
        val output = Bitmap.createBitmap(
            size, size, Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isFilterBitmap = true
        }
        canvas.drawCircle(
            size / 2f, size / 2f, size / 2f, paint
        )
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(
            source,
            Rect(left, top, left + cropSize, top + cropSize),
            Rect(0, 0, size, size),
            paint
        )
        if (source != output) source.recycle()
        return output
    }

    /**
     * Companion pose cropped to a square centred on the
     * character's face ([focalY], fraction of pose height, clamped
     * so the crop stays inside the artwork), then circle-masked by
     * the caller for the Waifu medallion. The poses are tall
     * (512x1280, Rem/Ram 720x1080), so a plain centerCrop of the
     * full pose would slice through the body and often miss the
     * face. Sampled decode first; null on any failure, in which
     * case the render falls back to the circular companion face.
     */
    private fun loadPoseFocalCrop(
        context: Context,
        poseRes: Int,
        focalY: Float
    ): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeResource(context.resources, poseRes, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 512) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
            }
            val full = BitmapFactory.decodeResource(
                context.resources, poseRes, options
            ) ?: return null
            val cropSize = minOf(full.width, full.height)
                .coerceAtLeast(1)
            if (cropSize >= full.width && cropSize >= full.height) {
                full
            } else {
                val focalPx = focalY.coerceIn(0f, 1f) * full.height
                val left = ((full.width - cropSize) / 2)
                    .coerceIn(0, full.width - cropSize)
                val top = (focalPx - cropSize / 2f).toInt()
                    .coerceIn(0, full.height - cropSize)
                val cropped = Bitmap.createBitmap(
                    full, left, top, cropSize, cropSize
                )
                if (cropped != full) full.recycle()
                cropped
            }
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        /** Max scrim alpha over the Waifu pose (~35% at full opacity). */
        private const val WAIFU_SCRIM_ALPHA = 90

        private const val ACTION_TOGGLE =
            "com.dparadox.hibiki.widget.ACTION_TOGGLE"
        private const val ACTION_NEXT =
            "com.dparadox.hibiki.widget.ACTION_NEXT"
        private const val ACTION_PREVIOUS =
            "com.dparadox.hibiki.widget.ACTION_PREVIOUS"
        private const val ACTION_FAVORITE =
            "com.dparadox.hibiki.widget.ACTION_FAVORITE"
        private val CONTROL_ACTIONS = listOf(
            ACTION_TOGGLE, ACTION_NEXT, ACTION_PREVIOUS, ACTION_FAVORITE
        )
        private const val TIMEOUT_MS = 4_000L
    }
}
