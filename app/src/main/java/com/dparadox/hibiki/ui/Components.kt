package com.dparadox.hibiki.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.util.Size
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
    // Key by id + URI + albumId, not id alone: the same id can
    // reappear with a different URI / album (playlist entry vs
    // library row, folder song), and id-only keys showed the
    // previous song's art (or face) for the new one.
    val artKey = song?.let { "${it.id}|${it.uri}|${it.albumId}" }
    var bitmap by remember(artKey) { mutableStateOf<Bitmap?>(null) }
    // Distinguishes "still loading" from "song truly has no art", so
    // the companion face never flashes before real art arrives.
    var loadFinished by remember(artKey) { mutableStateOf(false) }

    LaunchedEffect(artKey) {
        bitmap = null
        loadFinished = false
        val current = song ?: run {
            loadFinished = true
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            // albumArtUri is null when albumId <= 0 (no real album
            // art). loadThumbnail(song.uri) above still finds
            // embedded covers for folder / playlist songs; only the
            // bogus ".../albumart/0" stream attempt is skipped, so a
            // song with truly no art reaches the companion face
            // fallback instead of a provider placeholder.
            val albumArtUri = current.albumArtUri
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(current.uri, Size(256, 256), null)
                } else if (albumArtUri != null) {
                    context.contentResolver.openInputStream(albumArtUri)?.use {
                        BitmapFactory.decodeStream(it)
                    }
                } else {
                    null
                }
            } catch (e: Exception) {
                try {
                    if (albumArtUri != null) {
                        context.contentResolver.openInputStream(albumArtUri)?.use {
                            BitmapFactory.decodeStream(it)
                        }
                    } else {
                        null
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
    // Register as a visible FFT surface only while the host
    // activity is started (in-app and lock-screen waves). When
    // the app is backgrounded / screen off, the composition can
    // outlive visibility, so lifecycle - not composition - gates
    // the FFT tap. The synthetic Settings preview never registers.
    DisposableEffect(context, preview) {
        if (preview) {
            onDispose { }
        } else {
            var acquired = false
            fun acquire() {
                if (!acquired) {
                    acquired = true
                    VisualizerBus.acquireSurface()
                }
            }
            fun release() {
                if (acquired) {
                    acquired = false
                    VisualizerBus.releaseSurface()
                }
            }
            val lifecycle =
                (context as? androidx.activity.ComponentActivity)
                    ?.lifecycle
            val observer =
                androidx.lifecycle.LifecycleEventObserver { _, event ->
                    when (event) {
                        androidx.lifecycle.Lifecycle.Event.ON_START ->
                            acquire()
                        androidx.lifecycle.Lifecycle.Event.ON_STOP ->
                            release()
                        else -> Unit
                    }
                }
            if (lifecycle != null) {
                if (lifecycle.currentState.isAtLeast(
                        androidx.lifecycle.Lifecycle.State.STARTED
                    )
                ) {
                    acquire()
                }
                lifecycle.addObserver(observer)
            } else {
                acquire()
            }
            onDispose {
                lifecycle?.removeObserver(observer)
                release()
            }
        }
    }

    // Smooth RGB hue cycling (only animated in RGB mode).
    val rgbTransition = rememberInfiniteTransition(label = "visRgb")
    val hue by rgbTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = (9000 / settings.speed).toInt().coerceAtLeast(1000), easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "visHue"
    )
    // Synthetic wave phase for the settings preview.
    val previewPhase by rgbTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * kotlin.math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = (2400 / settings.speed).toInt().coerceAtLeast(300), easing = LinearEasing),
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

    // Waifu Theme UI: wave is fixed to the character theme color.
    // Auto RGB cycling only applies in the main/normal theme.
    val waifuPrimary = MaterialTheme.colorScheme.primary
    val baseColor = when {
        LocalWaifuTheme.current -> waifuPrimary
        settings.colorMode == VisualizerColorMode.RGB ->
            Color.hsv(hue, 0.72f, 1f)
        else -> Color(settings.staticColorArgb)
    }
    val levels: FloatArray = if (preview) {
        FloatArray(36) { i ->
            val d = kotlin.math.abs(i - 17.5f)
            val a = kotlin.math.sin(previewPhase + d * 0.55f)
            val b = kotlin.math.sin(previewPhase * 1.7f - d * 0.32f)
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
            // No centre envelope: treble corners must jump as
            // freely as the bass centre.
            val level = (levels[i] * playFactor).coerceIn(0f, 1f)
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
                    val filled = (level * rows + 0.5f).toInt()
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

/**
 * Album art from a raw artwork Uri (lock screen / queue, where no
 * Song row exists). [hasArtwork] = false means the song has no
 * album art at all (albumId <= 0): any URI is ignored and the
 * companion face fallback shows immediately, consistently with
 * the player, instead of trying to decode a bogus artwork URI.
 */
@Composable
fun AlbumArtUri(
    artworkUri: android.net.Uri?,
    size: Dp,
    cornerRadius: Dp = 24.dp,
    modifier: Modifier = Modifier,
    companionFallback: Boolean = false,
    companionInteractive: Boolean = false,
    hasArtwork: Boolean = artworkUri != null
) {
    val context = LocalContext.current
    val effectiveUri = if (hasArtwork) artworkUri else null
    var bitmap by remember(effectiveUri) { mutableStateOf<Bitmap?>(null) }
    var loadFinished by remember(effectiveUri) { mutableStateOf(false) }
    LaunchedEffect(effectiveUri) {
        bitmap = null
        loadFinished = false
        val uri = effectiveUri ?: run {
            loadFinished = true
            return@LaunchedEffect
        }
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
                contentDescription = "Album art",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (companionFallback && loadFinished) {
            // No thumbnail (or undecodable artwork URI): companion
            // face like the player, never the plain music note.
            CompanionArtFallback(size = size, interactive = companionInteractive)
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


/** One row of [HibikiPopupMenu]. */
data class HibikiMenuItem(
    val label: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    // Destructive rows (Delete etc.) render in the error color.
    // Callers may set this explicitly; a label starting with
    // "Delete" is also treated as destructive as a safety net.
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

/**
 * Positions [HibikiPopupMenu] below its anchor when there is room,
 * flips it above the anchor when there is not (song rows near the
 * bottom of the list), aligns the card's end edge with the anchor,
 * and clamps the card inside the window with an 8 dp margin on
 * every side so the panel is never cut off by a screen edge.
 *
 * [shadowPaddingPx] is the transparent padding around the card
 * that keeps its shadow from being clipped. It is compensated
 * here, so the visible card (not the padded box) sits [gapPx]
 * from the anchor and flush with its end edge; the clamp
 * likewise applies to the card, letting the transparent padding
 * reach the window edge (margin == padding, so the padded box
 * itself never needs to go off-window).
 */
private class HibikiPopupPositionProvider(
    private val marginPx: Int,
    private val gapPx: Int,
    private val shadowPaddingPx: Int
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val minX = marginPx - shadowPaddingPx
        val maxX = maxOf(
            minX,
            windowSize.width - marginPx - popupContentSize.width +
                shadowPaddingPx
        )
        val x = (anchorBounds.right - popupContentSize.width +
            shadowPaddingPx).coerceIn(minX, maxX)
        val belowY = anchorBounds.bottom + gapPx - shadowPaddingPx
        val aboveY = anchorBounds.top - gapPx -
            popupContentSize.height + shadowPaddingPx
        // Fit checks are about the visible card, i.e. the padded
        // window shrunk by the shadow padding on each side.
        val fitsBelow = belowY + popupContentSize.height -
            shadowPaddingPx <= windowSize.height - marginPx
        val fitsAbove = aboveY + shadowPaddingPx >= marginPx
        val spaceBelow = windowSize.height - marginPx -
            (anchorBounds.bottom + gapPx)
        val spaceAbove = anchorBounds.top - gapPx - marginPx
        val y = when {
            fitsBelow -> belowY
            fitsAbove -> aboveY
            // Neither side fits fully: take the roomier side; the
            // card height is capped to that space and scrolls.
            spaceAbove > spaceBelow -> aboveY
            else -> belowY
        }
        val minY = marginPx - shadowPaddingPx
        val maxY = maxOf(
            minY,
            windowSize.height - marginPx - popupContentSize.height +
                shadowPaddingPx
        )
        return IntOffset(x, y.coerceIn(minY, maxY))
    }
}

/**
 * Redesigned popup menu (approved prototype): theme-tinted
 * translucent panel, large curved corners, accent border and
 * accent icon chips. A custom Dialog + Card is used instead of
 * DropdownMenu so the panel really matches the character theme
 * instead of rendering as a plain black boxy menu.
 *
 * The panel flips above its anchor near the bottom of the window,
 * is clamped to an 8 dp window margin, is at most 300 dp wide (and
 * never wider than its container minus 32 dp), and its height is
 * capped to the space on the roomier side of the anchor inside
 * the actual window/container (split-screen safe), not the full
 * screen height. The header stays fixed while only the item list
 * scrolls, and a small padding around the card keeps most of its
 * shadow from being clipped; that padding is compensated in the
 * position provider so it does not offset the visible card from
 * the anchor. Disabled rows dim their chip and label; destructive
 * rows use the error color. Must be composed inside the anchor's
 * Box (next to the button that opens it), like DropdownMenu.
 *
 * Real backdrop blur: this is a full-screen Dialog (not a Popup)
 * whose window gets FLAG_BLUR_BEHIND + blurBehindRadius and a dim
 * on Android 12+ (API 31), so the system blurs and dims whatever
 * is behind the whole dialog window; a translucent theme gradient
 * scrim is drawn over that, and the card itself is slightly more
 * transparent when cross-window blur is actually enabled, so the
 * frosted backdrop shows through the panel. Modifier.blur could
 * never do this: it only blurs a composable's own content, never
 * what is behind its window. On older Android, or when the
 * device/user has cross-window blur disabled
 * (WindowManager.isCrossWindowBlurEnabled), the same dialog falls
 * back to window dim + gradient scrim + a more opaque translucent
 * card, with no blur.
 *
 * Positioning inside the dialog: the content is one full-screen
 * custom Layout that measures the card first, then places it with
 * the same flip/clamp math the old Popup position provider used,
 * so there is no first-frame jump. This relies on the dialog
 * window sharing the activity window's coordinate origin: the
 * activity is edge-to-edge and the dialog sets
 * decorFitsSystemWindows = false + MATCH_PARENT size, so anchor
 * bounds measured with positionInWindow in the activity line up
 * with dialog content coordinates (also in split-screen, where
 * both windows are confined to the same task bounds). Taps on the
 * scrim dismiss; taps on the card are consumed so they do not.
 */
@Composable
fun BoxScope.HibikiPopupMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    items: List<HibikiMenuItem>,
    header: (@Composable () -> Unit)? = null
) {
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    // Anchor bounds in window coordinates, tracked even while the
    // menu is closed so the height cap is known on the first frame
    // it opens. The probe overlays the anchor (the icon button this
    // menu is composed next to) and draws / intercepts nothing.
    var anchorBounds by remember { mutableStateOf<IntRect?>(null) }
    // Bounds of the root container (the activity window content)
    // in window coordinates, tracked the same way. The height cap
    // below uses this instead of the full screen height, so the
    // popup also fits in split-screen / multi-window, where the
    // screen height is taller than the app's window.
    var containerBounds by remember { mutableStateOf<IntRect?>(null) }
    Box(
        modifier = Modifier
            .matchParentSize()
            .onGloballyPositioned { coordinates ->
                val pos = coordinates.positionInWindow()
                val bounds = IntRect(
                    left = pos.x.toInt(),
                    top = pos.y.toInt(),
                    right = pos.x.toInt() + coordinates.size.width,
                    bottom = pos.y.toInt() + coordinates.size.height
                )
                if (bounds != anchorBounds) anchorBounds = bounds
                var root = coordinates
                while (root.parentLayoutCoordinates != null) {
                    root = root.parentLayoutCoordinates!!
                }
                val rootPos = root.positionInWindow()
                val rootBounds = IntRect(
                    left = rootPos.x.toInt(),
                    top = rootPos.y.toInt(),
                    right = rootPos.x.toInt() + root.size.width,
                    bottom = rootPos.y.toInt() + root.size.height
                )
                if (rootBounds != containerBounds) {
                    containerBounds = rootBounds
                }
            }
    )
    if (!expanded) return

    val marginPx = with(density) { 8.dp.roundToPx() }
    val gapPx = with(density) { 4.dp.roundToPx() }
    // Small shadow padding (was 16 dp, which visibly offset the
    // card from its anchor). The position provider compensates
    // for it, and the slightly lower elevation below keeps the
    // shadow inside this padding in most cases.
    val shadowPadding = 8.dp
    val shadowPaddingPx = with(density) { shadowPadding.roundToPx() }
    val positionProvider = remember(marginPx, gapPx, shadowPaddingPx) {
        HibikiPopupPositionProvider(marginPx, gapPx, shadowPaddingPx)
    }
    val container = containerBounds
    // Width: 300 dp, but never wider than the container (falling
    // back to the screen before first measure) minus 32 dp.
    val containerWidthDp = if (container != null) {
        with(density) { container.width.toDp() }
    } else {
        configuration.screenWidthDp.dp
    }
    val cardWidth = minOf(
        300.dp,
        (containerWidthDp - 32.dp).coerceAtLeast(200.dp)
    )
    // Height cap: the roomier side of the anchor (below vs above)
    // inside the container, minus the shadow padding around the
    // card; falls back to a screen-relative cap before the anchor
    // and container have been measured.
    val anchor = anchorBounds
    val availablePx = if (anchor != null && container != null) {
        maxOf(
            container.bottom - marginPx - (anchor.bottom + gapPx),
            anchor.top - gapPx - marginPx - container.top
        )
    } else {
        val windowHeightPx = with(density) {
            configuration.screenHeightDp.dp.roundToPx()
        }
        if (anchor != null) {
            maxOf(
                windowHeightPx - marginPx - (anchor.bottom + gapPx),
                anchor.top - gapPx - marginPx
            )
        } else {
            windowHeightPx - 2 * marginPx
        }
    }
    val cardMaxHeight = with(density) {
        (availablePx - shadowPadding.roundToPx() * 2).toDp()
    }.coerceIn(160.dp, 560.dp)

    val context = LocalContext.current
    // True only when the system will really blur behind the
    // dialog window: Android 12+ and cross-window blur not
    // disabled by the device/user (battery saver, developer
    // option, low-end GPU). Otherwise dim + scrim fallback.
    val blurEnabled = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(WindowManager::class.java)
                ?.isCrossWindowBlurEnabled == true
        } else {
            false
        }
    }
    val blurRadiusPx = with(density) { 28.dp.roundToPx() }
    // Lighter window dim when blur does the separation work;
    // a stronger dim carries the no-blur fallback on its own.
    val dimAmount = if (blurEnabled) 0.25f else 0.55f
    // Stable tap-detector key below, always calling the latest
    // onDismiss even if the call site recomposes while open.
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            // The content covers the whole window, so there is no
            // "outside" for the dialog itself; the scrim tap
            // detector below handles tap-outside-to-dismiss.
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            // Share the edge-to-edge activity window's origin so
            // anchor bounds line up with dialog coordinates.
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow =
            (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            val window = dialogWindow ?: return@SideEffect
            val attrs = window.attributes
            val blurRadius = if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.S
            ) {
                blurRadiusPx
            } else {
                0
            }
            val needsUpdate =
                attrs.width != ViewGroup.LayoutParams.MATCH_PARENT ||
                    attrs.height != ViewGroup.LayoutParams.MATCH_PARENT ||
                    attrs.gravity != (Gravity.TOP or Gravity.START) ||
                    attrs.dimAmount != dimAmount ||
                    attrs.windowAnimations != 0 ||
                    (attrs.flags and WindowManager.LayoutParams
                        .FLAG_DIM_BEHIND) == 0 ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        ((attrs.flags and WindowManager.LayoutParams
                            .FLAG_BLUR_BEHIND) == 0 ||
                            attrs.blurBehindRadius != blurRadius))
            if (needsUpdate) {
                // Transparent window background so the blurred /
                // dimmed backdrop shows through scrim and card.
                window.setBackgroundDrawable(
                    ColorDrawable(android.graphics.Color.TRANSPARENT)
                )
                attrs.width = ViewGroup.LayoutParams.MATCH_PARENT
                attrs.height = ViewGroup.LayoutParams.MATCH_PARENT
                attrs.gravity = Gravity.TOP or Gravity.START
                attrs.x = 0
                attrs.y = 0
                attrs.dimAmount = dimAmount
                // No dialog enter/exit animation: the old Popup
                // appeared instantly, keep that feel.
                attrs.windowAnimations = 0
                attrs.flags = attrs.flags or
                    WindowManager.LayoutParams.FLAG_DIM_BEHIND
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    // Real cross-window backdrop blur (Android 12+).
                    // Set even if currently disabled system-wide:
                    // the system then simply ignores it, and the
                    // dim + scrim fallback above still applies.
                    attrs.flags = attrs.flags or
                        WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                    attrs.blurBehindRadius = blurRadius
                }
                window.attributes = attrs
            }
        }
        Layout(
            content = {
                // Padding around the card so its elevation shadow
                // is drawn inside the window instead of being
                // clipped flat. The tap detector consumes taps on
                // the card (header / empty areas) so they do not
                // fall through to the dismissing scrim; row clicks
                // and list scrolling still win their gestures.
                Box(
                    modifier = Modifier
                        .padding(shadowPadding)
                        .pointerInput(Unit) {
                            detectTapGestures { }
                        }
                ) {
                    Card(
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                                .copy(alpha = if (blurEnabled) 0.84f else 0.97f)
                        ),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        ),
                        elevation = CardDefaults.cardElevation(
                            defaultElevation = 10.dp
                        ),
                        modifier = Modifier
                            .widthIn(max = cardWidth)
                            .width(cardWidth)
                            .heightIn(max = cardMaxHeight)
                    ) {
                        Box(
                            modifier = Modifier.background(
                                Brush.verticalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer
                                            .copy(alpha = 0.55f),
                                        MaterialTheme.colorScheme.surface
                                            .copy(alpha = 0.10f)
                                    )
                                )
                            )
                        ) {
                            Column {
                                // Header stays outside the scroll area so the
                                // song title / metadata never scroll away.
                                if (header != null) {
                                    header()
                                }
                                Column(
                                    modifier = Modifier
                                        .verticalScroll(rememberScrollState())
                                        .padding(
                                            start = 10.dp, end = 10.dp,
                                            top = if (header != null) 2.dp else 10.dp,
                                            bottom = 10.dp
                                        ),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    items.forEach { item ->
                                        val destructive = item.destructive ||
                                            item.label.startsWith(
                                                "Delete", ignoreCase = true
                                            )
                                        val contentColor = when {
                                            !item.enabled -> MaterialTheme
                                                .colorScheme.onSurfaceVariant
                                                .copy(alpha = 0.45f)
                                            destructive -> MaterialTheme
                                                .colorScheme.error
                                            else -> MaterialTheme
                                                .colorScheme.onSurface
                                        }
                                        val chipColor = when {
                                            !item.enabled -> MaterialTheme
                                                .colorScheme.surfaceVariant
                                                .copy(alpha = 0.40f)
                                            destructive -> MaterialTheme
                                                .colorScheme.errorContainer
                                                .copy(alpha = 0.85f)
                                            else -> MaterialTheme
                                                .colorScheme.primaryContainer
                                                .copy(alpha = 0.85f)
                                        }
                                        val chipIconColor = when {
                                            !item.enabled -> MaterialTheme
                                                .colorScheme.onSurfaceVariant
                                                .copy(alpha = 0.40f)
                                            destructive -> MaterialTheme
                                                .colorScheme.error
                                            else -> MaterialTheme
                                                .colorScheme.primary
                                        }
                                        Row(
                                            verticalAlignment =
                                                Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(18.dp))
                                                .clickable(enabled = item.enabled) {
                                                    onDismiss()
                                                    item.onClick()
                                                }
                                                .padding(
                                                    horizontal = 10.dp,
                                                    vertical = 9.dp
                                                )
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(chipColor),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = item.icon,
                                                    contentDescription = null,
                                                    tint = chipIconColor,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                text = item.label,
                                                style = MaterialTheme
                                                    .typography.bodyLarge,
                                                fontWeight = FontWeight.Medium,
                                                color = contentColor
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                // Theme-tinted gradient scrim over the blurred /
                // dimmed backdrop.
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary
                                .copy(alpha = 0.08f),
                            Color.Black.copy(alpha = 0.20f)
                        )
                    )
                )
                .pointerInput(Unit) {
                    detectTapGestures { currentOnDismiss() }
                }
        ) { measurables, constraints ->
            // Dialog window is MATCH_PARENT, so constraints are
            // bounded; fall back to the container / screen size
            // rather than laying out at an unbounded size.
            val windowSize = IntSize(
                width = if (constraints.hasBoundedWidth) {
                    constraints.maxWidth
                } else {
                    container?.width ?: with(density) {
                        configuration.screenWidthDp.dp.roundToPx()
                    }
                },
                height = if (constraints.hasBoundedHeight) {
                    constraints.maxHeight
                } else {
                    container?.height ?: with(density) {
                        configuration.screenHeightDp.dp.roundToPx()
                    }
                }
            )
            val placeable = measurables.first().measure(
                Constraints(
                    maxWidth = windowSize.width,
                    maxHeight = windowSize.height
                )
            )
            // Anchor should always be measured (the probe is
            // composed even while closed); fall back to the top
            // end corner rather than crashing if it is not.
            val anchorForPosition = anchorBounds ?: IntRect(
                left = windowSize.width,
                top = 0,
                right = windowSize.width,
                bottom = 0
            )
            // Same flip / clamp / end-alignment math as the old
            // Popup, now placing the measured card inside the
            // full-screen dialog in a single layout pass.
            val offset = positionProvider.calculatePosition(
                anchorBounds = anchorForPosition,
                windowSize = windowSize,
                layoutDirection = layoutDirection,
                popupContentSize = IntSize(
                    placeable.width,
                    placeable.height
                )
            )
            layout(windowSize.width, windowSize.height) {
                placeable.place(offset.x, offset.y)
            }
        }
    }
}
