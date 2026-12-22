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
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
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
import com.dparadox.hibiki.data.HibikiPrefs
import com.dparadox.hibiki.data.VisualizerSettingsStore

/**
 * Background playback service. Media3 handles the media notification,
 * lock-screen controls and foreground-service lifecycle.
 *
 * Lock-screen visualizer: when the screen turns off while music is
 * playing (and the setting is on), we try to bring up
 * [LockScreenActivity] over the keyguard. Direct background activity
 * starts are restricted on modern Android, so we also post a
 * full-screen-intent notification, which is the sanctioned mechanism.
 * On Android 14+ the full-screen intent permission is only auto-granted
 * to calling/alarm apps; other users can grant it in system settings
 * (Apps > Hibiki > Full-screen notifications). The activity itself uses
 * showWhenLocked, so it displays over a secure PIN/pattern lock without
 * unlocking the phone. No overlay permission is needed.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private val dspEqProcessor = DspEqAudioProcessor()
    private val fftProcessor = FftAudioProcessor()

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_SCREEN_OFF) return
            val player = mediaSession?.player ?: return
            if (!player.isPlaying) return
            if (!HibikiPrefs(this@PlaybackService).lockVisualizerEnabled()) return
            showLockScreenVisualizer()
        }
    }

    override fun onCreate() {
        super.onCreate()
        EqualizerManager.init(this)
        VisualizerSettingsStore.init(this)
        FloatingVisualizer.init(this)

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
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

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
                // Belt and braces: session may already exist by now.
                if (isPlaying) EqualizerManager.attach(player.audioSessionId)
                FloatingVisualizer.setPlaying(isPlaying)
                HibikiTileService.requestUpdate(this@PlaybackService)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    EqualizerManager.attach(player.audioSessionId)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                HibikiTileService.requestUpdate(this@PlaybackService)
            }
        })

        mediaSession = MediaSession.Builder(this, player).build()
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    private fun showLockScreenVisualizer() {
        val intent = Intent(this, LockScreenActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
        // Best-effort direct start (works on some OEMs / when BAL exempt).
        try {
            startActivity(intent)
        } catch (e: Exception) {
            // Blocked by background-activity-launch rules; the
            // full-screen notification below is the fallback.
        }
        // Sanctioned path: full-screen intent notification.
        try {
            val manager = getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        LOCK_CHANNEL_ID,
                        "Lock screen visualizer",
                        NotificationManager.IMPORTANCE_HIGH
                    )
                )
            }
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
                .setAutoCancel(true)
                .setTimeoutAfter(10_000)
                .build()
            manager.notify(LOCK_NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            // Notification permission / FSI restriction: music keeps
            // playing, the visualizer simply does not appear.
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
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
        private const val LOCK_CHANNEL_ID = "hibiki_lock_visualizer"
        private const val LOCK_NOTIFICATION_ID = 2001

        fun sessionToken(context: Context): SessionToken {
            return SessionToken(
                context,
                ComponentName(context, PlaybackService::class.java)
            )
        }
    }
}
