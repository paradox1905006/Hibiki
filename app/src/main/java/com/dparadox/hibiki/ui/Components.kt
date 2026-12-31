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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.data.DesignIdentity
import com.dparadox.hibiki.data.Song
import com.dparadox.hibiki.data.VisualizerColorMode
import com.dparadox.hibiki.data.VisualizerSettingsStore
import com.dparadox.hibiki.data.VisualizerStyle
import com.dparadox.hibiki.player.VisualizerBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Album art with a soft Material 3 placeholder when a song has none.
 * Which art shows is the shared [ThumbnailMode] (see
 * ThumbnailMode.kt): SHOW_THUMBNAIL shows the song's own art,
 * CHARACTER_FACE shows the waifu face, HIDDEN shows nothing at
 * all (transparent). With [companionFallback], a song without thumbnail shows the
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
    companionInteractive: Boolean = false,
    /** Only Now Playing follows the thumbnail mode; lists show real art. */
    useArtMode: Boolean = false
) {
    val context = LocalContext.current
    // The art mode is one shared setting (see ThumbnailMode.kt):
    // SHOW_THUMBNAIL shows the song's own art, CHARACTER_FACE
    // shows the waifu face, HIDDEN shows nothing at all (fully
    // transparent, so the background picture stays visible).
    // Reading it here — instead of a boolean remembered once —
    // is what makes the mode apply in the mini-player too: any
    // write in the Now Playing menu re-emits the flow and every
    // AlbumArt recomposes with the new mode.
    val chosenMode = rememberThumbnailMode()
    // Blazify identity has no waifu art: a stored
    // character-face mode shows the real thumbnail there.
    val artMode = when {
        !useArtMode -> ThumbnailMode.SHOW_THUMBNAIL
        chosenMode == ThumbnailMode.CHARACTER_FACE &&
            LocalDesignIdentity.current == DesignIdentity.BLAZIFY ->
            ThumbnailMode.SHOW_THUMBNAIL
        else -> chosenMode
    }
    val artKey = song?.let { "${it.id}|${it.uri}|${it.albumId}|${it.thumbnailUrl}" }
    var bitmap by remember(artKey) { mutableStateOf<Bitmap?>(null) }
    // Distinguishes "still loading" from "song truly has no art", so
    // the companion face never flashes before real art arrives.
    var loadFinished by remember(artKey) { mutableStateOf(false) }

    LaunchedEffect(artKey, artMode) {
        bitmap = null
        loadFinished = false
        // Only the thumbnail mode needs the art decoded; the
        // face and hidden modes never touch the disk for it.
        if (artMode != ThumbnailMode.SHOW_THUMBNAIL) {
            loadFinished = true
            return@LaunchedEffect
        }
        bitmap = null
        loadFinished = false
        val current = song ?: run {
            loadFinished = true
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            // Remote thumbnail first (online songs): the YTM
            // thumbnail URL carried on Song.thumbnailUrl. This
            // is the song's ORIGINAL art — albumId is 0 for
            // online songs, so the embedded/MediaStore paths
            // below can never find it, and the old code fell
            // back to the companion face in SHOW mode.
            val remote = current.thumbnailUrl
                ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                ?.let { url ->
                    var connection: HttpURLConnection? = null
                    try {
                        connection = URL(url).openConnection() as HttpURLConnection
                        connection.connectTimeout = 8_000
                        connection.readTimeout = 8_000
                        BitmapFactory.decodeStream(connection.inputStream)
                    } catch (e: Exception) {
                        null
                    } finally {
                        connection?.disconnect()
                    }
                }
            if (remote != null) return@withContext remote
            // Own embedded cover first: MediaStore loadThumbnail
            // can return another track's/album's thumbnail for
            // folder songs, which showed the wrong song's art.
            val embedded = try {
                val retriever = android.media.MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, current.uri)
                    retriever.embeddedPicture?.let {
                        BitmapFactory.decodeByteArray(it, 0, it.size)
                    }
                } finally {
                    try { retriever.release() } catch (e: Exception) { }
                }
            } catch (e: Exception) { null }
            // No album-level fallback: untagged songs in one folder
            // share an albumId, so it shows another song's art.
            embedded
        }
        // Stale-load guard: a slow load for the previous song must
        // never overwrite the current song's art.
        coroutineContext.ensureActive()
        bitmap = loaded
        loadFinished = true
    }

    // HIDDEN: nothing at all — no gradient card, no icon, no
    // face. A bare transparent box of the same size, so the
    // background waifu picture shows through and the layout
    // around it does not move.
    if (artMode == ThumbnailMode.HIDDEN) {
        Box(modifier = modifier.size(size))
        return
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
        if (artMode == ThumbnailMode.CHARACTER_FACE && song != null) {
            // Character face mode: the current waifu theme's
            // face, tappable to cycle her expression (when the
            // caller asked for an interactive face).
            CompanionArtFallback(size = size, interactive = companionInteractive)
        } else if (bmp != null) {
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
 * Load a song's artwork bitmap (remote thumbnail first, then
 * embedded cover) for the full-screen player backdrop and
 * artwork-derived colours (0.5.77). Null while loading or when
 * the song has no art. Same sources as [AlbumArt].
 */
@Composable
fun rememberSongArtwork(song: Song?): Bitmap? {
    val context = LocalContext.current
    val artKey = song?.let { "${it.id}|${it.uri}|${it.thumbnailUrl}" }
    var bitmap by remember(artKey) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(artKey) {
        bitmap = null
        val current = song ?: return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            val remote = current.thumbnailUrl
                ?.takeIf {
                    it.startsWith("http://") ||
                        it.startsWith("https://")
                }
                ?.let { url ->
                    var connection: HttpURLConnection? = null
                    try {
                        connection =
                            URL(url).openConnection() as HttpURLConnection
                        connection.connectTimeout = 8_000
                        connection.readTimeout = 8_000
                        BitmapFactory.decodeStream(connection.inputStream)
                    } catch (e: Exception) {
                        null
                    } finally {
                        connection?.disconnect()
                    }
                }
            if (remote != null) return@withContext remote
            try {
                val retriever = android.media.MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, current.uri)
                    retriever.embeddedPicture?.let {
                        BitmapFactory.decodeByteArray(it, 0, it.size)
                    }
                } finally {
                    try { retriever.release() } catch (e: Exception) { }
                }
            } catch (e: Exception) {
                null
            }
        }
        coroutineContext.ensureActive()
        bitmap = loaded
    }
    return bitmap
}

