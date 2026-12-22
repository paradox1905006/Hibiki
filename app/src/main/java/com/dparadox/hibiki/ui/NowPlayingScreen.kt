package com.dparadox.hibiki.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.dparadox.hibiki.data.Song
import com.dparadox.hibiki.data.formatDuration
import com.dparadox.hibiki.player.PlayerUiState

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
    onAddCurrentToPlaylist: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    if (showDetails && song != null) {
        SongDetailsDialog(song = song, onDismiss = { showDetails = false })
    }
    if (showQueue) {
        ModalBottomSheet(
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
                    text = "${playerState.queue.size} songs in queue",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                if (playerState.queue.isEmpty()) {
                    Text(
                        text = "Queue is empty. Play a song first.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(420.dp)) {
                        itemsIndexed(playerState.queue) { index, item ->
                            val isCurrent = index == playerState.currentIndex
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
    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Close player")
                }
                Text(
                    text = "Now Playing",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onOpenEqualizer) {
                    Icon(Icons.Filled.GraphicEq, contentDescription = "Equalizer")
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Play next") },
                            leadingIcon = {
                                Icon(Icons.Filled.PlaylistPlay, contentDescription = null)
                            },
                            enabled = song != null,
                            onClick = { menuOpen = false; onPlayNextCurrent() }
                        )
                        DropdownMenuItem(
                            text = { Text("Add to queue") },
                            leadingIcon = {
                                Icon(Icons.Filled.PlaylistAdd, contentDescription = null)
                            },
                            enabled = song != null,
                            onClick = { menuOpen = false; onAddCurrentToQueue() }
                        )
                        DropdownMenuItem(
                            text = { Text("Up Next queue") },
                            leadingIcon = {
                                Icon(Icons.Filled.QueueMusic, contentDescription = null)
                            },
                            onClick = { menuOpen = false; showQueue = true }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(if (isFavorite) "Remove from favorites"
                                else "Add to favorites")
                            },
                            leadingIcon = {
                                Icon(Icons.Filled.Favorite, contentDescription = null)
                            },
                            enabled = song != null,
                            onClick = { menuOpen = false; onToggleFavorite() }
                        )
                        DropdownMenuItem(
                            text = { Text("Add to playlist") },
                            leadingIcon = {
                                Icon(Icons.Filled.QueueMusic, contentDescription = null)
                            },
                            enabled = song != null,
                            onClick = {
                                menuOpen = false
                                onAddCurrentToPlaylist()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Song info") },
                            leadingIcon = {
                                Icon(Icons.Filled.Info, contentDescription = null)
                            },
                            enabled = song != null,
                            onClick = { menuOpen = false; showDetails = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Equalizer") },
                            leadingIcon = {
                                Icon(Icons.Filled.GraphicEq, contentDescription = null)
                            },
                            onClick = { menuOpen = false; onOpenEqualizer() }
                        )
                        // Sleep timer options
                        listOf(15, 30, 45, 60).forEach { minutes ->
                            DropdownMenuItem(
                                text = { Text("Sleep timer · $minutes min") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Bedtime, contentDescription = null)
                                },
                                onClick = {
                                    menuOpen = false
                                    onSetSleepTimer(minutes)
                                }
                            )
                        }
                        if (playerState.sleepTimerEndsAtMs != null) {
                            DropdownMenuItem(
                                text = { Text("Cancel sleep timer") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Close, contentDescription = null)
                                },
                                onClick = {
                                    menuOpen = false
                                    onSetSleepTimer(null)
                                }
                            )
                        }
                    }
                }
            }
            if (playerState.sleepTimerEndsAtMs != null) {
                val remainingMin = ((playerState.sleepTimerEndsAtMs -
                    System.currentTimeMillis()) / 60000L).coerceAtLeast(0L)
                Text(
                    text = "Sleep timer: pauses in about $remainingMin min",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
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
            AnimatedContent(
                targetState = song?.id,
                transitionSpec = {
                    (fadeIn() + scaleIn(initialScale = 0.94f)) togetherWith fadeOut()
                },
                label = "nowPlayingArt"
            ) {
                AlbumArt(
                    song = song,
                    size = 300.dp,
                    cornerRadius = 32.dp,
                    modifier = Modifier.scale(artScale),
                    // No thumbnail: companion face instead of the
                    // plain note; tap cycles her expression.
                    companionFallback = true,
                    companionInteractive = true
                )
            }

            Spacer(Modifier.height(24.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song?.title ?: "Nothing playing",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                    Text(
                        text = song?.artist ?: "Pick a song from your library",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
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

            Spacer(Modifier.height(14.dp))

            var scrubbing by remember { mutableStateOf(false) }
            var scrubFraction by remember { mutableFloatStateOf(0f) }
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

            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = { onSeekBy(-10_000L) }, enabled = song != null) {
                    Icon(Icons.Filled.Replay10, contentDescription = "Back 10 seconds")
                    Spacer(Modifier.width(4.dp))
                    Text("10s")
                }
                TextButton(onClick = { showQueue = true }) {
                    Icon(Icons.Filled.QueueMusic, contentDescription = "Up Next")
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (playerState.queue.isEmpty()) "Up Next"
                        else "Up Next (${playerState.queue.size})"
                    )
                }
                TextButton(onClick = { onSeekBy(10_000L) }, enabled = song != null) {
                    Text("10s")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Filled.Forward10, contentDescription = "Forward 10 seconds")
                }
            }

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
