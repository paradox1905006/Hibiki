package com.dparadox.hibiki.ui

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dparadox.hibiki.data.formatDuration
import com.dparadox.hibiki.player.PlayerUiState
import com.dparadox.hibiki.player.VideoState
import com.dparadox.hibiki.player.VideoSwitch
import kotlinx.coroutines.delay

private const val PREFS = "hibiki_prefs"
private const val KEY_HEIGHT = "video_quality_height"

/** The quality the user last picked; 480p until they pick one. */
fun preferredVideoHeight(context: Context): Int =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_HEIGHT, 480)

/**
 * The picture itself. A TextureView, because unlike a SurfaceView it
 * can be clipped to rounded corners.
 */
@Composable
fun VideoSurface(modifier: Modifier = Modifier, keepScreenOn: Boolean = false) {
    val context = LocalContext.current
    val view = remember { TextureView(context) }
    val activity = context.findActivity()
    DisposableEffect(view) {
        VideoSwitch.attach(view)
        // Player and lock screen share one output: whoever is in
        // front takes it back when it resumes.
        val lifecycle = (activity as? androidx.activity.ComponentActivity)?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) VideoSwitch.attach(view)
        }
        lifecycle?.addObserver(observer)
        onDispose {
            lifecycle?.removeObserver(observer)
            VideoSwitch.detach(view)
        }
    }
    AndroidView(
        factory = { view },
        update = { it.keepScreenOn = keepScreenOn },
        modifier = modifier
    )
}

/** Small round button drawn on top of the picture. */
@Composable
private fun OverlayButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .padding(6.dp)
            .size(36.dp)
            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

/** Loading ring on a dark disc, so it shows over any picture. */
@Composable
fun LoadingOverlay(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(72.dp)
            .background(Color.Black.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(modifier = Modifier.size(48.dp), color = Color.White)
    }
}

/** Video-only settings: quality and playback speed. */
@Composable
fun VideoSettingsDialog(
    video: VideoState,
    speed: Float,
    onSetSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Video settings") },
        text = {
            Column {
                Text("Quality", style = MaterialTheme.typography.titleSmall)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    video.qualities.forEach { quality ->
                        FilterChip(
                            selected = quality == video.selected,
                            onClick = {
                                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                                    .edit().putInt(KEY_HEIGHT, quality.height).apply()
                                VideoSwitch.selectQuality(quality)
                            },
                            label = { Text(quality.label) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Playback speed", style = MaterialTheme.typography.titleSmall)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { value ->
                        FilterChip(
                            selected = kotlin.math.abs(speed - value) < 0.01f,
                            onClick = { onSetSpeed(value) },
                            label = { Text("${value}x") }
                        )
                    }
                }
            }
        }
    )
}

/** The in-player video: rounded box with settings and full screen. */
@Composable
fun InlineVideo(
    playerState: PlayerUiState,
    videoAspect: Float,
    loading: Boolean,
    onSettings: () -> Unit,
    onFullScreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        // Fitted inside the 16:9 box: other shapes get bars, not stretched.
        VideoSurface(Modifier.aspectRatio(videoAspect), keepScreenOn = playerState.isPlaying)
        if (loading) LoadingOverlay()
        OverlayButton(
            Icons.Filled.Settings, "Video settings",
            Modifier.align(Alignment.TopEnd), onSettings
        )
        OverlayButton(
            Icons.Filled.Fullscreen, "Full screen",
            Modifier.align(Alignment.BottomEnd), onFullScreen
        )
    }
}

