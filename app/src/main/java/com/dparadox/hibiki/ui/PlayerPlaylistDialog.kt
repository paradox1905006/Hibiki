package com.dparadox.hibiki.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.data.InnertubeClient
import com.dparadox.hibiki.data.OnlineAuthStore
import com.dparadox.hibiki.data.OnlineLike
import com.dparadox.hibiki.data.OnlineLikesStore
import com.dparadox.hibiki.data.OnlinePlaylist
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The one "Add to playlist" box, for the lists and the player.
 * Playlists that already hold the song are ticked and locked.
 */
@Composable
fun PlaylistPickerDialog(
    videoId: String,
    songTitle: String,
    playlists: List<OnlinePlaylist>,
    loading: Boolean,
    onConfirm: (ids: List<String>, newTitle: String) -> Unit,
    onDismiss: () -> Unit
) {
    val auth = OnlineAuthStore.state.value
    // playlist id -> does it already hold this song (absent = checking)
    val holds = remember(videoId) { mutableStateMapOf<String, Boolean>() }
    val picked = remember(videoId) { mutableStateMapOf<String, Boolean>() }
    var newTitle by remember(videoId) { mutableStateOf("") }
    LaunchedEffect(videoId, playlists) {
        playlists.forEach { playlist ->
            launch {
                holds[playlist.id] = try {
                    InnertubeClient.getPlaylist(playlist.id, auth)
                        .any { it.videoId == videoId }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    false
                }
            }
        }
    }
    val chosen = picked.filter { it.value && holds[it.key] != true }.keys.toList()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to YouTube playlist") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(songTitle, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                if (!auth.signedIn) {
                    Text("Sign in to add songs to your playlists.")
                    return@Column
                }
                if (loading) CircularProgressIndicator()
                playlists.forEach { playlist ->
                    val state = holds[playlist.id]
                    val already = state == true
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = state == false) {
                                picked[playlist.id] = picked[playlist.id] != true
                            }
                            .padding(vertical = 2.dp)
                    ) {
                        Checkbox(
                            checked = already || picked[playlist.id] == true,
                            enabled = state == false,
                            onCheckedChange = { picked[playlist.id] = it }
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(playlist.title, fontWeight = FontWeight.SemiBold)
                            Text(
                                when {
                                    already -> "Already in this playlist"
                                    state == null -> "Checking..."
                                    playlist.trackCount > 0 -> "${playlist.trackCount} tracks"
                                    else -> "Playlist"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (already) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    label = { Text("or new playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = auth.signedIn && (chosen.isNotEmpty() || newTitle.isNotBlank()),
                onClick = { onConfirm(chosen, newTitle.trim()) }
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Liked Music is filled by liking, not by a playlist edit. */
suspend fun addSongTo(context: android.content.Context, playlistId: String, videoId: String): Boolean {
    val auth = OnlineAuthStore.state.value
    if (playlistId != "LM") return InnertubeClient.addToPlaylist(playlistId, videoId, auth)
    val liked = InnertubeClient.setLike(videoId, OnlineLike.LIKED, auth)
    if (liked) OnlineLikesStore.set(context, videoId, OnlineLike.LIKED)
    return liked
}

/** The box as opened from the player. */
@Composable
fun PlayerPlaylistDialog(videoId: String, songTitle: String, onDismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val auth = OnlineAuthStore.state.value
    var playlists by remember { mutableStateOf<List<OnlinePlaylist>?>(null) }
    LaunchedEffect(Unit) {
        playlists = try {
            InnertubeClient.getUserPlaylists(auth)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
    PlaylistPickerDialog(
        videoId = videoId,
        songTitle = songTitle,
        playlists = playlists.orEmpty(),
        loading = playlists == null,
        onDismiss = onDismiss,
        onConfirm = { ids, newTitle ->
            onDismiss()
            // Own scope: the dialog is already closed.
            CoroutineScope(Dispatchers.Main).launch {
                val ok = runCatching {
                    val all = ids.toMutableList()
                    if (newTitle.isNotEmpty()) {
                        all.add(InnertubeClient.createPlaylist(newTitle, auth) ?: error("create"))
                    }
                    all.map { addSongTo(context, it, videoId) }.all { it }
                }.getOrDefault(false)
                Toast.makeText(
                    context, if (ok) "Added to playlist" else "Add failed", Toast.LENGTH_SHORT
                ).show()
            }
        }
    )
}
