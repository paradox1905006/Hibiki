package com.dparadox.hibiki.ui

import androidx.compose.ui.draw.blur
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Abc
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.requiredSize
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.media3.common.Player
import com.dparadox.hibiki.data.DesignIdentity
import com.dparadox.hibiki.data.LyricsRepository
import com.dparadox.hibiki.data.LyricsResult
import com.dparadox.hibiki.data.LyricsSource
import com.dparadox.hibiki.data.Song
import com.dparadox.hibiki.data.VisualizerSettingsStore
import com.dparadox.hibiki.data.formatDuration
import com.dparadox.hibiki.player.PlayerUiState
import com.dparadox.hibiki.player.VideoSwitch
import kotlinx.coroutines.launch

/** The art mode is one shared setting (see ThumbnailMode.kt). */

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    song: Song?,
    playerState: PlayerUiState,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onClose: () -> Unit,
    onSeekBy: (Long) -> Unit = {},
    onPlayNextCurrent: () -> Unit = {},
    onAddCurrentToQueue: () -> Unit = {},
    onJumpToQueue: (Int) -> Unit = {},
    onRemoveFromQueue: (Int) -> Unit = {},
    onSetSleepTimer: (Int?) -> Unit = {},
    /** Arm (true) / cancel (false) pause-at-end-of-current-song. */
    onSetSleepTimerEndOfSong: (Boolean) -> Unit = {},
    onAddCurrentToPlaylist: () -> Unit = {},
    onSetSpeed: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var showCustomSleepTimer by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // One shared art mode (ThumbnailMode.kt): the menu below
    // writes it, AlbumArt reads it — Now Playing and the
    // mini-player always agree, and the mode survives restarts.
    val artMode = rememberThumbnailMode()
    // Read here (composable scope): the menu's buildList
    // lambda below is not a composable context.
    val blazifyIdentity =
        LocalDesignIdentity.current == DesignIdentity.BLAZIFY
    // Main-layout player (0.5.88; Waifu Theme since 0.5.90):
    // "Hibiki / NOW PLAYING" header, ring artwork with
    // elapsed/remaining above it, centred title/artist, seek
    // capsule, like/dislike row, filled primary play button
    // and the single bottom action bar (its Queue button is
    // the ONE queue entry in every identity, 0.5.96).
    // In Waifu Theme the pose
    // wallpaper, companion colours and transparency stay
    // over/under this structure. Speed is the centred pill
    // between the like/dislike corners in every identity
    // (0.5.100), same callback as Blazify. Pitch and
    // Reverse live in the Equalizer screen (0.5.99).
    val mainIdentity = usesMainLayout()
    // Single Lyrics / single Sleep timer: every identity now
    // keeps both only in the bottom action bar (Main and
    // Blazify since 0.5.88, Waifu Theme with the Main layout
    // since 0.5.90); no duplicate title-row/menu entries.
    if (showDetails && song != null) {
        SongDetailsDialog(song = song, onDismiss = { showDetails = false })
    }
    if (showQueue) {
        ModalBottomSheet(
            // 2026-12-26: was the plain opaque M3 default (no color
            // override at all), which read as the "too black" Up
            // Next sheet; now matches the Lyrics sheet's see-through
            // waifu treatment below.
            containerColor = if (LocalWaifuTheme.current) {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.40f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
            },
            scrimColor = if (LocalWaifuTheme.current) {
                androidx.compose.ui.graphics.Color.Transparent
            } else {
                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)
            },
            onDismissRequest = { showQueue = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Queue",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                val waitingCount = maxOf(
                    0,
                    playerState.queue.size -
                        playerState.currentIndex - 1
                )
                Text(
                    text = if (waitingCount == 1) {
                        "1 song in queue"
                    } else {
                        "$waitingCount songs in queue"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // Next-song info lives here now (0.5.96): the
                // old Up Next pill/card duplicated this sheet,
                // so the bottom Queue button is the one entry
                // and the next song is named at the top of the
                // sheet (it is also the first row below).
                playerState.queue.getOrNull(
                    playerState.currentIndex + 1
                )?.let { nextSong ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Next: " + nextSong.title +
                            " \u2014 " + nextSong.artist,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text
                            .style.TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(12.dp))
                val upNext = playerState.queue.withIndex()
                    .filter { it.index > playerState.currentIndex }
                if (upNext.isEmpty()) {
                    Text(
                        text = "No more songs in the queue.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(
                                minOf(
                                    420,
                                    (LocalConfiguration.current
                                        .screenHeightDp * 0.55f).toInt()
                                ).dp
                            )) {
                        items(upNext.size) { position ->
                            val index = upNext[position].index
                            val item = upNext[position].value
                            val isCurrent = false
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onJumpToQueue(index)
                                        showQueue = false
                                    }
                                    .padding(vertical = 8.dp)
                            ) {
                                AlbumArtUri(
                                    artworkUri = item.artworkUri,
                                    size = 44.dp,
                                    cornerRadius = 10.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isCurrent) FontWeight.Bold
                                        else FontWeight.Medium,
                                        color = if (isCurrent) {
                                            MaterialTheme.colorScheme.primary
                                        } else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = item.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme
                                            .onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                if (isCurrent) {
                                    Icon(
                                        Icons.Filled.GraphicEq,
                                        contentDescription = "Now playing",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    IconButton(
                                        onClick = { onRemoveFromQueue(index) }
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Remove from queue",
                                            tint = MaterialTheme.colorScheme
                                                .onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
    if (showLyrics && song != null) {
        LyricsSheet(
            song = song,
            positionMs = playerState.positionMs,
            onSeek = onSeek,
            onDismiss = { showLyrics = false }
        )
    }
    if (showCustomSleepTimer) {
        CustomSleepTimerDialog(
            onDismiss = { showCustomSleepTimer = false },
            onConfirm = { totalMinutes ->
                showCustomSleepTimer = false
                onSetSleepTimer(totalMinutes)
            }
        )
    }
    if (showSleepTimerSheet) {
        // The one Sleep timer entry (Main / Blazify bottom
        // bar) opens every option the old menu carried:
        // presets, custom, end of song and cancel - no
        // function is lost by removing the duplicate.
        ModalBottomSheet(
            // Waifu: light see-through sheet over the pose
            // wallpaper, like the queue/lyrics sheets.
            containerColor = if (LocalWaifuTheme.current) {
                MaterialTheme.colorScheme.surface
                    .copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            scrimColor = if (LocalWaifuTheme.current) {
                androidx.compose.ui.graphics.Color.Transparent
            } else {
                androidx.compose.ui.graphics.Color.Black
                    .copy(alpha = 0.5f)
            },
            onDismissRequest = { showSleepTimerSheet = false },
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Sleep timer",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                val sleepOptions = buildList {
                    listOf(5, 10, 15).forEach { minutes ->
                        add("Sleep timer \u00b7 $minutes min" to {
                            showSleepTimerSheet = false
                            onSetSleepTimer(minutes)
                        })
                    }
                    add("Sleep timer \u00b7 Custom..." to {
                        showSleepTimerSheet = false
                        showCustomSleepTimer = true
                    })
                    if (song != null) {
                        add("Sleep at end of this song" to {
                            showSleepTimerSheet = false
                            onSetSleepTimerEndOfSong(true)
                        })
                    }
                    if (playerState.sleepTimerEndsAtMs != null ||
                        playerState.sleepAtEndOfSong
                    ) {
                        add("Cancel sleep timer" to {
                            showSleepTimerSheet = false
                            if (playerState.sleepAtEndOfSong) {
                                onSetSleepTimerEndOfSong(false)
                            } else {
                                onSetSleepTimer(null)
                            }
                        })
                    }
                }
                sleepOptions.forEach { (label, action) ->
                    Row(
                        verticalAlignment =
                            Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(
                                androidx.compose.foundation.shape
                                    .RoundedCornerShape(16.dp)
                            )
                            .clickable { action() }
                            .padding(
                                horizontal = 8.dp, vertical = 14.dp
                            )
                    ) {
                        Icon(
                            Icons.Filled.Bedtime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme
                                .onSurfaceVariant
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography
                                .bodyLarge,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text
                                .style.TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
    // Soft blur behind the see-through lyrics (Android 12+).
    val blurBehind = showLyrics && LocalWaifuTheme.current
    Box(
        modifier = modifier.fillMaxSize()
            .then(if (blurBehind) Modifier.blur(16.dp) else Modifier)
    ) {
        // Clean player background (0.5.81): no colour wash or
        // tint overlay over the character / thumbnail any more.
        // Waifu and Main show the plain theme background (and
        // her pose picture in Waifu) exactly as before; the
        // artwork accent only colours the ring / slider / play
        // button.
        val artworkBitmap = rememberSongArtwork(song)
        val artworkAccent = remember(artworkBitmap) {
            artworkAccentColor(artworkBitmap)
        }
        // Blazify player (0.5.87) is a different layout from the
        // Waifu/Main player: the whole screen takes a deep
        // gradient from the playing artwork's colour (the
        // reference Ring player), a "Now Playing" header sits
        // over a large circular artwork inside its progress
        // ring with the time above it, and a Queue / Equalizer /
        // Sleep timer / Lyrics bar closes the screen. With no
        // artwork colour it falls back to the accent container
        // gradient, so controls never sit on nothing. A hidden-
        // thumbnail choice is honoured below.
        if (blazifyIdentity) {
            val scheme = MaterialTheme.colorScheme
            val lightCanvas = scheme.background.red +
                scheme.background.green +
                scheme.background.blue > 1.5f
            val topColour = artworkAccent?.let { accent ->
                if (lightCanvas) {
                    lerp(accent, scheme.background, 0.62f)
                } else {
                    lerp(accent, scheme.background, 0.42f)
                }
            } ?: scheme.primaryContainer
            // 0.5.92: the gradient no longer ends in the
            // near-black background colour, which made the
            // whole lower player (and the bottom card on it)
            // read as a black slab. It ends in a deep tint of
            // the artwork colour instead; AMOLED keeps its
            // true-black end.
            val bottomColour =
                if (scheme.background == Color.Black) {
                    scheme.background
                } else {
                    lerp(topColour, scheme.background, 0.78f)
                }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                topColour,
                                bottomColour
                            )
                        )
                    )
            )
        }
        // Bottom wave visualizer (0.5.95): drawn as an
        // OVERLAY after the controls column below, so the
        // bars play OVER the bottom action card exactly as
        // they did in 0.5.74 (user request; in 0.5.92-0.5.94
        // it sat behind the column and the card covered the
        // bars' lower part). Only the readability scrim is
        // drawn here, behind everything. Opacity /
        // thickness / size / style / colour all come from
        // the existing visualizer settings, exactly as
        // before.
        val visSettings by
            VisualizerSettingsStore.settings.collectAsState()
        if (visSettings.enabled && song != null) {
            // Readability scrim BEHIND the bars (0.5.93): it
            // used to wash background colour over the bars'
            // lower part, so bar colour was not consistent
            // over their full height. Behind them it still
            // settles the identity background (waifu pose /
            // Blazify gradient) under the transport area,
            // and the bars draw solid on top in every
            // identity and theme.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(150.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.background
                                    .copy(
                                        alpha = if (
                                            LocalWaifuTheme.current
                                        ) {
                                            0.30f
                                        } else {
                                            0.42f
                                        }
                                    )
                            )
                        )
                    )
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(
                    horizontal = 20.dp,
                    vertical = 12.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Audio / video switch, visible in every thumbnail mode.
            val videoId = song?.let { LyricsRepository.videoIdFor(it) }
            val videoAuth by com.dparadox.hibiki.data.OnlineAuthStore.state.collectAsState()
            val video by VideoSwitch.state.collectAsState()
            val videoSelected = video.mediaId != null &&
                video.mediaId == playerState.currentSongId?.toString()
            var videoLoading by remember(videoId) { mutableStateOf(false) }
            // False greys the video button out.
            var videoAvailable by remember(videoId) { mutableStateOf(videoId != null) }
            // Re-check when sign-in state lands too: a check made
            // with a half-loaded session must not grey the button
            // for the rest of the song. hasVideo itself only
            // answers false on a confirmed no-video (guest
            // confirmation inside InnertubeClient); transient
            // failures keep the button live.
            LaunchedEffect(videoId, videoAuth.signedIn) {
                if (videoId != null) {
                    videoAvailable = try {
                        com.dparadox.hibiki.data.InnertubeClient.hasVideo(videoId, videoAuth)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        true
                    }
                }
            }
            var showVideoSettings by remember { mutableStateOf(false) }
            var fullScreen by remember { mutableStateOf(false) }
            LaunchedEffect(videoSelected) {
                if (!videoSelected) {
                    fullScreen = false
                    showVideoSettings = false
                }
            }
            val videoScope = rememberCoroutineScope()
            val videoContext = LocalContext.current
            val latestVideoId by androidx.compose.runtime.rememberUpdatedState(videoId)
            val latestSongId by androidx.compose.runtime.rememberUpdatedState(
                playerState.currentSongId
            )
            fun openVideo() {
                val id = videoId ?: return
                if (videoLoading) return
                if (playerState.reverse) {
                    Toast.makeText(
                        videoContext, "Turn Reverse off to watch the video", Toast.LENGTH_SHORT
                    ).show()
                    return
                }
                videoLoading = true
                videoScope.launch {
                    val result = try {
                        com.dparadox.hibiki.data.InnertubeClient.videoStreams(id, videoAuth)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        com.dparadox.hibiki.data.VideoResult(
                            emptyList(), e.message ?: e.javaClass.simpleName
                        )
                    }
                    videoLoading = false
                    // The song may have changed while loading.
                    if (latestVideoId != id) return@launch
                    if (result.qualities.isEmpty()) {
                        Toast.makeText(
                            videoContext, "Video: ${result.reason}", Toast.LENGTH_LONG
                        ).show()
                    } else {
                        // It plays, so it exists: never grey after this.
                        videoAvailable = true
                        VideoSwitch.start(
                            latestSongId?.toString().orEmpty(),
                            result.qualities,
                            preferredVideoHeight(videoContext)
                        )
                    }
                }
            }
            if (showVideoSettings) {
                VideoSettingsDialog(video, playerState.speed, onSetSpeed) {
                    showVideoSettings = false
                }
            }
            if (fullScreen && videoSelected) {
                FullScreenVideo(
                    video = video,
                    playerState = playerState,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeek = onSeek,
                    onSetSpeed = onSetSpeed,
                    onClose = { fullScreen = false }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Close player",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                // Header title centred between Close and the
                // three-dot menu; Equalizer lives in the
                // bottom action bar in every identity.
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    if (mainIdentity) {
                        // Main-layout player header (0.5.88;
                        // Waifu since 0.5.90): wordmark over
                        // NOW PLAYING, from the approved
                        // mockup. The audio/video switch
                        // sits centred under this header.
                        Column(
                            horizontalAlignment =
                                Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Hibiki",
                                style = MaterialTheme.typography
                                    .titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow =
                                    androidx.compose.ui.text.style
                                        .TextOverflow.Ellipsis
                            )
                            Text(
                                text = "NOW PLAYING",
                                style = MaterialTheme.typography
                                    .labelSmall,
                                color = MaterialTheme.colorScheme
                                    .primary,
                                maxLines = 1
                            )
                        }
                    } else if (blazifyIdentity) {
                        // Reference Ring player header: "Now
                        // Playing" with the artist under it.
                        Column(
                            horizontalAlignment =
                                Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Now Playing",
                                style = MaterialTheme.typography
                                    .titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow =
                                    androidx.compose.ui.text.style
                                        .TextOverflow.Ellipsis
                            )
                            Text(
                                text = song?.artist
                                    ?: "Nothing playing",
                                style = MaterialTheme.typography
                                    .bodySmall,
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant,
                                maxLines = 1,
                                overflow =
                                    androidx.compose.ui.text.style
                                        .TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = "More options",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    HibikiPopupMenu(
                        expanded = menuOpen,
                        onDismiss = { menuOpen = false },
                        header = {
                            val currentSong = song
                            if (currentSong != null) {
                                SongPopupHeader(song = currentSong)
                            } else {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        text = "Nothing playing",
                                        style = MaterialTheme.typography
                                            .titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "",
                                        style = MaterialTheme.typography
                                            .bodyMedium,
                                        color = MaterialTheme.colorScheme
                                            .onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        },
                        items = buildList {
                            add(HibikiMenuItem("Play next",
                                Icons.Filled.PlaylistPlay, song != null) {
                                onPlayNextCurrent()
                            })
                            add(HibikiMenuItem("Add to queue",
                                Icons.Filled.PlaylistAdd, song != null) {
                                onAddCurrentToQueue()
                            })
                            add(HibikiMenuItem(
                                if (isFavorite) "Remove from favorites"
                                else "Add to favorites",
                                Icons.Filled.Favorite, song != null) {
                                onToggleFavorite()
                            })
                            add(HibikiMenuItem("Add to playlist",
                                Icons.Filled.QueueMusic, song != null) {
                                onAddCurrentToPlaylist()
                            })
                            add(HibikiMenuItem("Song info",
                                Icons.Filled.Info, song != null) {
                                showDetails = true
                            })
                            add(HibikiMenuItem("Equalizer",
                                Icons.Filled.GraphicEq) { onOpenEqualizer() })
                            // Art mode: three items, each named
                            // for exactly what it shows. The active
                            // one carries a check icon; the others
                            // show their own icon. Tapping writes
                            // the shared mode (AlbumArt + mini-
                            // player follow it) and the menu
                            // dismisses itself, as every row does.
                            // Blazify has no waifu art, so the
                            // character-face row is not offered
                            // there (it would check but never
                            // show); the stored mode is kept
                            // for Waifu / Main.
                            ThumbnailMode.entries
                                .filter {
                                    !blazifyIdentity ||
                                        it != ThumbnailMode
                                            .CHARACTER_FACE
                                }
                                .forEach { mode ->
                                add(HibikiMenuItem(
                                    mode.label,
                                    if (
                                        mode == if (
                                            blazifyIdentity &&
                                            artMode == ThumbnailMode
                                                .CHARACTER_FACE
                                        ) {
                                            ThumbnailMode
                                                .SHOW_THUMBNAIL
                                        } else {
                                            artMode
                                        }
                                    ) Icons.Filled.Check
                                    else when (mode) {
                                        ThumbnailMode.SHOW_THUMBNAIL ->
                                            Icons.Filled.Visibility
                                        ThumbnailMode.CHARACTER_FACE ->
                                            Icons.Filled.Face
                                        ThumbnailMode.HIDDEN ->
                                            Icons.Filled.VisibilityOff
                                    }) {
                                    ThumbnailModeStore.write(context, mode)
                                })
                            }
                        }
                    )
                }
            }
            run {
                // The audio/video switch sits centred under
                // the player header in every identity.
                Spacer(Modifier.height(6.dp))
                AudioVideoSwitch(
                    videoSelected = videoSelected,
                    videoEnabled = videoAvailable,
                    onAudio = { VideoSwitch.stop() },
                    onVideo = { openVideo() }
                )
            }
            // Fixed-height status slot: the art and controls below
            // never shift when a sleep timer is set or cancelled.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp),
                contentAlignment = Alignment.Center
            ) {
                if (playerState.sleepAtEndOfSong) {
                    Text(
                        text = "Sleep timer: pauses at end of this song",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                } else if (playerState.sleepTimerEndsAtMs != null) {
                    val remainingMs = (playerState.sleepTimerEndsAtMs -
                        System.currentTimeMillis()).coerceAtLeast(0L)
                    val remainingMin = ((remainingMs + 59_999L) / 60_000L)
                        .coerceAtLeast(1L)
                    Text(
                        text = "Sleep timer: pauses in about $remainingMin min",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            val artScale by animateFloatAsState(
                targetValue = if (playerState.isPlaying) 1f else 0.92f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessLow
                ),
                label = "artScale"
            )
            // Responsive art area: min(300 dp, available width).
            // The column already pads 24 dp each side, so maxWidth
            // here is screen width - 48 dp; narrow screens shrink
            // the card instead of clipping it.
            //
            // Three modes (ThumbnailMode.kt), one shared setting:
            // SHOW_THUMBNAIL shows the song's own art (AlbumArt,
            // companion face only when the song has no art at
            // all); CHARACTER_FACE shows the current waifu
            // theme's face, tappable to cycle her expression;
            // HIDDEN leaves the same empty space — fully
            // transparent, so the background character stays
            // clearly visible — and the controls below do not
            // move up.
            // Double-tap seek feedback (0.5.83).
            var seekFeedback by remember { mutableStateOf<String?>(null) }
            var seekFeedbackLeft by remember { mutableStateOf(true) }
            var seekFeedbackTick by remember { mutableStateOf(0) }
            LaunchedEffect(seekFeedbackTick) {
                if (seekFeedback != null) {
                    kotlinx.coroutines.delay(750)
                    seekFeedback = null
                }
            }
            // 0.5.92: the art area is the flexible part of
            // the player column (weight 1f). Every fixed row
            // - header, switch, title, seek capsule, actions,
            // transport, bottom action bar - is
            // measured at its full height first, and the art
            // takes exactly the space left over, shrinking on
            // short screens / large font scales instead of
            // pushing the Queue / Equalizer / Sleep timer /
            // Lyrics labels off the bottom edge (the old
            // fixed art size overflowed the column on
            // 720x1600 phones, so the labels were squeezed to
            // nothing a moment after the player opened).
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                val config = LocalConfiguration.current
                val compactPlayer = config.screenHeightDp < 780 ||
                    config.fontScale > 1.15f
                val artSize = maxOf(
                    96.dp,
                    minOf(
                        // 0.5.98 compact player: the cap
                        // grows a little so the height freed
                        // by the tighter seek capsule and
                        // spacers below is absorbed by the
                        // artwork instead of becoming more
                        // empty space around it. maxHeight
                        // still bounds it, so short screens /
                        // large fonts shrink the art first
                        // and the bottom labels never clip.
                        when {
                            blazifyIdentity ->
                                if (compactPlayer) 240.dp else 272.dp
                            mainIdentity ->
                                if (compactPlayer) 208.dp else 232.dp
                            else -> if (compactPlayer) 252.dp else 296.dp
                        },
                        maxWidth,
                        maxHeight
                    )
                )
                // YouTube Music size: a 16:9 box across the screen,
                // 8 dp from each edge so the round corners show.
                val videoWidth = maxWidth + 32.dp
                Box(
                    modifier = Modifier
                        .height(artSize)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                  if (videoSelected) {
                    // Not drawn under full screen: one output only.
                    if (!fullScreen) {
                        InlineVideo(
                            playerState = playerState,
                            videoAspect = video.aspect,
                            loading = playerState.isBuffering,
                            onSettings = { showVideoSettings = true },
                            onFullScreen = { fullScreen = true },
                            modifier = Modifier.requiredSize(
                                videoWidth, videoWidth * (9f / 16f)
                            )
                        )
                    }
                  } else when (
                    // Blazify identity carries no waifu art:
                    // a stored character-face mode shows the
                    // ring thumbnail there (the stored mode
                    // applies again in Waifu / Main). HIDDEN
                    // is not waifu art, so it stays hidden in
                    // every identity, matching the mini-player.
                    if (LocalDesignIdentity.current ==
                        DesignIdentity.BLAZIFY &&
                        artMode == ThumbnailMode.CHARACTER_FACE
                    ) {
                        ThumbnailMode.SHOW_THUMBNAIL
                    } else {
                        artMode
                    }
                  ) {
                    ThumbnailMode.HIDDEN -> {
                        // Nothing: no face, no thumbnail, no
                        // card — the empty transparent box above
                        // is the whole rendering.
                    }
                    ThumbnailMode.CHARACTER_FACE -> {
                        CompanionArtFallback(size = artSize, interactive = true)
                    }
                    ThumbnailMode.SHOW_THUMBNAIL -> {
                        // Ring player (0.5.77, Blazify-inspired;
                        // the signature of the Blazify identity
                        // since 0.5.87): circular artwork inside
                        // a progress ring with elapsed / total
                        // time above it and a dot at the current
                        // position. The character-face and hidden
                        // modes above are untouched.
                        val ringDuration = playerState.durationMs
                            .takeIf { it > 0 } ?: song?.durationMs ?: 0L
                        val rawRingProgress = if (ringDuration > 0) {
                            (playerState.positionMs.toFloat() /
                                ringDuration).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        // Smooth interpolation between position
                        // updates (0.5.79); division is guarded
                        // above, so zero duration stays 0.
                        val ringProgress by animateFloatAsState(
                            targetValue = rawRingProgress,
                            animationSpec =
                                androidx.compose.animation.core.tween(
                                    durationMillis = 450,
                                    easing = androidx.compose.animation
                                        .core.LinearEasing
                                ),
                            label = "ringProgress"
                        )
                        Column(
                            horizontalAlignment =
                                Alignment.CenterHorizontally
                        ) {
                            if (mainIdentity) {
                                // Time above the ring (0.5.88):
                                // elapsed left, remaining
                                // right, like the mockup.
                                Row(
                                    modifier = Modifier
                                        .width(artSize - 28.dp),
                                    horizontalArrangement =
                                        Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = formatDuration(
                                            playerState.positionMs
                                        ),
                                        style = MaterialTheme
                                            .typography.labelLarge,
                                        color = MaterialTheme
                                            .colorScheme
                                            .onSurfaceVariant
                                    )
                                    Text(
                                        text = "-" + formatDuration(
                                            (ringDuration -
                                                playerState
                                                    .positionMs)
                                                .coerceAtLeast(0L)
                                        ),
                                        style = MaterialTheme
                                            .typography.labelLarge,
                                        color = MaterialTheme
                                            .colorScheme
                                            .onSurfaceVariant
                                    )
                                }
                            } else {
                            Text(
                                text = formatDuration(
                                    playerState.positionMs
                                ) + " \u2014 " +
                                    formatDuration(ringDuration),
                                style = MaterialTheme.typography
                                    .labelLarge,
                                fontWeight = if (blazifyIdentity) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
                                color = if (blazifyIdentity) {
                                    MaterialTheme.colorScheme
                                        .onSurface
                                } else {
                                    MaterialTheme.colorScheme
                                        .onSurfaceVariant
                                }
                            )
                            }
                            Spacer(Modifier.height(8.dp))
                            AnimatedContent(
                                targetState = song?.id,
                                transitionSpec = {
                                    (fadeIn() + scaleIn(
                                        initialScale = 0.94f
                                    )) togetherWith fadeOut()
                                },
                                label = "nowPlayingArt"
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(artSize - 28.dp)
                                        .scale(artScale),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val ringColor = artworkAccent
                                        ?: MaterialTheme.colorScheme
                                            .primary
                                    val trackColor =
                                        MaterialTheme.colorScheme
                                            .onSurfaceVariant
                                            .copy(alpha = 0.25f)
                                    Canvas(
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        val stroke = (if (blazifyIdentity) 7.dp else 6.dp).toPx()
                                        val inset = stroke / 2f
                                        val arcSize =
                                            androidx.compose.ui.geometry
                                                .Size(
                                                    size.width - stroke,
                                                    size.height - stroke
                                                )
                                        drawArc(
                                            color = trackColor,
                                            startAngle = -90f,
                                            sweepAngle = 360f,
                                            useCenter = false,
                                            topLeft =
                                                androidx.compose.ui.geometry
                                                    .Offset(inset, inset),
                                            size = arcSize,
                                            style =
                                                androidx.compose.ui.graphics
                                                    .drawscope.Stroke(
                                                        width = stroke,
                                                        cap =
                                                            androidx.compose.ui
                                                                .graphics
                                                                .StrokeCap
                                                                .Round
                                                    )
                                        )
                                        drawArc(
                                            color = ringColor,
                                            startAngle = -90f,
                                            sweepAngle =
                                                360f * ringProgress,
                                            useCenter = false,
                                            topLeft =
                                                androidx.compose.ui.geometry
                                                    .Offset(inset, inset),
                                            size = arcSize,
                                            style =
                                                androidx.compose.ui.graphics
                                                    .drawscope.Stroke(
                                                        width = stroke,
                                                        cap =
                                                            androidx.compose.ui
                                                                .graphics
                                                                .StrokeCap
                                                                .Round
                                                    )
                                        )
                                        // Dot at the current position.
                                        val angle = Math.toRadians(
                                            (-90f + 360f * ringProgress)
                                                .toDouble()
                                        )
                                        val radius =
                                            (size.minDimension - stroke) /
                                                2f
                                        drawCircle(
                                            color = ringColor,
                                            radius = stroke * 0.9f,
                                            center =
                                                androidx.compose.ui.geometry
                                                    .Offset(
                                                        size.width / 2f +
                                                            radius *
                                                            kotlin.math.cos(
                                                                angle
                                                            ).toFloat(),
                                                        size.height / 2f +
                                                            radius *
                                                            kotlin.math.sin(
                                                                angle
                                                            ).toFloat()
                                                    )
                                        )
                                    }
                                    AlbumArt(
                                        song = song,
                                        size = artSize - (
                                            if (blazifyIdentity) {
                                                44.dp
                                            } else {
                                                52.dp
                                            }
                                        ),
                                        cornerRadius = (artSize - (
                                            if (blazifyIdentity) {
                                                44.dp
                                            } else {
                                                52.dp
                                            }
                                        )) / 2,
                                        // No thumbnail: companion face
                                        // instead of the plain note;
                                        // tap cycles her expression.
                                        companionFallback = true,
                                        companionInteractive = true,
                                        useArtMode = true
                                    )
                                }
                            }
                        }
                    }
                  }
                  // Double-tap seek zones (0.5.83): outer
                  // left/right of the artwork, -10s / +10s.
                  // The centre stays free, so the companion
                  // face tap and single taps are unchanged.
                  if (!videoSelected && song != null) {
                      Row(modifier = Modifier.fillMaxSize()) {
                          Box(
                              modifier = Modifier
                                  .weight(0.28f)
                                  .fillMaxHeight()
                                  .pointerInput(song?.id) {
                                      detectTapGestures(
                                          onDoubleTap = {
                                              onSeekBy(-10_000L)
                                              seekFeedbackLeft = true
                                              seekFeedback = "-10s"
                                              seekFeedbackTick++
                                          }
                                      )
                                  }
                          )
                          Spacer(Modifier.weight(0.44f))
                          Box(
                              modifier = Modifier
                                  .weight(0.28f)
                                  .fillMaxHeight()
                                  .pointerInput(song?.id) {
                                      detectTapGestures(
                                          onDoubleTap = {
                                              onSeekBy(10_000L)
                                              seekFeedbackLeft = false
                                              seekFeedback = "+10s"
                                              seekFeedbackTick++
                                          }
                                      )
                                  }
                          )
                      }
                      seekFeedback?.let { feedback ->
                          Box(
                              contentAlignment = Alignment.Center,
                              modifier = Modifier
                                  .align(
                                      if (seekFeedbackLeft) {
                                          Alignment.CenterStart
                                      } else {
                                          Alignment.CenterEnd
                                      }
                                  )
                                  .padding(horizontal = 18.dp)
                                  .size(76.dp)
                                  .clip(CircleShape)
                                  .background(
                                      androidx.compose.ui.graphics.Color
                                          .Black.copy(alpha = 0.45f)
                                  )
                          ) {
                              Column(
                                  horizontalAlignment =
                                      Alignment.CenterHorizontally
                              ) {
                                  Icon(
                                      if (seekFeedbackLeft) {
                                          Icons.Filled.Replay10
                                      } else {
                                          Icons.Filled.Forward10
                                      },
                                      contentDescription = feedback,
                                      tint = androidx.compose.ui.graphics
                                          .Color.White
                                  )
                                  Text(
                                      text = feedback,
                                      style = MaterialTheme.typography
                                          .labelLarge,
                                      color = androidx.compose.ui.graphics
                                          .Color.White
                                  )
                              }
                          }
                      }
                  }
                  if (((playerState.isBuffering && !videoSelected) || videoLoading) &&
                      song != null
                  ) {
                      LoadingOverlay()
                  }
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.weight(1f).then(
                        // Main title is centred (0.5.88); the
                        // start padding balances the favourite
                        // circle on the right.
                        if (mainIdentity) {
                            Modifier.padding(start = 48.dp)
                        } else {
                            Modifier
                        }
                    ),
                    horizontalAlignment = if (mainIdentity) {
                        Alignment.CenterHorizontally
                    } else {
                        Alignment.Start
                    }
                ) {
                    // 2026-12-26: the marquee used to let a long
                    // title scroll past and get clipped mid-word;
                    // it now shrinks to fit instead, only falling
                    // back to "..." at the smallest readable size.
                    ShrinkToFitText(
                        text = song?.title ?: "Nothing playing",
                        style = if (mainIdentity) {
                            MaterialTheme.typography
                                .headlineSmall.copy(
                                    textAlign = TextAlign.Center
                                )
                        } else {
                            MaterialTheme.typography.headlineSmall
                        },
                        color = Color.Unspecified,
                        fontWeight = FontWeight.Bold,
                        modifier = if (mainIdentity) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier
                        }
                    )
                    ShrinkToFitText(
                        text = song?.artist ?: "Pick a song from your library",
                        style = if (mainIdentity) {
                            MaterialTheme.typography
                                .titleMedium.copy(
                                    textAlign = TextAlign.Center
                                )
                        } else {
                            MaterialTheme.typography.titleMedium
                        },
                        color = if (mainIdentity) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme
                                .onSurfaceVariant
                        },
                        modifier = if (mainIdentity) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier
                        }
                    )
                }
                if (blazifyIdentity) {
                    Spacer(Modifier.width(8.dp))
                }
                IconButton(
                    onClick = onToggleFavorite,
                    enabled = song != null,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            MaterialTheme.colorScheme.surface
                                .copy(alpha = 0.85f)
                        )
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite
                        else Icons.Filled.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFavorite) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            var scrubbing by remember { mutableStateOf(false) }
            var scrubFraction by remember { mutableFloatStateOf(0f) }
            // Track change mid-scrub must not freeze progress or
            // seek the new song on release.
            LaunchedEffect(song?.id) { scrubbing = false }
            val duration = playerState.durationMs.takeIf { it > 0 }
                ?: song?.durationMs ?: 0L
            val progress = if (duration > 0) {
                (playerState.positionMs.toFloat() / duration).coerceIn(0f, 1f)
            } else 0f

            // Seek sits in a soft capsule surface in every
            // identity (Main layout + Blazify); in Waifu
            // Theme it is see-through over the wallpaper.
            // 0.5.98: slightly smaller / compact - tighter
            // capsule padding and corner, a shorter slider
            // (thumb/track colours and scrub logic exact)
            // and smaller time labels, so the like/dislike
            // row below sits higher with less empty space
            // around it. The slider keeps a comfortable
            // touch height; only its visual bulk shrinks.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(
                        androidx.compose.foundation.shape
                            .RoundedCornerShape(20.dp)
                    )
                    .background(
                        // 0.5.92: a lifted theme surface, not a
                        // dark slab over the artwork gradient;
                        // Waifu Theme keeps its see-through tint.
                        if (LocalWaifuTheme.current) {
                            MaterialTheme.colorScheme
                                .surfaceContainer
                                .copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme
                                .surfaceContainerHigh
                                .copy(alpha = 0.80f)
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 0.dp)
                    .padding(bottom = 6.dp)
            ) {
            Slider(
                value = if (scrubbing) scrubFraction else progress,
                onValueChange = {
                    scrubbing = true
                    scrubFraction = it
                },
                onValueChangeFinished = {
                    if (duration > 0) onSeek((scrubFraction * duration).toLong())
                    scrubbing = false
                },
                enabled = song != null && duration > 0,
                colors = SliderDefaults.colors(
                    thumbColor = artworkAccent
                        ?: MaterialTheme.colorScheme.primary,
                    activeTrackColor = artworkAccent
                        ?: MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme
                        .surfaceContainerHighest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = formatDuration(
                        if (scrubbing) (scrubFraction * duration).toLong()
                        else playerState.positionMs
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme
                        .onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (mainIdentity) {
                        "-" + formatDuration(
                            (duration - if (scrubbing) {
                                (scrubFraction * duration).toLong()
                            } else {
                                playerState.positionMs
                            }).coerceAtLeast(0L)
                        )
                    } else {
                        formatDuration(duration)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme
                        .onSurfaceVariant
                )
            }
            }

            Spacer(Modifier.height(2.dp))
            // Action row (0.5.98, YouTube Music style):
            // like is fixed at the LEFT corner and dislike
            // at the RIGHT corner in every identity -
            // Waifu Theme, Hibiki Main and Blazify, Light /
            // Dark / AMOLED - each count beside its thumb
            // on the inner side, so the thumbs themselves
            // anchor the corners. Same LikeDislikeRow logic,
            // count source and toggle behaviour as before;
            // the thumbs are never inside a swipeable row,
            // so they cannot be scrolled away. The row sits
            // tight under the compact seek capsule (2 dp),
            // pulled up out of the old empty middle space.
            // There is no Up Next pill/card: the bottom
            // Queue button is the one queue entry (the next
            // song is named at the top of that sheet).
            // The Speed pill sits at the exact centre of
            // this row in every identity (0.5.100):
            // LikeDislikeRow gives the like and dislike
            // corners equal-weight side boxes, so neither
            // count's width can push the pill off-centre,
            // and Main / Waifu show the same pill Blazify
            // has (their old three-dot-menu Speed entry is
            // removed - Speed lives in one place). Tap
            // cycles the same speeds through the same
            // onSetSpeed callback as before. Pitch and
            // Reverse live in the Equalizer screen
            // (0.5.99), in every identity. A device song /
            // no song hides the thumbs as before, but the
            // Speed pill still renders, centred, in every
            // identity.
            LikeDislikeRow(song) {
                // +/-10s buttons removed (0.5.83): double-tap
                // the left/right side of the artwork instead.
                FilledTonalButton(onClick = {
                    val speeds = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f)
                    val idx = speeds.indexOfFirst { it >= playerState.speed - 0.01f }
                    onSetSpeed(speeds[(idx + 1) % speeds.size])
                }) { Text("Speed ${playerState.speed}x") }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        Icons.Filled.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (playerState.shuffleEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                IconButton(onClick = onPrevious, enabled = song != null) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(40.dp)
                    )
                }
                // Blazify play/pause is a big rounded square in
                // the accent container colour, like the
                // reference player; the Main layout (Main +
                // Waifu) keeps the round filled-primary
                // button (sakura / companion colour).
                FilledIconButton(
                    onClick = onTogglePlayPause,
                    enabled = song != null,
                    shape = if (blazifyIdentity) {
                        androidx.compose.foundation.shape
                            .RoundedCornerShape(24.dp)
                    } else {
                        CircleShape
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = when {
                            blazifyIdentity -> MaterialTheme
                                .colorScheme.primaryContainer
                            mainIdentity -> MaterialTheme
                                .colorScheme.primary
                            else -> artworkAccent
                                ?: MaterialTheme.colorScheme.primary
                        },
                        contentColor = when {
                            blazifyIdentity -> MaterialTheme
                                .colorScheme.onPrimaryContainer
                            mainIdentity -> MaterialTheme
                                .colorScheme.onPrimary
                            else -> {
                            // Artwork accent can be pale: pick
                            // the icon colour by its luminance
                            // (0.5.78).
                            artworkAccent?.let { accent ->
                                val lum = 0.299f * accent.red +
                                    0.587f * accent.green +
                                    0.114f * accent.blue
                                if (lum > 0.6f) {
                                    androidx.compose.ui.graphics
                                        .Color.Black
                                } else {
                                    androidx.compose.ui.graphics
                                        .Color.White
                                }
                            } ?: MaterialTheme.colorScheme.onPrimary
                            }
                        }
                    ),
                    modifier = Modifier.size(72.dp)
                ) {
                    AnimatedContent(
                        targetState = playerState.isPlaying,
                        transitionSpec = {
                            (fadeIn() + scaleIn(initialScale = 0.7f)) togetherWith fadeOut()
                        },
                        label = "playPauseIcon"
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) Icons.Filled.Pause
                            else Icons.Filled.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play",
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                IconButton(onClick = onNext, enabled = song != null) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(40.dp)
                    )
                }
                IconButton(onClick = onCycleRepeat) {
                    Icon(
                        imageVector = if (playerState.repeatMode == Player.REPEAT_MODE_ONE)
                            Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = "Repeat",
                        tint = if (playerState.repeatMode !=
                            Player.REPEAT_MODE_OFF
                        ) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            run {
                // Bottom action bar: Queue / Equalizer /
                // Sleep timer / Lyrics, icon over label.
                // Blazify (0.5.87) reference arrangement;
                // Main layout (0.5.88, Waifu Theme since
                // 0.5.90) the same single-entry arrangement
                // in the identity colours. Lyrics and Sleep
                // timer live ONLY here - no duplicates.
                // The wave visualizer plays OVER this card
                // (overlay after the column, 0.5.95, as in
                // 0.5.74); the icon/label layer is redrawn
                // above the bars there, so they stay readable
                // while it plays. The card itself is a lifted
                // theme surface (surfaceContainerHighest), not
                // the near-black background scrim that made it
                // a black slab in Blazify; Waifu Theme keeps a
                // lighter see-through tint over her wallpaper.
                // Fixed minimum height: the bar is measured at
                // full height before the flexible art area, so
                // icon + label can never be squeezed or cut.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .clip(
                            androidx.compose.foundation.shape
                                .RoundedCornerShape(20.dp)
                        )
                        .background(
                            if (LocalWaifuTheme.current) {
                                MaterialTheme.colorScheme
                                    .surfaceContainerHigh
                                    .copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme
                                    .surfaceContainerHighest
                                    .copy(alpha = 0.90f)
                            }
                        )
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val actions = listOf(
                        Triple(
                            Icons.Filled.QueueMusic, "Queue"
                        ) { showQueue = true },
                        Triple(
                            Icons.Filled.GraphicEq, "Equalizer"
                        ) { onOpenEqualizer() },
                        Triple(
                            Icons.Filled.Bedtime, "Sleep timer"
                        ) { showSleepTimerSheet = true },
                        Triple(
                            Icons.Filled.Lyrics, "Lyrics"
                        ) { if (song != null) showLyrics = true }
                    )
                    actions.forEach { (icon, label, action) ->
                        Column(
                            horizontalAlignment =
                                Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(
                                    androidx.compose.foundation
                                        .shape.RoundedCornerShape(
                                            16.dp
                                        )
                                )
                                .clickable { action() }
                                .heightIn(min = 56.dp)
                                .padding(vertical = 6.dp)
                        ) {
                            Icon(
                                icon,
                                contentDescription = label,
                                tint = MaterialTheme.colorScheme
                                    .onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography
                                    .labelMedium,
                                color = MaterialTheme.colorScheme
                                    .onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow =
                                    androidx.compose.ui.text.style
                                        .TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                // Clearance above the gesture bar in every
                // identity; navigationBarsPadding on the
                // column adds the real system inset, and the
                // flexible art area above absorbs any extra
                // height, so this never pushes labels off.
                Spacer(Modifier.height(8.dp))
            }
        }

        // Visualizer overlay (0.5.95): bars draw OVER the
        // bottom action card, as in 0.5.74, in every
        // identity and theme. The Canvas has no pointer
        // input, so taps pass through to the real action
        // bar underneath. The icon/label layer is then
        // redrawn above the bars (same geometry as the
        // real bar: column 20dp side padding, 12dp bottom
        // padding + 8dp spacer, 64dp min height, 4dp inner
        // padding) so Queue / Equalizer / Sleep timer /
        // Lyrics stay fully readable while the wave plays
        // over the card. The redraw is decorative only -
        // semantics cleared, no click handling - so screen
        // readers and taps still see exactly one bar.
        if (visSettings.enabled && song != null) {
            BottomWaveVisualizer(
                isPlaying = playerState.isPlaying,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height((88f * visSettings.sizeScale).dp)
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp)
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .clearAndSetSemantics { },
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val labels = listOf(
                    Icons.Filled.QueueMusic to "Queue",
                    Icons.Filled.GraphicEq to "Equalizer",
                    Icons.Filled.Bedtime to "Sleep timer",
                    Icons.Filled.Lyrics to "Lyrics"
                )
                labels.forEach { (icon, label) ->
                    Column(
                        horizontalAlignment =
                            Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .padding(vertical = 6.dp)
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme
                                .onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography
                                .labelMedium,
                            color = MaterialTheme.colorScheme
                                .onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow =
                                androidx.compose.ui.text.style
                                    .TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Lyrics bottom sheet. Local lyrics load first (.lrc sidecar, saved
 * fetch, embedded); the song's own source is fetched first when
 * the user taps Fetch — YouTube Music for an online song,
 * LRCLIB only when the source has none (device songs go
 * straight to LRCLIB) — and the result is saved on-device for
 * offline use. A picked .lrc file is copied into the same
 * saved-lyrics store. Synced lines highlight and auto-scroll
 * with playback position.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LyricsSheet(
    song: Song,
    positionMs: Long,
    onSeek: (Long) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by remember(song.id, song.uri) {
        mutableStateOf<LyricsResult?>(null)
    }
    var loadingLocal by remember(song.id, song.uri) { mutableStateOf(true) }
    var fetching by remember(song.id, song.uri) { mutableStateOf(false) }
    var hasSaved by remember(song.id, song.uri) { mutableStateOf(false) }
    var removingSaved by remember(song.id, song.uri) {
        mutableStateOf(false)
    }
    var pickingFile by remember(song.id, song.uri) { mutableStateOf(false) }
    var error by remember(song.id, song.uri) { mutableStateOf<String?>(null) }

    // Race guard: fetch/remove/pick run in the sheet scope and can
    // finish after the song changed (sheet stays open across a
    // track change). Every completion checks id+uri against the
    // CURRENT song before touching result/error/hasSaved/toasts,
    // so a late result for the previous song never lands on the
    // new one. (The repository work itself is keyed to the song
    // it started for, so saved files stay attached correctly.)
    val currentSong by rememberUpdatedState(song)
    fun isCurrent(targetId: Long, targetUri: Uri): Boolean =
        currentSong.id == targetId && currentSong.uri == targetUri

    LaunchedEffect(song.id, song.uri) {
        val targetId = song.id
        val targetUri = song.uri
        loadingLocal = true
        error = null
        // Streamed songs are fetched fresh every time: a saved copy
        // could belong to another song.
        val streamed = song.uri.scheme?.startsWith("http") == true &&
            LyricsRepository.videoIdFor(song) != null
        var local = if (streamed) null else LyricsRepository.loadLocal(context, song)
        if (local == null) {
            local = LyricsRepository.fetchFromSource(context, song).getOrNull()
        }
        val saved = LyricsRepository.hasSaved(context, song)
        if (isCurrent(targetId, targetUri)) {
            result = local
            hasSaved = saved
            loadingLocal = false
        }
    }

    fun fetchLyrics() {
        if (fetching || removingSaved || pickingFile) return
        val target = song
        fetching = true
        error = null
        scope.launch {
            // Source first: an online song's lyrics come from
            // YouTube Music itself; LRCLIB is only tried when
            // the source has none. Device songs go straight to
            // LRCLIB (see LyricsRepository.fetchFromSource).
            val fetched = LyricsRepository.fetchFromSource(context, target)
            if (!isCurrent(target.id, target.uri)) return@launch
            fetching = false
            fetched
                .onSuccess {
                    result = it
                    if (it.saveFailed) {
                        Toast.makeText(
                            context,
                            "Lyrics fetched, but they could not be " +
                                "saved on this device.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                .onFailure {
                    error = it.message
                        ?: "Could not fetch lyrics. Try again."
                }
            val saved = LyricsRepository.hasSaved(context, target)
            if (isCurrent(target.id, target.uri)) hasSaved = saved
        }
    }

    fun removeSavedLyrics() {
        if (removingSaved || fetching || pickingFile) return
        val target = song
        removingSaved = true
        error = null
        scope.launch {
            val removed = LyricsRepository.removeSaved(context, target)
            if (!isCurrent(target.id, target.uri)) return@launch
            hasSaved = LyricsRepository.hasSaved(context, target)
            if (!isCurrent(target.id, target.uri)) return@launch
            if (!removed) {
                Toast.makeText(
                    context,
                    "Saved lyrics could not be removed.",
                    Toast.LENGTH_LONG
                ).show()
            } else if (result?.source == LyricsSource.SAVED) {
                // The lyrics on screen were the saved ones; reload so
                // the next best local source (or none) takes over.
                // Freshly fetched lyrics stay on screen instead.
                loadingLocal = true
                val local = LyricsRepository.loadLocal(context, target)
                val saved = LyricsRepository.hasSaved(context, target)
                if (!isCurrent(target.id, target.uri)) return@launch
                result = local
                hasSaved = saved
                loadingLocal = false
            }
            removingSaved = false
        }
    }

    fun pickLyricsFile(uri: Uri) {
        if (pickingFile || fetching || removingSaved) return
        val target = song
        pickingFile = true
        error = null
        scope.launch {
            val picked = LyricsRepository.importPickedLyrics(
                context, target, uri
            )
            if (!isCurrent(target.id, target.uri)) return@launch
            pickingFile = false
            if (picked == null) {
                error = "That file does not contain readable lyrics."
            } else {
                result = picked
                if (picked.saveFailed) {
                    Toast.makeText(
                        context,
                        "Lyrics loaded, but they could not be " +
                            "saved on this device.",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    Toast.makeText(
                        context,
                        "Lyrics saved for this song",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            val saved = LyricsRepository.hasSaved(context, target)
            if (isCurrent(target.id, target.uri)) hasSaved = saved
        }
    }

    // .lrc files often report as application/octet-stream, so the
    // picker accepts any type and the content is validated on read.
    val pickLyricsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) pickLyricsFile(uri)
    }

    val lyrics = result

    var romanized by remember(song.id) { mutableStateOf(false) }
    // Artwork-derived sheet colour (0.5.79) outside Waifu
    // Theme. In the Waifu identity the sheet is a plain
    // see-through surface since 0.5.81 - no colour wash over
    // her background, same rule as the player.
    val lyricsArtwork = rememberSongArtwork(song)
    val lyricsAccent = remember(lyricsArtwork) {
        artworkAccentColor(lyricsArtwork)
    }
    ModalBottomSheet(
        // Waifu theme: see-through, so the artwork stays visible.
        // 2026-12-26: 0.55 alpha still read as "too black" in review,
        // so the tint is lightened to 0.40.
        containerColor = if (LocalWaifuTheme.current) {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.40f)
        } else {
            // Darkened artwork accent, deep navy fallback.
            lyricsAccent?.let { accent ->
                androidx.compose.ui.graphics.Color(
                    red = accent.red * 0.32f,
                    green = accent.green * 0.32f,
                    blue = accent.blue * 0.42f
                )
            } ?: androidx.compose.ui.graphics.Color(0xFF0A1433)
        },
        contentColor = if (LocalWaifuTheme.current) {
            MaterialTheme.colorScheme.onSurface
        } else androidx.compose.ui.graphics.Color.White,
        scrimColor = if (LocalWaifuTheme.current) {
            androidx.compose.ui.graphics.Color.Transparent
        } else androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        colors = listOf(
                            (lyricsAccent
                                ?: MaterialTheme.colorScheme.primary)
                                .copy(
                                    alpha = if (
                                        LocalWaifuTheme.current
                                    ) 0f else 0.34f
                                ),
                            androidx.compose.ui.graphics.Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lyrics",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            loadingLocal -> "Looking for lyrics..."
                            lyrics == null -> "${song.title} · ${song.artist}"
                            lyrics.isSynced ->
                                "Synced lyrics · ${lyrics.source.label}"
                            else -> "Lyrics · ${lyrics.source.label}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }
            if (error != null) {
                Text(
                    text = error ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Spacer(Modifier.height(12.dp))

            when {
                loadingLocal -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp)
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Checking .lrc file, saved and " +
                                "embedded lyrics...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                lyrics == null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp)
                    ) {
                        Icon(
                            Icons.Filled.Lyrics,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "No lyrics found for this song yet.",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (LyricsRepository.isOnlineSong(song)) {
                                "Fetch them from YouTube Music — the " +
                                    "song's own source. LRCLIB is tried " +
                                    "only if YouTube Music has none. " +
                                    "They are saved on this device, so " +
                                    "they work offline after that."
                            } else {
                                "Fetch them free from LRCLIB. They are " +
                                    "saved on this device, so they work " +
                                    "offline after that."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        // With saved lyrics present, the Re-fetch
                        // action above already covers this.
                        if (!hasSaved) Button(
                            onClick = { fetchLyrics() },
                            enabled = !fetching && !pickingFile
                        ) {
                            if (fetching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Fetching...")
                            } else {
                                Text("Fetch lyrics")
                            }
                        }
                    }
                }
                else -> {
                    val shown = if (romanized && android.os.Build.VERSION.SDK_INT >= 29) {
                        remember(lyrics) {
                            val latin = android.icu.text.Transliterator.getInstance("Any-Latin")
                            lyrics.copy(
                                lines = lyrics.lines.map {
                                    it.copy(text = latin.transliterate(it.text))
                                }
                            )
                        }
                    } else lyrics
                    SyncedLyricsView(
                        lyrics = shown,
                        large = true,
                        currentColor = if (LocalWaifuTheme.current) MaterialTheme.colorScheme.onSurface
                        else androidx.compose.ui.graphics.Color.White,
                        otherColor = if (LocalWaifuTheme.current) MaterialTheme.colorScheme.onSurfaceVariant
                        else androidx.compose.ui.graphics.Color(0xFF8A93B0),
                        positionMs = positionMs,
                        onLineClick = onSeek,
                        modifier = Modifier.height(
                                minOf(
                                    420,
                                    (LocalConfiguration.current
                                        .screenHeightDp * 0.55f).toInt()
                                ).dp
                            )
                    )
                    if (!lyrics.isSynced && !hasSaved) {
                        TextButton(
                            onClick = { fetchLyrics() },
                            enabled = !fetching && !pickingFile
                        ) {
                            Text(
                                if (fetching) "Fetching synced lyrics..."
                                else "Fetch synced lyrics"
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            // Actions under the lyrics, as in YouTube Music.
            val plain = lyrics?.lines?.joinToString("\n") { it.text }.orEmpty()
            val busy = fetching || pickingFile || removingSaved
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            ) {
                FilledTonalIconButton(
                    enabled = plain.isNotBlank(),
                    onClick = {
                        context.getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(
                                android.content.ClipData.newPlainText("Lyrics", plain)
                            )
                        Toast.makeText(context, "Lyrics copied", Toast.LENGTH_SHORT).show()
                    }
                ) { Icon(Icons.Filled.ContentCopy, contentDescription = "Copy") }
                FilledTonalIconButton(
                    enabled = plain.isNotBlank() && android.os.Build.VERSION.SDK_INT >= 29,
                    onClick = { romanized = !romanized }
                ) { Icon(Icons.Filled.Abc, contentDescription = "Romanize") }
                FilledTonalIconButton(enabled = !busy, onClick = { fetchLyrics() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Fetch again")
                }
                FilledTonalIconButton(
                    enabled = !busy,
                    onClick = { pickLyricsLauncher.launch(arrayOf("*/*")) }
                ) { Icon(Icons.Filled.FolderOpen, contentDescription = "Pick .lrc file") }
                if (hasSaved) {
                    FilledTonalIconButton(enabled = !busy, onClick = { removeSavedLyrics() }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Remove saved")
                    }
                }
            }
        }
    }
}

/** Custom sleep timer: hours and/or minutes, up to 24 hours total. */
@Composable
private fun CustomSleepTimerDialog(
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var hoursText by remember { mutableStateOf("") }
    var minutesText by remember { mutableStateOf("") }
    val hours = hoursText.toIntOrNull() ?: 0
    val minutes = minutesText.toIntOrNull() ?: 0
    val totalMinutes = hours * 60 + minutes
    val isValid = totalMinutes in 1..(24 * 60)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom sleep timer") },
        text = {
            Column {
                Text(
                    text = "Pause playback after:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { value ->
                            hoursText = value.filter { it.isDigit() }.take(2)
                        },
                        label = { Text("Hours") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { value ->
                            minutesText = value.filter { it.isDigit() }.take(4)
                        },
                        label = { Text("Minutes") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = when {
                        totalMinutes <= 0 ->
                            "Enter hours and/or minutes."
                        !isValid -> "Maximum is 24 hours."
                        totalMinutes < 60 ->
                            "Pauses in $totalMinutes min."
                        else -> {
                            val h = totalMinutes / 60
                            val m = totalMinutes % 60
                            if (m == 0) "Pauses in $h h."
                            else "Pauses in $h h $m min."
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (!isValid && totalMinutes > 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(totalMinutes) },
                enabled = isValid
            ) { Text("Set timer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * YouTube Music like / dislike for the playing online song,
 * in every identity (Waifu / Hibiki Main / Blazify - the one
 * row: like at the left corner, dislike at the right corner,
 * counts beside the thumbs on the inner side, 0.5.98).
 * [middle] is the Speed pill, held at the exact centre of
 * the row between the corners in every identity (0.5.100).
 * It renders even when the thumbs hide (device song / no
 * song), so no identity ever loses its speed pill.
 *
 * 0.5.97 root cause of the disappearing thumbs: this row used
 * to read the videoId imperatively (registry / watch URI)
 * with no subscription, and returned early when it was
 * missing. A song that reached the player without being
 * tapped - queue-advanced Up Next (only the tapped track was
 * registered), autoplay, a download with no registry entry -
 * or whose registration landed after the first composition
 * (notably right after the activity recreate an identity
 * switch performs) therefore hid the whole row, and nothing
 * recomposed it until the user manually changed song or
 * identity. The registry and download flows are now
 * collected, so the row appears the moment the videoId
 * resolves; queued tracks are registered when they join the
 * queue (MainActivity.playOnlineTrack) and downloads resolve
 * through DownloadsStore (LyricsRepository.videoIdFor), so
 * the id is also persisted across recreate / process death.
 * A device song still has no videoId and hides the row - it
 * has no YouTube rating to show, and none is invented.
 */
@Composable
private fun LikeDislikeRow(
    song: Song?,
    middle: @Composable () -> Unit = {}
) {
    // Subscriptions only: videoIdFor reads these stores, so
    // collecting them makes a late registration / download
    // rescan / backup restore recompose this row at once.
    val registry by com.dparadox.hibiki.data.OnlineTrackRegistry
        .tracks.collectAsState()
    val downloads by com.dparadox.hibiki.data.DownloadsStore
        .downloads.collectAsState()
    @Suppress("UNUSED_EXPRESSION")
    registry.size + downloads.size
    val videoId = song?.let { LyricsRepository.videoIdFor(it) }
    if (videoId == null) {
        // No YouTube rating to show (device song / nothing
        // playing): thumbs stay hidden, none invented -
        // but the Speed pill is not part of the rating and
        // still renders, exact centre, in every identity
        // (0.5.100).
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            middle()
        }
        return
    }
    LikeDislikeRowContent(videoId, middle)
}

@Composable
private fun LikeDislikeRowContent(
    videoId: String,
    middle: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth by com.dparadox.hibiki.data.OnlineAuthStore.state.collectAsState()
    // Persisted like state (OnlineLikesStore): restored on
    // activity create, so an identity switch / recreate shows
    // the same filled thumb without any manual change.
    val likes by com.dparadox.hibiki.data.OnlineLikesStore.likes.collectAsState()
    val state = likes[videoId] ?: com.dparadox.hibiki.data.OnlineLike.NONE

    fun rate(target: com.dparadox.hibiki.data.OnlineLike) {
        val message = if (!auth.hasSapCookie) "Sign in to rate tracks" else null
        if (message != null) {
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val next = if (state == target) com.dparadox.hibiki.data.OnlineLike.NONE else target
        scope.launch {
            if (com.dparadox.hibiki.data.InnertubeClient.setLike(videoId, next, auth)) {
                com.dparadox.hibiki.data.OnlineLikesStore.set(context, videoId, next)
            } else {
                android.widget.Toast.makeText(
                    context, "Couldn't update rating", android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val liked = state == com.dparadox.hibiki.data.OnlineLike.LIKED
    val disliked = state == com.dparadox.hibiki.data.OnlineLike.DISLIKED
    // Real counts beside the thumbs in every identity,
    // hidden when no source carries one - never faked.
    // Chain (0.5.93, see InnertubeClient.likeCounts):
    // YouTube Music /next, then plain YouTube WEB /next
    // (the Music answer carries no count field at all),
    // then Return YouTube Dislike for the dislike count
    // YouTube does not publish (Settings toggle, default
    // on). Cached per video, off the playback path.
    // Re-fetched when sign-in state lands, since the
    // first composition may run as guest.
    // 0.5.97: the toggle is read fresh (a prefs boolean), so
    // changing it in Settings applies without a recreate;
    // counts seed from the persisted LikeCountsStore, so an
    // identity switch shows the last real counts at once
    // instead of hiding them until the chain answers, and a
    // failed re-fetch never wipes a real count back to
    // hidden.
    val returnYouTubeDislike =
        com.dparadox.hibiki.data.HibikiPrefs(context)
            .returnYouTubeDislikeEnabled()
    var likeCount by remember(videoId, returnYouTubeDislike) {
        mutableStateOf(
            com.dparadox.hibiki.data.LikeCountsStore
                .counts(context, videoId, returnYouTubeDislike)
                .first
        )
    }
    var dislikeCount by remember(videoId, returnYouTubeDislike) {
        mutableStateOf(
            com.dparadox.hibiki.data.LikeCountsStore
                .counts(context, videoId, returnYouTubeDislike)
                .second
        )
    }
    LaunchedEffect(videoId, auth.hasSapCookie, returnYouTubeDislike) {
        val (fetchedLikes, fetchedDislikes) = runCatching {
            com.dparadox.hibiki.data.InnertubeClient
                .likeCounts(videoId, auth, returnYouTubeDislike)
        }.getOrDefault(null to null)
        if (fetchedLikes != null) likeCount = fetchedLikes
        if (fetchedDislikes != null) {
            dislikeCount = fetchedDislikes
        }
        com.dparadox.hibiki.data.LikeCountsStore.store(
            context, videoId, returnYouTubeDislike,
            fetchedLikes, fetchedDislikes
        )
    }
    // 0.5.98 corners (YouTube Music style): like group at
    // the start corner, dislike group at the end corner,
    // counts on the inner side of each thumb so the thumbs
    // anchor the corners whether or not a count has
    // loaded. 0.5.100 exact centre: the two corner groups
    // sit in EQUAL-weight side boxes and the Speed pill is
    // the unweighted middle, so the pill's centre is the
    // row's exact centre no matter how wide either count
    // is (the old weighted middle box was centred between
    // unequal groups, and the pill sat at its start inside
    // a scroll row - visibly off toward the like corner).
    // Colours come from the app theme (primary when
    // selected), so Light / Dark / AMOLED and every
    // identity (waifu companion colour included) follow
    // the theme exactly as before.
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconToggleButton(
                checked = liked,
                onCheckedChange = { rate(com.dparadox.hibiki.data.OnlineLike.LIKED) }
            ) {
                Icon(
                    if (liked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                    contentDescription = "Like"
                )
            }
            likeCount?.let { count ->
                Spacer(Modifier.width(2.dp))
                Text(
                    text = count,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        }
        Box(
            modifier = Modifier.padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            middle()
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd
        ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            dislikeCount?.let { count ->
                Text(
                    text = count,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(Modifier.width(2.dp))
            }
            FilledTonalIconToggleButton(
                checked = disliked,
                onCheckedChange = { rate(com.dparadox.hibiki.data.OnlineLike.DISLIKED) }
            ) {
                Icon(
                    if (disliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                    contentDescription = "Dislike"
                )
            }
        }
    }
    }
}

/** Headphone / video pill, as in YouTube Music. Theme colours. */
@Composable
private fun AudioVideoSwitch(
    videoSelected: Boolean,
    videoEnabled: Boolean,
    onAudio: () -> Unit,
    onVideo: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .background(
                scheme.surfaceVariant.copy(alpha = 0.6f),
                androidx.compose.foundation.shape.CircleShape
            )
            .padding(3.dp)
    ) {
        @Composable
        fun segment(
            selected: Boolean,
            enabled: Boolean,
            icon: androidx.compose.ui.graphics.vector.ImageVector,
            label: String,
            onClick: () -> Unit
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 56.dp, height = 36.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(
                        if (selected) scheme.secondaryContainer
                        else androidx.compose.ui.graphics.Color.Transparent
                    )
                    .clickable(enabled = enabled && !selected, onClick = onClick)
            ) {
                Icon(
                    icon,
                    contentDescription = label,
                    tint = scheme.onSurface.copy(alpha = if (enabled) 1f else 0.35f)
                )
            }
        }
        segment(!videoSelected, true, Icons.Filled.Headphones, "Audio", onAudio)
        segment(videoSelected, videoEnabled, Icons.Filled.SmartDisplay, "Video", onVideo)
    }
}
