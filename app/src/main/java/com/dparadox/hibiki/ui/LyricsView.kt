package com.dparadox.hibiki.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.data.LyricsResult

/**
 * YouTube Music style synced lyrics, shared by the player sheet
 * and the lock screen: the line being sung right now is large,
 * bold and fully bright; lines already sung fade furthest back,
 * upcoming lines stay grey. The list auto-scrolls so the current
 * line sits about a third down the view. Tapping a synced line
 * seeks playback to that line when [onLineClick] is given.
 * Plain (unsynced) lyrics render as a simple scrollable list.
 */
@Composable
fun SyncedLyricsView(
    lyrics: LyricsResult,
    positionMs: Long,
    modifier: Modifier = Modifier,
    currentColor: Color = MaterialTheme.colorScheme.primary,
    otherColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign: TextAlign = TextAlign.Start,
    onLineClick: ((Long) -> Unit)? = null,
    /** YouTube Music style: every line large and bold. */
    large: Boolean = false,
    /** For small boxes (lock screen): less padding, so lines fit. */
    compact: Boolean = false
) {
    val currentIndex = if (lyrics.isSynced) {
        lyrics.lines.indexOfLast {
            (it.timeMs ?: Long.MAX_VALUE) <= positionMs
        }
    } else {
        -1
    }
    // Keyed by lyrics identity so a track change does not keep
    // the previous song's scroll offset (plain lyrics especially).
    val listState = remember(lyrics) { LazyListState() }
    // Pause auto-scroll for a few seconds after the user scrolls
    // manually, so reading ahead is not yanked back every line.
    var lastUserScrollMs by remember(lyrics) { mutableLongStateOf(0L) }
    LaunchedEffect(listState) {
        // DragInteraction only fires for real user drags, not for
        // our own animateScrollToItem, so auto-scroll does not
        // pause itself.
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                lastUserScrollMs = System.currentTimeMillis()
            }
        }
    }
    LaunchedEffect(currentIndex, lyrics) {
        if (System.currentTimeMillis() - lastUserScrollMs < 5_000L &&
            lastUserScrollMs != 0L
        ) {
            return@LaunchedEffect
        }
        if (lyrics.lines.isEmpty() || !lyrics.isSynced) {
            return@LaunchedEffect
        }
        if (currentIndex >= 0) {
            // Keep the current line about a third down the view,
            // like YouTube Music, instead of pinned to the top.
            val viewport = listState.layoutInfo.viewportSize.height
            val offset = if (viewport <= 0) -160
            else if (compact) -(viewport / 6) else -(viewport / 3)
            listState.animateScrollToItem(currentIndex, offset)
        } else {
            // Before the first line / seeked back to the start.
            listState.animateScrollToItem(0)
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(vertical = if (compact) 16.dp else 120.dp)
    ) {
        itemsIndexed(
            lyrics.lines,
            key = { index, line -> "$index-${line.timeMs}-${line.text.hashCode()}" }
        ) { index, line ->
            if (line.text.isBlank()) {
                Spacer(Modifier.height(16.dp))
            } else {
                val isCurrent = index == currentIndex
                val targetColor = when {
                    isCurrent -> currentColor
                    !lyrics.isSynced -> otherColor.copy(alpha = 0.95f)
                    currentIndex >= 0 && index < currentIndex ->
                        otherColor.copy(alpha = 0.38f)
                    else -> otherColor.copy(alpha = 0.62f)
                }
                val color by animateColorAsState(
                    targetValue = targetColor,
                    animationSpec = tween(350),
                    label = "lyricColor"
                )
                val scale by animateFloatAsState(
                    targetValue = if (isCurrent) 1f else 0.94f,
                    animationSpec = tween(350),
                    label = "lyricScale"
                )
                val lineAlpha by animateFloatAsState(
                    targetValue = if (isCurrent || !lyrics.isSynced) {
                        1f
                    } else {
                        0.85f
                    },
                    animationSpec = tween(350),
                    label = "lyricAlpha"
                )
                Text(
                    text = line.text,
                    style = if (large) {
                        MaterialTheme.typography.headlineMedium
                    } else if (isCurrent) {
                        MaterialTheme.typography.headlineSmall
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    fontWeight = if (isCurrent || large) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Medium
                    },
                    color = color,
                    textAlign = textAlign,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(lineAlpha)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            transformOrigin =
                                androidx.compose.ui.graphics.TransformOrigin(
                                    if (textAlign == TextAlign.Center) {
                                        0.5f
                                    } else {
                                        0f
                                    },
                                    0.5f
                                )
                        }
                        .padding(vertical = 7.dp, horizontal = 4.dp)
                        .then(
                            if (onLineClick != null &&
                                line.timeMs != null
                            ) {
                                Modifier.clickable {
                                    onLineClick(line.timeMs)
                                }
                            } else {
                                Modifier
                            }
                        )
                )
            }
        }
    }
}
