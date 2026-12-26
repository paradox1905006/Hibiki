package com.dparadox.hibiki.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.dparadox.hibiki.data.InnertubeClient
import com.dparadox.hibiki.data.OnlineAuthStore
import com.dparadox.hibiki.data.OnlineTrack
import com.dparadox.hibiki.data.VideoDownloads
import com.dparadox.hibiki.data.VideoResult

/** Audio or video; for video, then the quality. */
@Composable
fun DownloadChoiceDialog(track: OnlineTrack, onAudio: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var video by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<VideoResult?>(null) }
    LaunchedEffect(video) {
        if (!video) return@LaunchedEffect
        result = try {
            InnertubeClient.videoStreams(track.videoId, OnlineAuthStore.state.value)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            VideoResult(emptyList(), e.message ?: "Could not load qualities")
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text(if (video) "Video quality" else "Download") },
        text = {
            Column {
                @Composable
                fun choice(label: String, onClick: () -> Unit) {
                    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
                        Text(label)
                    }
                }
                if (!video) {
                    choice("Audio") {
                        announceDownload(context)
                        onAudio()
                        onDismiss()
                    }
                    choice("Video") { video = true }
                } else {
                    val loaded = result
                    if (loaded == null) {
                        CircularProgressIndicator()
                    } else {
                        val usable = loaded.qualities.filter(VideoDownloads::canSave)
                        if (usable.isEmpty()) {
                            Text(loaded.reason.ifBlank { "No downloadable video" })
                        }
                        usable.forEach { quality ->
                            choice(quality.label) {
                                announceDownload(context)
                                VideoDownloads.start(context, track, quality)
                                onDismiss()
                            }
                        }
                    }
                }
            }
        }
    )
}

/** Says it started, and asks for the notification permission if missing. */
private fun announceDownload(context: android.content.Context) {
    android.widget.Toast.makeText(context, "Download started", android.widget.Toast.LENGTH_SHORT)
        .show()
    val permission = "android.permission.POST_NOTIFICATIONS"
    if (android.os.Build.VERSION.SDK_INT >= 33 &&
        context.checkSelfPermission(permission) !=
        android.content.pm.PackageManager.PERMISSION_GRANTED
    ) {
        var current: android.content.Context? = context
        while (current is android.content.ContextWrapper && current !is android.app.Activity) {
            current = current.baseContext
        }
        (current as? android.app.Activity)?.requestPermissions(arrayOf(permission), 71)
    }
}
