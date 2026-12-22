package com.dparadox.hibiki.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Size
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.data.Song
import com.dparadox.hibiki.data.VisualizerColorMode
import com.dparadox.hibiki.data.VisualizerSettingsStore
import com.dparadox.hibiki.data.VisualizerStyle
import com.dparadox.hibiki.player.VisualizerBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Album art with a soft Material 3 placeholder when a song has none.
 * With [companionFallback], a song without thumbnail shows the
 * selected companion character's face instead of the plain note icon
 * (real album art always wins when present). With
 * [companionInteractive] (Now Playing), tapping that face cycles her
 * expression happy -> shy -> angry with the same bounce/crossfade as
 * the greeting face.
 */
@Composable
fun AlbumArt(
    song: Song?,
    size: Dp,
    cornerRadius: Dp = 16.dp,
    modifier: Modifier = Modifier,
    companionFallback: Boolean = false,
    companionInteractive: Boolean = false
) {
    val context = LocalContext.current
    var bitmap by remember(song?.id) { mutableStateOf<Bitmap?>(null) }
    // Distinguishes "still loading" from "song truly has no art", so
    // the companion face never flashes before real art arrives.
    var loadFinished by remember(song?.id) { mutableStateOf(false) }

    LaunchedEffect(song?.id) {
        bitmap = null
        loadFinished = false
        val current = song ?: run {
            loadFinished = true
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(current.uri, Size(256, 256), null)
                } else {
                    context.contentResolver.openInputStream(current.albumArtUri)?.use {
                        BitmapFactory.decodeStream(it)
                    }
                }
            } catch (e: Exception) {
                try {
                    context.contentResolver.openInputStream(current.albumArtUri)?.use {
                        BitmapFactory.decodeStream(it)
                    }
                } catch (e2: Exception) {
                    null
                }
            }
        }
        bitmap = loaded
        loadFinished = true
    }

    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.secondaryContainer
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = song?.album ?: "Album art",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (companionFallback && song != null && loadFinished) {
            CompanionArtFallback(
                size = size,
                interactive = companionInteractive
            )
        } else {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(size * 0.45f)
            )
        }
    }
}

/**
 * Companion face shown in place of missing album art. Follows the
 * selected companion (Auto rotation included) whether Waifu Theme UI
 * is on or off. Expression starts from the time of day; when
 * [interactive], tapping cycles happy -> shy -> angry (override
 * resets when the time slot changes), with CompanionFace's bounce
 * and crossfade, same as the greeting face.
 */
@Composable
private fun CompanionArtFallback(size: Dp, interactive: Boolean) {
    val companion = rememberCurrentCompanion()
    val timeExpression = rememberTimeExpression()
    var tapExpression by remember(timeExpression, companion.choice) {
        mutableStateOf<CompanionExpression?>(null)
    }
    CompanionFace(
        character = companion,
        size = size * 0.74f,
        ringWidth = if (size > 100.dp) 3.dp else 1.dp,
        expression = tapExpression ?: timeExpression,
        onTap = if (interactive) {
            { tapExpression = (tapExpression ?: timeExpression).next() }
        } else {
            null
        }
    )
}

/**
 * Bottom wave visualizer along the bottom edge (never a circle), driven
 * by the real FFT tap of the playing audio. Two styles, user selectable:
 * BEAM = one long smooth rounded bar per band; BOX = each band segmented
 * into small stacked boxes/cubes with gaps, LED-style. Color is either a
 * user-picked static color or automatic smooth RGB hue cycling.
 * Slow spring smoothing keeps the motion calm; when paused, bars settle.
 *
 * With [preview] = true it animates with a gentle synthetic wave instead
 * of the FFT bus, for the settings live preview.
 */
