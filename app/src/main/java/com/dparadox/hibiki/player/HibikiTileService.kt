package com.dparadox.hibiki.player

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.common.MediaMetadata
import com.dparadox.hibiki.MainActivity
import com.dparadox.hibiki.data.HibikiPrefs
import com.dparadox.hibiki.R
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors

/**
 * Quick Settings tile: shows playback state, tap toggles play/pause.
 * Long-press opens the app (QS_TILE_PREFERENCES intent filter on
 * MainActivity). If nothing is loaded yet, tap opens Hibiki instead.
 *
 * TileService is API 24+; Hibiki's minSdk is 26, so no version guards
 * are needed except for the API 34 startActivityAndCollapse change.
 */
class HibikiTileService : TileService() {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    /** Tap arrived before connect finished: run it on connect. */
    private var pendingClick = false
    private var connectGeneration = 0

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = updateTile()
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = updateTile()
        override fun onPlaybackStateChanged(playbackState: Int) = updateTile()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        updateTile()
    }

    override fun onStartListening() {
        super.onStartListening()
        connect()
        updateTile()
    }

    override fun onStopListening() {
        connectGeneration++
        pendingClick = false
        controller?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        controllerFuture = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val c = controller
        if (c == null || !c.isConnected) {
            // Tap before connect / after disconnect: queue the tap
            // and (re)connect instead of opening the app (or doing
            // nothing on a dead controller). The queued tap resumes
            // the persisted queue once connected; only a connect
            // failure, or nothing persisted at all, opens Hibiki.
            pendingClick = true
            connect()
            return
        }
        handleClick(c)
    }

    private fun handleClick(c: MediaController) {
        if (c.mediaItemCount == 0 &&
            restorePersistedQueue(c)
        ) {
            c.play()
            updateTile()
        } else if (c.mediaItemCount > 0) {
            // Something is loaded: toggle without unlocking/opening app.
            if (c.isPlaying) {
                c.pause()
            } else {
                if (c.playbackState == Player.STATE_ENDED) c.seekTo(0)
                c.play()
            }
            updateTile()
        } else {
            // Nothing to control yet: open Hibiki so the user can pick a song.
            openApp()
        }
    }

    private fun connect() {
        val existing = controller
        if (existing != null && existing.isConnected) {
            if (pendingClick) {
                pendingClick = false
                handleClick(existing)
            }
            return
        }
        if (controllerFuture != null &&
            controllerFuture?.isDone != true && controller == null
        ) {
            // Connect already in flight: the pending tap runs in
            // its listener; rebuilding would only delay it.
            return
        }
        // Dead connection (or none): drop it and rebuild.
        connectGeneration++
        controller?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        controllerFuture = null
        val generation = connectGeneration
        val future = MediaController.Builder(
            applicationContext,
            PlaybackService.sessionToken(this)
        ).buildAsync()
        controllerFuture = future
        future.addListener({
            if (generation != connectGeneration) return@addListener
            try {
                val built = future.get()
                controller = built
                built.addListener(listener)
                updateTile()
                if (pendingClick) {
                    pendingClick = false
                    handleClick(built)
                }
            } catch (e: Exception) {
                controller = null
                if (controllerFuture === future) controllerFuture = null
                updateTile()
                if (pendingClick) {
                    // Could not reach the service at all: opening
                    // Hibiki is the only useful fallback left.
                    pendingClick = false
                    openApp()
                }
            }
        }, MoreExecutors.directExecutor())
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val c = controller
        val playing = c?.isPlaying == true
        val hasItem = (c?.mediaItemCount ?: 0) > 0
        tile.state = if (playing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Hibiki"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_hibiki)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                playing -> c?.mediaMetadata?.title?.toString() ?: "Playing"
                hasItem -> "Paused"
                persistedTitle() != null -> "Paused: " + persistedTitle()
                else -> "Tap to open"
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.contentDescription =
                if (playing) "Hibiki, playing. Tap to pause."
                else "Hibiki. Tap to play or open."
        }
        tile.updateTile()
    }

    private fun persistedTitle(): String? =
        HibikiPrefs(applicationContext).loadPersistedQueue()
            ?.currentItem?.title?.takeIf { it.isNotBlank() }

    /** Rebuild persisted queue after process death so QS play works. */
    private fun restorePersistedQueue(c: MediaController): Boolean {
        val persisted = HibikiPrefs(applicationContext)
            .loadPersistedQueue() ?: return false
        if (persisted.items.isEmpty()) return false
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
        return true
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // API 34+: Intent overload is deprecated, use PendingIntent.
            val pendingIntent = PendingIntent.getActivity(
                this,
                3001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        /** Ask the system to refresh the tile (playback state changed). */
        fun requestUpdate(context: Context) {
            try {
                requestListeningState(
                    context,
                    ComponentName(context, HibikiTileService::class.java)
                )
            } catch (e: Exception) {
                // Tile not added / OEM quirk: nothing to refresh.
            }
        }
    }
}
