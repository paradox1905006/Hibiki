package com.dparadox.hibiki.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.dparadox.hibiki.data.DownloadsStore
import com.dparadox.hibiki.data.VideoDownloads

/** Running downloads, shown at the top of the app. */
@Composable
fun DownloadStatusBar() {
    val audio by DownloadsStore.progress.collectAsState()
    val video by VideoDownloads.active.collectAsState()
    val rows = audio.map { (id, bytes) ->
        val percent = if (bytes.second > 0) (bytes.first * 100 / bytes.second).toInt() else 0
        (DownloadsStore.titles[id] ?: "Song") to percent
    } + video.values
    if (rows.isEmpty()) return
    Popup(alignment = Alignment.TopCenter) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.statusBarsPadding().padding(12.dp).fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp)) {
                // Two rows at most, so the screen stays usable.
                rows.take(2).forEach { (title, percent) ->
                    Text(
                        "Downloading $percent%  $title",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall
                    )
                    LinearProgressIndicator(
                        progress = { percent / 100f },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                }
                if (rows.size > 2) Text("and ${rows.size - 2} more")
            }
        }
    }
}