/**
 * Artwork-derived accent colour by simple bitmap sampling
 * (0.5.77): average the saturated, mid-bright pixels of a
 * downscaled copy. Null when the art is monochrome, so the
 * theme colour stays in charge.
 */
fun artworkAccentColor(bitmap: Bitmap?): Color? {
    if (bitmap == null || bitmap.width == 0 || bitmap.height == 0) {
        return null
    }
    val small = try {
        Bitmap.createScaledBitmap(bitmap, 24, 24, true)
    } catch (e: Exception) {
        return null
    }
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    var count = 0
    val hsv = FloatArray(3)
    for (y in 0 until small.height) {
        for (x in 0 until small.width) {
            val pixel = small.getPixel(x, y)
            android.graphics.Color.colorToHSV(pixel, hsv)
            if (hsv[1] >= 0.18f && hsv[2] in 0.22f..0.97f) {
                rSum += android.graphics.Color.red(pixel)
                gSum += android.graphics.Color.green(pixel)
                bSum += android.graphics.Color.blue(pixel)
                count++
            }
        }
    }
    if (small !== bitmap) small.recycle()
    if (count < 8) return null
    return Color(
        (rSum / count).toInt(),
        (gSum / count).toInt(),
        (bSum / count).toInt()
    )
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
fun CompanionArtFallback(size: Dp, interactive: Boolean) {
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

    // Bars are one solid colour at the opacity slider's
    // value, consistent over their full height, in every
    // identity and theme (0.5.93): the old alpha gradient /
    // brightness ramp faded the bar tops pale, worst in
    // Light (user screenshot). The opacity slider is the
    // only thing that sets bar alpha now.
    Canvas(modifier = modifier) {
        val bars = levels.size
        if (bars == 0) return@Canvas
        val gap = size.width * 0.012f
        val slotWidth = (size.width - gap * (bars + 1)) / bars
        // Thickness slider (0.5.77): bars grow/shrink inside their
        // slot, centred, never overlapping the next band.
        val barWidth = (slotWidth * settings.thickness)
            .coerceAtMost(slotWidth + gap * 0.8f)
        val opacity = settings.opacity.coerceIn(0.1f, 1f)
        val maxHeight = size.height
        val minHeight = 4f
        for (i in 0 until bars) {
            // No centre envelope: treble corners must jump as
            // freely as the bass centre.
            val level = (levels[i] * playFactor).coerceIn(0f, 1f)
            val x = gap + i * (slotWidth + gap) + (slotWidth - barWidth) / 2f
            when (settings.style) {
                VisualizerStyle.BEAM -> {
                    val barHeight = minHeight + level * (maxHeight - minHeight)
                    val y = size.height - barHeight
                    drawRoundRect(
                        color = baseColor.copy(alpha = opacity),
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
                        drawRoundRect(
                            color = baseColor.copy(alpha = opacity),
                            topLeft = Offset(x, y),
                            size = DrawSize(barWidth, boxHeight),
                            cornerRadius = CornerRadius(2.5f, 2.5f)
                        )
                    }
                    if (filled == 0) {
                        // Resting single dim box so the row never vanishes.
                        drawRoundRect(
                            color = baseColor.copy(alpha = 0.30f * opacity),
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
        val loadedUriBitmap = withContext(Dispatchers.IO) {
            // Remote image URL (online song's YTM thumbnail,
            // passed through as the media metadata artworkUri):
            // fetch it over HTTP. The retriever / ContentResolver
            // paths below cannot decode an http(s) URI, so
            // without this the lock screen fell back to the
            // companion face in SHOW mode even though the URL
            // was right there.
            val scheme = uri.scheme
            if (scheme == "http" || scheme == "https") {
                var connection: HttpURLConnection? = null
                try {
                    connection = URL(uri.toString()).openConnection() as HttpURLConnection
                    connection.connectTimeout = 8_000
                    connection.readTimeout = 8_000
                    return@withContext BitmapFactory.decodeStream(connection.inputStream)
                } catch (e: Exception) {
                    return@withContext null
                } finally {
                    connection?.disconnect()
                }
            }
            // Audio URI: embedded cover of this exact file first.
            val embedded = try {
                val retriever = android.media.MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    retriever.embeddedPicture?.let {
                        BitmapFactory.decodeByteArray(it, 0, it.size)
                    }
                } finally {
                    try { retriever.release() } catch (e: Exception) { }
                }
            } catch (e: Exception) { null }
            if (embedded != null) return@withContext embedded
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
        coroutineContext.ensureActive()
        bitmap = loadedUriBitmap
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
 * Redesigned popup menu (approved prototype): theme-tinted
 * translucent panel, large curved corners, accent border and
 * accent icon chips. A custom Dialog + Card is used instead of
 * DropdownMenu so the panel really matches the character theme
 * instead of rendering as a plain black boxy menu.
 *
 * The panel always opens in the same fixed place: centered
 * horizontally and vertically in the visible area between the
 * status and navigation bars, whichever song / button opened it
 * (anchoring it to each row's 3-dot button made it jump around
 * the screen). It is at most 300 dp wide (and never wider than
 * its container minus 32 dp), and its height is capped to the
 * visible area inside the actual window/container
 * (split-screen safe), not the full screen height. The header
 * stays fixed while only the item list scrolls, and a small
 * padding around the card keeps most of its shadow from being
 * clipped. Disabled rows dim their chip and label; destructive
 * rows use the error color. Must be composed inside a Box (next
 * to the button that opens it), like DropdownMenu.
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
 * custom Layout that measures the card first, then places it
 * centered in the dialog window's visible area in the same
 * layout pass, so there is no first-frame jump and no dependence
 * on which row/button opened it. The dialog sets
 * decorFitsSystemWindows = false + MATCH_PARENT size, so in
 * split-screen it is confined to the same task bounds and the
 * card centers inside that. Taps on the scrim dismiss; taps on
 * the card are consumed so they do not.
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
    // Bounds of the root container (the activity window content)
    // in window coordinates, tracked even while the menu is
    // closed so the size caps are known on the first frame it
    // opens. The probe overlays the button this menu is composed
    // next to and draws / intercepts nothing. The caps below use
    // this instead of the full screen size, so the popup also
    // fits in split-screen / multi-window, where the screen is
    // taller than the app's window. The card's position does not
    // depend on the button at all: it is always centered.
    var containerBounds by remember { mutableStateOf<IntRect?>(null) }
    Box(
        modifier = Modifier
            .matchParentSize()
            .onGloballyPositioned { coordinates ->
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
    // The dialog is edge-to-edge, so its window extends under the
    // status/navigation bars. Center the card in the visible area
    // between them (plus the 8 dp margin), so it never runs past
    // an edge / under the gesture bar and looked cut off.
    val topMarginPx = WindowInsets.statusBars.getTop(density) + marginPx
    val bottomMarginPx =
        WindowInsets.navigationBars.getBottom(density) + marginPx
    // Small shadow padding around the card; the slightly lower
    // elevation below keeps the shadow inside this padding in
    // most cases. It is symmetric, so centering the padded box
    // centers the visible card too.
    val shadowPadding = 8.dp
    val shadowPaddingPx = with(density) { shadowPadding.roundToPx() }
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
    // Height cap: the visible area between the system bars
    // inside the container, minus the shadow padding around the
    // card; falls back to the screen height before the container
    // has been measured. The same cap for every opener, so the
    // card size and place never depend on which row was tapped.
    // The item list scrolls inside this cap instead of the card
    // running off the bottom of the screen.
    val visibleHeightPx = if (container != null) {
        container.height - topMarginPx - bottomMarginPx
    } else {
        with(density) { configuration.screenHeightDp.dp.roundToPx() } -
            topMarginPx - bottomMarginPx
    }
    val cardMaxHeight = with(density) {
        (visibleHeightPx - shadowPaddingPx * 2).toDp()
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
            // Edge-to-edge like the activity, so centering in
            // the dialog window centers on the visible area
            // between the system bars.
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
                                // 0.5.39: the header is wrapped in its own
                                // padded box — it used to sit flush
                                // against the card's top edge with no
                                // padding at all, so a plain-text header
                                // (the account menu's "Sign-in rejected
                                // — try again") had its first line
                                // clipped by the card edge / rounded
                                // corner. The padding adapts the header
                                // height and the text wraps inside it.
                                if (header != null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                start = 16.dp, end = 16.dp,
                                                top = 16.dp, bottom = 4.dp
                                            )
                                    ) {
                                        header()
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        // Weight so this scroll area
                                        // shrinks to the card height
                                        // cap (header stays fixed)
                                        // instead of pushing the card
                                        // past the bottom edge.
                                        .weight(1f, fill = false)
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
                    // Never measure taller than the visible area
                    // between the system bars (+ shadow padding),
                    // so the centered card always fits.
                    maxHeight = maxOf(
                        0,
                        windowSize.height - topMarginPx -
                            bottomMarginPx + shadowPaddingPx * 2
                    )
                )
            )
            // Always the same fixed place: centered horizontally
            // in the dialog window and vertically in the visible
            // area between the system bars, whichever song /
            // button opened the menu. The padded box is centered,
            // and the padding is symmetric, so the visible card
            // is centered too. The measure cap above guarantees
            // the card fits the visible height, so this never
            // needs clamping; coerceAtLeast is only a guard.
            val visibleHeight = windowSize.height -
                topMarginPx - bottomMarginPx
            val x = ((windowSize.width - placeable.width) / 2)
                .coerceAtLeast(0)
            val y = (topMarginPx +
                (visibleHeight - placeable.height) / 2)
                .coerceAtLeast(0)
            layout(windowSize.width, windowSize.height) {
                placeable.place(x, y)
            }
        }
    }
}

/**
 * A single line of text that shrinks its own font size, step by
 * step, until it fits the available width — instead of being cut
 * off by a scrolling marquee or a static "...". Used for the Now
 * Playing title (2026-12-26 redesign note: "player title no marquee
 * cut"); falls back to an ellipsis only once it hits [minScale], so
 * even a very long title never gets clipped mid-word without one.
 */
@Composable
fun ShrinkToFitText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    fontWeight: androidx.compose.ui.text.font.FontWeight? = null,
    minScale: Float = 0.68f
) {
    var scale by remember(text) { mutableStateOf(1f) }
    Text(
        text = text,
        style = style,
        fontSize = style.fontSize * scale,
        color = color,
        fontWeight = fontWeight,
        maxLines = 1,
        softWrap = false,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        onTextLayout = { result ->
            if (result.didOverflowWidth && scale > minScale) {
                scale = (scale - 0.06f).coerceAtLeast(minScale)
            }
        },
        modifier = modifier
    )
}
