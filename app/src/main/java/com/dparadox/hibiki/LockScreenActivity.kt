package com.dparadox.hibiki

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.data.ThemeMode
import com.dparadox.hibiki.data.ThemeSettingsStore
import com.dparadox.hibiki.data.VisualizerSettingsStore
import com.dparadox.hibiki.data.formatDuration
import com.dparadox.hibiki.player.PlayerController
import com.dparadox.hibiki.ui.AlbumArtUri
import com.dparadox.hibiki.ui.BottomWaveVisualizer
import com.dparadox.hibiki.ui.HibikiTheme

/**
 * Ambient lock-screen visualizer. Shown over the keyguard while music
 * plays: album art, title/artist, transport controls and the same slow
 * bottom-wave FFT visualizer as the now-playing screen (not a circle).
 *
 * Uses setShowWhenLocked (API 27+) so it displays over a secure
 * PIN/pattern lock without unlocking the phone; no overlay permission
 * is involved. It finishes itself when the user unlocks the phone.
 */
class LockScreenActivity : ComponentActivity() {

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        // Keep the ambient screen awake while it is showing.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT))

        ThemeSettingsStore.init(this)
        VisualizerSettingsStore.init(this)
        setContent {
            val theme by ThemeSettingsStore.settings.collectAsState()
            // Lock screen stays dark/AMOLED even if the app theme is Light.
            HibikiTheme(
                mode = if (theme.mode == ThemeMode.LIGHT) ThemeMode.DARK
                else theme.mode,
                liquidGlass = theme.liquidGlass
            ) {
                LockScreenContent()
            }
        }
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(unlockReceiver)
        } catch (e: Exception) {
            // Already unregistered.
        }
        super.onDestroy()
    }

}

@Composable
private fun LockScreenContent() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val controller = remember { PlayerController(context) }
    LaunchedEffect(Unit) { controller.connect() }
    DisposableEffect(Unit) {
        onDispose { controller.release() }
    }
    val state by controller.state.collectAsState()
    val visSettings by VisualizerSettingsStore.settings.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF14101F), Color(0xFF241A38), Color(0xFF14101F))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Hibiki · 響き",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.75f)
            )
            Spacer(Modifier.height(36.dp))
            AlbumArtUri(
                artworkUri = state.artworkUri,
                size = 260.dp,
                cornerRadius = 32.dp
            )
            Spacer(Modifier.height(28.dp))
            Text(
                text = state.title ?: "Nothing playing",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = state.artist ?: "",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            // Draggable seek/progress bar.
            var scrubbing by remember { mutableStateOf(false) }
            var scrubFraction by remember { mutableFloatStateOf(0f) }
            val duration = state.durationMs
            val progress = if (duration > 0) {
                (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
            } else 0f
            Slider(
                value = if (scrubbing) scrubFraction else progress,
                onValueChange = {
                    scrubbing = true
                    scrubFraction = it
                },
                onValueChangeFinished = {
                    if (duration > 0) {
                        controller.seekTo((scrubFraction * duration).toLong())
                    }
                    scrubbing = false
                },
                enabled = duration > 0,
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = formatDuration(
                        if (scrubbing) (scrubFraction * duration).toLong()
                        else state.positionMs
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatDuration(duration),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = { controller.seekBy(-10_000L) }) {
                    Icon(
                        Icons.Filled.Replay10,
                        contentDescription = "Back 10 seconds",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                IconButton(onClick = { controller.previous() }) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                }
                Spacer(Modifier.size(20.dp))
                FilledIconButton(
                    onClick = { controller.togglePlayPause() },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.size(80.dp)
                ) {
                    AnimatedContent(
                        targetState = state.isPlaying,
                        transitionSpec = {
                            (fadeIn() + scaleIn(initialScale = 0.7f)) togetherWith fadeOut()
                        },
                        label = "lockPlayPause"
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) Icons.Filled.Pause
                            else Icons.Filled.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play",
                            modifier = Modifier.size(42.dp)
                        )
                    }
                }
                Spacer(Modifier.size(20.dp))
                IconButton(onClick = { controller.next() }) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                }
                IconButton(onClick = { controller.seekBy(10_000L) }) {
                    Icon(
                        Icons.Filled.Forward10,
                        contentDescription = "Forward 10 seconds",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "Unlock to open Hibiki",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.45f)
            )
            Spacer(Modifier.height(72.dp))
        }

        // Same slow bottom-wave FFT visualizer (not a circle),
        // respecting the on/off + size settings.
        if (visSettings.enabled) {
            BottomWaveVisualizer(
                isPlaying = state.isPlaying,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height((72f * visSettings.sizeScale).dp)
            )
        }
    }
}