/** Full-screen video. Tap the picture to show or hide the controls. */
@Composable
fun FullScreenVideo(
    video: VideoState,
    playerState: PlayerUiState,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onClose: () -> Unit
) {
    val activity = LocalContext.current.findActivity()
    // Wide pictures turn the phone sideways; restored on close.
    val wide = video.aspect >= 1f
    DisposableEffect(activity, wide) {
        val previous = activity?.requestedOrientation
        if (wide) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        onDispose {
            if (previous != null) activity?.requestedOrientation = previous
        }
    }
    // A dialog keeps its old window size when the phone turns (the
    // black, shifted picture), so build a fresh one per orientation.
    val orientation = androidx.compose.ui.platform.LocalConfiguration.current.orientation
    androidx.compose.runtime.key(orientation) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val view = LocalView.current
        LaunchedEffect(window) {
            window ?: return@LaunchedEffect
            window.setLayout(
                android.view.WindowManager.LayoutParams.MATCH_PARENT,
                android.view.WindowManager.LayoutParams.MATCH_PARENT
            )
            WindowCompat.setDecorFitsSystemWindows(window, false)
            // Use the camera cutout side too.
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = android.view.WindowManager
                        .LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            WindowInsetsControllerCompat(window, view).apply {
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        var controls by remember { mutableStateOf(true) }
        var showSettings by remember { mutableStateOf(false) }
        var scrubbing by remember { mutableStateOf(false) }
        var scrub by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(controls, playerState.isPlaying, scrubbing, showSettings) {
            if (controls && playerState.isPlaying && !scrubbing && !showSettings) {
                delay(3_500)
                controls = false
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { controls = !controls },
            contentAlignment = Alignment.Center
        ) {
            VideoSurface(
                Modifier.aspectRatio(video.aspect),
                keepScreenOn = playerState.isPlaying
            )
            SwipeLevels(
                onTap = { controls = !controls },
                onSkip = { delta ->
                    val end = playerState.durationMs
                    var target = (playerState.positionMs + delta).coerceAtLeast(0L)
                    if (end > 0) target = target.coerceAtMost(end)
                    onSeek(target)
                }
            )
            if (playerState.isBuffering) LoadingOverlay()
            if (controls) {
                OverlayButton(
                    Icons.Filled.Settings, "Video settings",
                    Modifier.align(Alignment.TopEnd).padding(12.dp)
                ) { showSettings = true }
                if (!playerState.isBuffering) {
                    OverlayButton(
                        if (playerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        if (playerState.isPlaying) "Pause" else "Play",
                        Modifier.size(76.dp),
                        onTogglePlayPause
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    val duration = playerState.durationMs
                    val shown = if (scrubbing) (scrub * duration).toLong()
                    else playerState.positionMs
                    Text(formatDuration(shown), color = Color.White)
                    Spacer(Modifier.width(12.dp))
                    Slider(
                        value = if (scrubbing) scrub
                        else if (duration > 0) {
                            (playerState.positionMs.toFloat() / duration).coerceIn(0f, 1f)
                        } else 0f,
                        onValueChange = {
                            scrubbing = true
                            scrub = it
                        },
                        onValueChangeFinished = {
                            if (duration > 0) onSeek((scrub * duration).toLong())
                            scrubbing = false
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(formatDuration(duration), color = Color.White)
                    OverlayButton(Icons.Filled.FullscreenExit, "Exit full screen", onClick = onClose)
                }
            }
        }
        if (showSettings) {
            VideoSettingsDialog(video, playerState.speed, onSetSpeed) { showSettings = false }
        }
    }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/**
 * Swipe up or down: brightness on the left half, media volume on the
 * right half. Brightness lasts only while full screen is open.
 */
@Composable
private fun SwipeLevels(onTap: () -> Unit, onSkip: (Long) -> Unit) {
    // The gesture blocks outlive recompositions: read the latest.
    val tap by androidx.compose.runtime.rememberUpdatedState(onTap)
    val skip by androidx.compose.runtime.rememberUpdatedState(onSkip)
    val view = androidx.compose.ui.platform.LocalView.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val audio = remember {
        context.getSystemService(android.content.Context.AUDIO_SERVICE)
            as android.media.AudioManager
    }
    var label by remember { mutableStateOf<String?>(null) }
    var drags by remember { mutableStateOf(0) }
    LaunchedEffect(label, drags) {
        if (label != null) {
            kotlinx.coroutines.delay(900)
            label = null
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            // Double tap: left half goes back 10 s, right half forward.
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { tap() },
                    onDoubleTap = { at ->
                        val back = at.x < size.width / 2
                        skip(if (back) -10_000L else 10_000L)
                        label = if (back) "-10 seconds" else "+10 seconds"
                        drags++
                    }
                )
            }
            .pointerInput(Unit) {
                var left = false
                var level = 0f
                val window = (view.parent as? DialogWindowProvider)?.window
                val stream = android.media.AudioManager.STREAM_MUSIC
                detectVerticalDragGestures(
                    onDragStart = { start ->
                        left = start.x < size.width / 2
                        level = if (left) {
                            window?.attributes?.screenBrightness?.takeIf { it >= 0f }
                                ?: (android.provider.Settings.System.getInt(
                                    context.contentResolver,
                                    android.provider.Settings.System.SCREEN_BRIGHTNESS,
                                    128
                                ) / 255f).coerceIn(0f, 1f)
                        } else {
                            audio.getStreamVolume(stream).toFloat() /
                                audio.getStreamMaxVolume(stream).coerceAtLeast(1)
                        }
                    }
                ) { change, delta ->
                    change.consume()
                    // The full height covers the whole range.
                    level = (level - delta / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val percent = (level * 100).toInt()
                    if (left) {
                        window?.let { target ->
                            target.attributes = target.attributes.apply {
                                screenBrightness = level.coerceAtLeast(0.01f)
                            }
                        }
                        label = "Brightness $percent%"
                    } else {
                        val max = audio.getStreamMaxVolume(stream)
                        // Do Not Disturb can refuse the change.
                        runCatching {
                            audio.setStreamVolume(stream, kotlin.math.round(level * max).toInt(), 0)
                        }
                        label = "Volume $percent%"
                    }
                    drags++
                }
            },
        contentAlignment = Alignment.TopCenter
    ) {
        label?.let {
            androidx.compose.material3.Text(
                it,
                color = Color.White,
                modifier = Modifier
                    .padding(top = 32.dp)
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}
