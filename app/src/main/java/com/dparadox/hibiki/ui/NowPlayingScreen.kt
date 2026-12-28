package com.dparadox.hibiki.ui

import androidx.compose.ui.draw.blur
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Abc
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Slider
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
import com.dparadox.hibiki.data.LyricsRepository
import com.dparadox.hibiki.data.LyricsResult
import com.dparadox.hibiki.data.LyricsSource
import com.dparadox.hibiki.data.Song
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
    onSetPitch: (Int) -> Unit = {},
    onToggleReverse: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var showCustomSleepTimer by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // One shared art mode (ThumbnailMode.kt): the menu below
    // writes it, AlbumArt reads it — Now Playing and the
    // mini-player always agree, and the mode survives restarts.
    val artMode = rememberThumbnailMode()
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
                    text = "Up Next",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${maxOf(0, playerState.queue.size - playerState.currentIndex - 1)} songs in queue",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
    // Soft blur behind the see-through lyrics (Android 12+).
    val blurBehind = showLyrics && LocalWaifuTheme.current
    Box(
        modifier = modifier.fillMaxSize()
            .then(if (blurBehind) Modifier.blur(16.dp) else Modifier)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 12.dp),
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
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Close player")
                }
                // Balances the two buttons on the right, so the
                // switch sits in the true centre.
                Spacer(Modifier.size(48.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    AudioVideoSwitch(
                        videoSelected = videoSelected,
                        videoEnabled = videoAvailable,
                        onAudio = { VideoSwitch.stop() },
                        onVideo = { openVideo() }
                    )
                }
                IconButton(onClick = onOpenEqualizer) {
                    Icon(Icons.Filled.GraphicEq, contentDescription = "Equalizer")
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More options")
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
                            add(HibikiMenuItem("Up Next queue",
                                Icons.Filled.QueueMusic) { showQueue = true })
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
                            ThumbnailMode.entries.forEach { mode ->
                                add(HibikiMenuItem(
                                    mode.label,
                                    if (artMode == mode) Icons.Filled.Check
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
                            add(HibikiMenuItem("Lyrics",
                                Icons.Filled.Lyrics, song != null) {
                                showLyrics = true
                            })
                            listOf(5, 10, 15).forEach { minutes ->
                                add(HibikiMenuItem(
                                    "Sleep timer \u00b7 $minutes min",
                                    Icons.Filled.Bedtime) {
                                    onSetSleepTimer(minutes)
                                })
                            }
                            add(HibikiMenuItem("Sleep timer \u00b7 Custom...",
                                Icons.Filled.Bedtime) {
                                showCustomSleepTimer = true
                            })
                            add(HibikiMenuItem("Sleep at end of this song",
                                Icons.Filled.Bedtime, song != null) {
                                onSetSleepTimerEndOfSong(true)
                            })
                            if (playerState.sleepTimerEndsAtMs != null ||
                                playerState.sleepAtEndOfSong
                            ) {
                                add(HibikiMenuItem("Cancel sleep timer",
                                    Icons.Filled.Close) {
                                    // The two modes are exclusive, so
                                    // cancel only the armed one: calling
                                    // both showed two toasts.
                                    if (playerState.sleepAtEndOfSong) {
                                        onSetSleepTimerEndOfSong(false)
                                    } else {
                                        onSetSleepTimer(null)
                                    }
                                })
                            }
                        }
                    )
                }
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

            Spacer(Modifier.height(18.dp))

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
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val artSize = minOf(280.dp, maxWidth)
                // YouTube Music size: a 16:9 box across the screen,
                // 8 dp from each edge so the round corners show.
                val videoWidth = maxWidth + 32.dp
                Box(
                    modifier = Modifier.height(artSize).fillMaxWidth(),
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
                  } else when (artMode) {
                    ThumbnailMode.HIDDEN -> {
                        // Nothing: no face, no thumbnail, no
                        // card — the empty transparent box above
                        // is the whole rendering.
                    }
                    ThumbnailMode.CHARACTER_FACE -> {
                        CompanionArtFallback(size = artSize, interactive = true)
                    }
                    ThumbnailMode.SHOW_THUMBNAIL -> {
                        AnimatedContent(
                            targetState = song?.id,
                            transitionSpec = {
                                (fadeIn() + scaleIn(initialScale = 0.94f)) togetherWith fadeOut()
                            },
                            label = "nowPlayingArt"
                        ) {
                            AlbumArt(
                                song = song,
                                size = artSize,
                                cornerRadius = 32.dp,
                                modifier = Modifier.scale(artScale),
                                // No thumbnail: companion face instead of
                                // the plain note; tap cycles her expression.
                                companionFallback = true,
                                companionInteractive = true,
                                useArtMode = true
                            )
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

            Spacer(Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    // 2026-12-26: the marquee used to let a long
                    // title scroll past and get clipped mid-word;
                    // it now shrinks to fit instead, only falling
                    // back to "..." at the smallest readable size.
                    ShrinkToFitText(
                        text = song?.title ?: "Nothing playing",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    ShrinkToFitText(
                        text = song?.artist ?: "Pick a song from your library",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { showLyrics = true },
                    enabled = song != null
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lyrics,
                        contentDescription = "Lyrics",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                }
                IconButton(onClick = onToggleFavorite, enabled = song != null) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite
                        else Icons.Filled.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFavorite) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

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
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = formatDuration(
                        if (scrubbing) (scrubFraction * duration).toLong()
                        else playerState.positionMs
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatDuration(duration),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(4.dp))
            // One swipeable action row, YouTube Music style.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                song?.let { LikeDislikeRow(it) }
                FilledTonalButton(onClick = { showQueue = true }) {
                    Icon(Icons.Filled.QueueMusic, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    val waiting = playerState.queue.size - playerState.currentIndex - 1
                    Text(if (waiting > 0) "Up Next ($waiting)" else "Up Next")
                }
                FilledTonalButton(onClick = { onSeekBy(-10_000L) }, enabled = song != null) {
                    Icon(Icons.Filled.Replay10, contentDescription = "Back 10 seconds")
                }
                FilledTonalButton(onClick = { onSeekBy(10_000L) }, enabled = song != null) {
                    Icon(Icons.Filled.Forward10, contentDescription = "Forward 10 seconds")
                }
                FilledTonalButton(onClick = {
                    val speeds = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f)
                    val idx = speeds.indexOfFirst { it >= playerState.speed - 0.01f }
                    onSetSpeed(speeds[(idx + 1) % speeds.size])
                }) { Text("Speed ${playerState.speed}x") }
                FilledTonalButton(onClick = { onSetPitch(playerState.pitchSemitones - 1) }) {
                    Text("Pitch -")
                }
                Text(
                    text = if (playerState.pitchSemitones > 0)
                        "+${playerState.pitchSemitones}" else "${playerState.pitchSemitones}",
                    style = MaterialTheme.typography.bodyMedium
                )
                FilledTonalButton(onClick = { onSetPitch(playerState.pitchSemitones + 1) }) {
                    Text("Pitch +")
                }
                FilledTonalButton(
                    onClick = onToggleReverse,
                    enabled = song != null && !playerState.reversePreparing
                ) {
                    Text(
                        when {
                            playerState.reversePreparing -> "Reversing..."
                            playerState.reverse -> "Reverse ON"
                            else -> "Reverse"
                        }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        Icons.Filled.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (playerState.shuffleEnabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onPrevious, enabled = song != null) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        modifier = Modifier.size(40.dp)
                    )
                }
                FilledIconButton(
                    onClick = onTogglePlayPause,
                    enabled = song != null,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.size(76.dp)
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
                        modifier = Modifier.size(40.dp)
                    )
                }
                IconButton(onClick = onCycleRepeat) {
                    Icon(
                        imageVector = if (playerState.repeatMode == Player.REPEAT_MODE_ONE)
                            Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = "Repeat",
                        tint = if (playerState.repeatMode != Player.REPEAT_MODE_OFF)
                            MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.weight(1f))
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
    ModalBottomSheet(
        // Waifu theme: see-through, so the artwork stays visible.
        // 2026-12-26: 0.55 alpha still read as "too black" in review,
        // so the tint is lightened to 0.40.
        containerColor = if (LocalWaifuTheme.current) {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.40f)
        } else androidx.compose.ui.graphics.Color(0xFF0A1433),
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

/** YouTube Music like / dislike for the playing online song. */
@Composable
private fun LikeDislikeRow(song: Song) {
    val videoId = LyricsRepository.videoIdFor(song) ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth by com.dparadox.hibiki.data.OnlineAuthStore.state.collectAsState()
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
    Row(verticalAlignment = Alignment.CenterVertically) {
        // Colours come from the app theme (primary when selected).
        FilledTonalIconToggleButton(
            checked = liked,
            onCheckedChange = { rate(com.dparadox.hibiki.data.OnlineLike.LIKED) }
        ) {
            Icon(
                if (liked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                contentDescription = "Like"
            )
        }
        androidx.compose.foundation.layout.Spacer(Modifier.width(4.dp))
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
