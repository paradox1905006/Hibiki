package com.dparadox.hibiki.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Which song is playing, for the mark on list thumbnails. */
object NowPlayingMark {
    var songId by mutableStateOf<Long?>(null)
    var playing by mutableStateOf(false)
}

/** Sound-wave bars over the thumbnail of the playing song. */
@Composable
fun PlayingOverlay(songId: Long) {
    if (NowPlayingMark.songId != songId) return
    Box(
        modifier = Modifier
            .size(52.dp)
            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (NowPlayingMark.playing) {
            val wave = rememberInfiniteTransition(label = "wave")
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.height(22.dp)
            ) {
                listOf(420, 300, 520, 360).forEach { duration ->
                    val level by wave.animateFloat(
                        initialValue = 0.25f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            tween(duration, easing = LinearEasing), RepeatMode.Reverse
                        ),
                        label = "bar"
                    )
                    Box(Modifier.width(4.dp).height(22.dp * level).background(Color.White))
                }
            }
        } else {
            // Paused: still marked, bars at rest.
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(4) { Box(Modifier.width(4.dp).height(5.dp).background(Color.White)) }
            }
        }
    }
}
