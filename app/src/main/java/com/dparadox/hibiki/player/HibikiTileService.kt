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
import com.dparadox.hibiki.MainActivity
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
        controller?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        controllerFuture = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val c = controller
        if (c != null && c.mediaItemCount > 0) {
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
        if (controllerFuture != null) return
        val future = MediaController.Builder(
            applicationContext,
            PlaybackService.sessionToken(this)
        ).buildAsync()
        controllerFuture = future
        future.addListener({
            try {
                val built = future.get()
                controller = built
                built.addListener(listener)
                updateTile()
            } catch (e: Exception) {
                // Service not running yet; tile stays inactive, tap opens app.
                controller = null
                updateTile()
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
                else -> "Tap to open"
            }
        }
        tile.contentDescription =
            if (playing) "Hibiki, playing. Tap to pause."
            else "Hibiki. Tap to play or open."
        tile.updateTile()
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