@Composable
fun BottomWaveVisualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    preview: Boolean = false
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { VisualizerSettingsStore.init(context) }
    val settings by VisualizerSettingsStore.settings.collectAsState()
    val busLevels by VisualizerBus.levels.collectAsState()

    // Smooth RGB hue cycling (only animated in RGB mode).
    val rgbTransition = rememberInfiniteTransition(label = "visRgb")
    val hue by rgbTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "visHue"
    )
    // Synthetic wave phase for the settings preview.
    val previewPhase by rgbTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * kotlin.math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "visPreviewPhase"
    )

    val playFactor by animateFloatAsState(
        targetValue = if (isPlaying || preview) 1f else 0.12f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "wavePlayFactor"
    )

    // Waifu Theme UI: wave follows the character palette unless RGB.
    val waifuPrimary = MaterialTheme.colorScheme.primary
    val baseColor = when {
        settings.colorMode == VisualizerColorMode.RGB ->
            Color.hsv(hue, 0.72f, 1f)
        LocalWaifuTheme.current -> waifuPrimary
        else -> Color(settings.staticColorArgb)
    }
    val levels: FloatArray = if (preview) {
        FloatArray(36) { i ->
            val a = kotlin.math.sin(previewPhase + i * 0.55f)
            val b = kotlin.math.sin(previewPhase * 1.7f - i * 0.32f)
            (0.45f + 0.32f * a + 0.23f * b).coerceIn(0.05f, 1f)
        }
    } else {
        busLevels
    }

    Canvas(modifier = modifier) {
        val bars = levels.size
        if (bars == 0) return@Canvas
        val gap = size.width * 0.012f
        val barWidth = (size.width - gap * (bars + 1)) / bars
        val maxHeight = size.height
        val minHeight = 4f
        for (i in 0 until bars) {
            // Gentle center-weighted envelope so edges stay calmer.
            val envelope = 0.55f + 0.45f *
                kotlin.math.sin(kotlin.math.PI * (i + 0.5) / bars).toFloat()
            val level = (levels[i] * playFactor * envelope).coerceIn(0f, 1f)
            val x = gap + i * (barWidth + gap)
            when (settings.style) {
                VisualizerStyle.BEAM -> {
                    val barHeight = minHeight + level * (maxHeight - minHeight)
                    val y = size.height - barHeight
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                baseColor.copy(alpha = 0.95f),
                                baseColor.copy(alpha = 0.45f)
                            ),
                            startY = y,
                            endY = size.height
                        ),
                        topLeft = Offset(x, y),
                        size = DrawSize(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
                VisualizerStyle.BOX -> {
                    // Segmented cubes: square-ish boxes stacked with gaps.
                    val boxGap = (barWidth * 0.38f).coerceAtLeast(2.5f)
                    val boxHeight = (barWidth * 0.92f).coerceAtLeast(5f)
                    val rows = ((maxHeight + boxGap) / (boxHeight + boxGap))
                        .toInt().coerceAtLeast(1)
                    val filled = (level * rows).toInt()
                        .coerceIn(if (level > 0.02f) 1 else 0, rows)
                    for (row in 0 until filled) {
                        val y = size.height - (row + 1) * boxHeight - row * boxGap
                        if (y < -boxHeight) break
                        // Brighter toward the top of the stack.
                        val frac = if (rows <= 1) 1f else row.toFloat() / (rows - 1)
                        drawRoundRect(
                            color = baseColor.copy(alpha = 0.45f + 0.55f * frac),
                            topLeft = Offset(x, y),
                            size = DrawSize(barWidth, boxHeight),
                            cornerRadius = CornerRadius(2.5f, 2.5f)
                        )
                    }
                    if (filled == 0) {
                        // Resting single dim box so the row never vanishes.
                        drawRoundRect(
                            color = baseColor.copy(alpha = 0.30f),
                            topLeft = Offset(x, size.height - boxHeight),
                            size = DrawSize(barWidth, boxHeight),
                            cornerRadius = CornerRadius(2.5f, 2.5f)
                        )
                    }
                }
            }
        }
    }
}

/** Album art from a raw artwork Uri (lock screen, where no Song row exists). */
@Composable
fun AlbumArtUri(
    artworkUri: android.net.Uri?,
    size: Dp,
    cornerRadius: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var bitmap by remember(artworkUri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(artworkUri) {
        bitmap = null
        val uri = artworkUri ?: return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(uri, Size(512, 512), null)
                } else {
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it)
                    }
                }
            } catch (e: Exception) {
                try {
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it)
                    }
                } catch (e2: Exception) {
                    null
                }
            }
        }
    }
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.secondaryContainer
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Album art",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(size * 0.45f)
            )
        }
    }
}

/** Song info / details dialog (title, artist, album, duration). */
@Composable
fun SongDetailsDialog(song: Song, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                androidx.compose.material3.Text("Close")
            }
        },
        title = { androidx.compose.material3.Text(song.title) },
        text = {
            androidx.compose.foundation.layout.Column {
                AlbumArt(song = song, size = 120.dp, cornerRadius = 20.dp)
                androidx.compose.foundation.layout.Spacer(
                    Modifier.size(14.dp)
                )
                DetailLine("Artist", song.artist)
                DetailLine("Album", song.album.ifBlank { "—" })
                DetailLine(
                    "Duration",
                    com.dparadox.hibiki.data.formatDuration(song.durationMs)
                )
            }
        }
    )
}

@Composable
private fun DetailLine(label: String, value: String) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.padding(vertical = 3.dp)
    ) {
        androidx.compose.material3.Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(width = 84.dp, height = 20.dp)
        )
        androidx.compose.material3.Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
        )
    }
}

/** Create-playlist name dialog. */
@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text("New playlist") },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { androidx.compose.material3.Text("Playlist name") },
                singleLine = true
            )
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = { onCreate(name) },
                enabled = name.isNotBlank()
            ) { androidx.compose.material3.Text("Create") }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                androidx.compose.material3.Text("Cancel")
            }
        }
    )
}

/**
 * "Add to playlist" picker: existing playlists + create-new.
 * [onPicked] receives a message to toast.
 */
@Composable
fun AddToPlaylistDialog(
    song: Song,
    onDismiss: () -> Unit,
    onPicked: (String) -> Unit
) {
    val playlists by com.dparadox.hibiki.data.PlaylistStore.playlists
        .collectAsState()
    var showCreate by remember { mutableStateOf(false) }
    if (showCreate) {
        CreatePlaylistDialog(
            onDismiss = { showCreate = false },
            onCreate = { name ->
                val playlist = com.dparadox.hibiki.data.PlaylistStore.create(name)
                com.dparadox.hibiki.data.PlaylistStore.addSong(playlist.id, song)
                showCreate = false
                onPicked("Added to ${playlist.name}")
                onDismiss()
            }
        )
        return
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text("Add to playlist") },
        text = {
            androidx.compose.foundation.layout.Column {
                if (playlists.isEmpty()) {
                    androidx.compose.material3.Text(
                        text = "No playlists yet. Create your first one.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                playlists.forEach { playlist ->
                    androidx.compose.material3.TextButton(
                        onClick = {
                            val added = com.dparadox.hibiki.data.PlaylistStore
                                .addSong(playlist.id, song)
                            onPicked(
                                if (added) "Added to ${playlist.name}"
                                else "Already in ${playlist.name}"
                            )
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        androidx.compose.material3.Text(
                            text = "${playlist.name}  ·  ${playlist.entries.size} songs",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                androidx.compose.material3.TextButton(
                    onClick = { showCreate = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    androidx.compose.material3.Text(
                        text = "+  New playlist",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                androidx.compose.material3.Text("Cancel")
            }
        }
    )
}
