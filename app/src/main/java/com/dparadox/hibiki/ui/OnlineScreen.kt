// Hibiki — GPL-3.0. Online home (YouTube Music), Metrolist style.
//
// Layout follows Metrolist's Home: a search bar, then shelves
// (Quick picks and friends) from the YouTube Music browse feed,
// track rows with a menu for Play / Like / Dislike / Download /
// Subscribe / Add to YouTube playlist. The waifu theme, companion
// and EQ are Hibiki's own — this screen reuses HibikiTheme colors,
// glassCardColor() / .liquidGlass() and the shared EqQuickBar; it
// does not restyle anything Metrolist.
//
// Signed-out browsing works (anonymous visitor session). Like,
// playlist edits and subscribe need sign-in and degrade
// gracefully with a toast when signed out.
//
// Like / subscribe state is persisted (OnlineLikesStore /
// OnlineSubscriptionsStore) and written only after the server
// call succeeds — it is not kept in one composable's memory.
// Playlist edits use the browse/edit_playlist protocol
// (see InnertubeClient).
package com.dparadox.hibiki.ui

import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.VideoLibrary
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.webkit.CookieManager
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbDownOffAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.data.DesignIdentity
import com.dparadox.hibiki.data.DownloadsStore
import com.dparadox.hibiki.data.BrowseTileKind
import com.dparadox.hibiki.data.HomeLoadResult
import com.dparadox.hibiki.data.HomeProblem
import com.dparadox.hibiki.data.InnertubeClient
import com.dparadox.hibiki.data.OnlineAuthStore
import com.dparadox.hibiki.data.OnlineBrowseTile
import com.dparadox.hibiki.data.OnlineConnectivity
import com.dparadox.hibiki.data.OnlineHomeCache
import com.dparadox.hibiki.data.OnlineLibraryCache
import com.dparadox.hibiki.data.OnlineLike
import com.dparadox.hibiki.data.OnlineLikesStore
import com.dparadox.hibiki.data.OnlinePlaylist
import com.dparadox.hibiki.data.OnlineShelf
import com.dparadox.hibiki.data.OnlineStsStore
import com.dparadox.hibiki.data.OnlineSubscriptionsStore
import com.dparadox.hibiki.data.OnlineTrack
import com.dparadox.hibiki.data.OnlineTrackRegistry
import com.dparadox.hibiki.data.StatsStore
import com.dparadox.hibiki.data.formatDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

// Small in-memory thumbnail cache (no image library in Hibiki).
private val thumbnailCache = object : LruCache<String, Bitmap>(4 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int =
        value.byteCount / 1024
}

@Composable
private fun OnlineThumbnail(
    url: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp
) {
    var bitmap by remember(url) {
        mutableStateOf(url?.let { thumbnailCache.get(it) })
    }
    LaunchedEffect(url) {
        if (url == null || bitmap != null) return@LaunchedEffect
        val bmp = withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                BitmapFactory.decodeStream(connection.inputStream)
            } catch (e: Exception) {
                null
            } finally {
                // Disconnect even when decoding throws, or the
                // connection leaks (audit leak fix).
                connection?.disconnect()
            }
        }
        if (bmp != null) {
            thumbnailCache.put(url, bmp)
            bitmap = bmp
        }
    }
    val shape = RoundedCornerShape(cornerRadius)
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape)
        )
    } else {
        Box(
            modifier = modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            // Capped glyph: a missing thumbnail must never
            // become a giant placeholder icon (0.5.79).
            Icon(
                Icons.Filled.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}


/** Normalised dedupe key: case/punctuation/space-insensitive. */
private fun dedupeKey(vararg parts: String): String =
    parts.joinToString("|") { part ->
        part.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    }

/**
 * Dedupe by id first, then by normalised title+artist/subtitle
 * (0.5.79): the same playlist could arrive twice from the home
 * feed (own playlists + a shelf tile) and showed twice in the
 * grid. First occurrence wins, order is preserved.
 */
private fun <T> dedupeByIdThenTitle(
    items: List<T>,
    id: (T) -> String,
    title: (T) -> String,
    subtitle: (T) -> String = { "" }
): List<T> = items
    .distinctBy { id(it).ifBlank { dedupeKey(title(it), subtitle(it)) } }
    .distinctBy { dedupeKey(title(it), subtitle(it)) }

private fun dedupePlaylists(items: List<OnlinePlaylist>) =
    dedupeByIdThenTitle(items, { it.id }, { it.title })

private fun dedupeTiles(items: List<OnlineBrowseTile>) =
    dedupeByIdThenTitle(items, { it.browseId }, { it.title }, { it.subtitle })

private fun dedupeTracks(items: List<OnlineTrack>) =
    dedupeByIdThenTitle(items, { it.videoId }, { it.title }, { it.artist })

/** Liked Music's own YouTube thumbnail is a giant thumbs-up glyph. */
private fun isLikedMusic(id: String, title: String): Boolean =
    id == "LM" || id == "LL" ||
        title.equals("Liked Music", ignoreCase = true)

/**
 * Artwork collage (0.5.79) replacing the giant Liked Music
 * thumbs-up: up to four real thumbnails in a 2x2 grid; with
 * none available, a gradient with a small heart, never a
 * giant placeholder glyph.
 */
@Composable
private fun ArtworkCollage(
    urls: List<String>,
    modifier: Modifier = Modifier
) {
    val art = urls.filter { it.isNotBlank() }.distinct().take(4)
    if (art.isEmpty()) {
        Box(
            modifier = modifier.background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.tertiary
                    )
                )
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Favorite,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(36.dp)
            )
        }
        return
    }
    Column(modifier = modifier) {
        for (row in 0 until 2) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                for (col in 0 until 2) {
                    val url = art.getOrNull(row * 2 + col)
                        ?: art[(row * 2 + col) % art.size]
                    OnlineThumbnail(
                        url,
                        Modifier.weight(1f).fillMaxHeight(),
                        cornerRadius = 0.dp
                    )
                }
            }
        }
    }
}

/**
 * Section header. Main layout (Main + Waifu Theme, 0.5.90):
 * large title with the subtitle as an outline pill on the
 * right. Blazify (0.5.87): a plain bold section title on
 * the left with the count/subtitle in the accent colour on
 * the right, like the reference home shelves.
 */
@Composable
private fun ShelfHeader(title: String, subtitle: String = "") {
    if (LocalDesignIdentity.current == DesignIdentity.BLAZIFY) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 22.dp, bottom = 10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        return
    }
    if (usesMainLayout()) {
        // Main-layout section header (0.5.88): large title
        // on the left, subtitle as an outline pill on
        // the right, like the approved mockup ("Made for
        // you" / "Curated"). No dead "See all" button: the
        // pill is a label, not a control. In Waifu Theme the
        // pill gets a light see-through fill so its text
        // stays readable over the pose background.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp, bottom = 10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (subtitle.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .then(
                            if (LocalWaifuTheme.current) {
                                Modifier.background(
                                    glassCardColor(
                                        MaterialTheme.colorScheme
                                            .surfaceContainer
                                    )
                                )
                            } else {
                                Modifier
                            }
                        )
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary
                                .copy(alpha = 0.55f),
                            RoundedCornerShape(50)
                        )
                        .padding(
                            horizontal = 12.dp, vertical = 5.dp
                        )
                ) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography
                            .labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        return
    }
}

// Header inside the Online track popup, mirroring
// SongPopupHeader in HomeScreen.kt: art on the left, title
// and artist on the right, duration as a small chip.
@Composable
private fun OnlineTrackPopupHeader(track: OnlineTrack) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OnlineThumbnail(track.thumbnailUrl, Modifier.size(52.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (track.artist.isNotBlank()) {
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (track.durationMs > 0) {
            Text(
                text = formatDuration(track.durationMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OnlineTrackRow(
    track: OnlineTrack,
    like: OnlineLike,
    isSubscribed: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    downloadProgress: Pair<Long, Long>?,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onLike: () -> Unit,
    onDislike: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onSubscribe: (() -> Unit)?,
    onAddToPlaylist: () -> Unit,
    onRemoveFromPlaylist: (() -> Unit)? = null
) {
    var menuOpen by remember { mutableStateOf(false) }
    var chooseDownload by remember { mutableStateOf(false) }
    var showRemoved by remember { mutableStateOf(false) }
    if (chooseDownload) {
        DownloadChoiceDialog(track, onAudio = onDownload) { chooseDownload = false }
    }
    if (showRemoved) {
        AlertDialog(
            onDismissRequest = { showRemoved = false },
            text = { Text("This song is no longer available on YouTube") },
            confirmButton = {
                if (onRemoveFromPlaylist != null) {
                    TextButton(onClick = {
                        showRemoved = false
                        onRemoveFromPlaylist()
                    }) { Text("Remove song") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoved = false }) { Text("Close") }
            }
        )
    }
    // Blazify rows (0.5.87) are plain list rows on the canvas -
    // no card - with the duration inline after the artist, like
    // the reference Quick picks list.
    val blazifyRow =
        LocalDesignIdentity.current == DesignIdentity.BLAZIFY
    // Main-layout rows (0.5.88; Waifu Theme since 0.5.90):
    // compact two-line row with the duration on the right,
    // like the mockup Made for you list; no third duration
    // line. In Waifu Theme the row sits on a light
    // see-through tint so title/artist stay readable over
    // the pose background (Main rows stay plain on canvas).
    val mainRow = usesMainLayout()
    val waifuRow = LocalWaifuTheme.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (track.unavailable) 0.38f else 1f)
                .then(
                    if (waifuRow) {
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                glassCardColor(
                                    MaterialTheme.colorScheme
                                        .surfaceContainerLow
                                )
                            )
                    } else {
                        Modifier
                    }
                )
                .clickable { if (track.unavailable) showRemoved = true else onPlay() }
                .padding(
                    horizontal = if (waifuRow) 8.dp else 0.dp,
                    vertical = 8.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                OnlineThumbnail(
                    track.thumbnailUrl,
                    Modifier.size(if (mainRow) 48.dp else 52.dp),
                    cornerRadius = when {
                        blazifyRow -> 8.dp
                        mainRow -> 12.dp
                        else -> 10.dp
                    }
                )
                PlayingOverlay(com.dparadox.hibiki.data.OnlineId.idFor(track.videoId))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOf(
                        track.artist, track.album,
                        if (blazifyRow && track.durationMs > 0L) {
                            formatDuration(track.durationMs)
                        } else {
                            ""
                        }
                    ).filter { it.isNotBlank() }
                        .joinToString(" • "),
                    style = if (mainRow) {
                        MaterialTheme.typography.bodySmall
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (mainRow && track.durationMs > 0L) {
                Text(
                    text = formatDuration(track.durationMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme
                        .onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(Modifier.width(6.dp))
            }
            if (like == OnlineLike.LIKED) {
                Icon(
                    Icons.Filled.Favorite,
                    contentDescription = "Liked",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            } else if (like == OnlineLike.DISLIKED) {
                Icon(
                    Icons.Filled.ThumbDown,
                    contentDescription = "Disliked",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            if (isDownloaded) {
                Icon(
                    Icons.Filled.Download,
                    contentDescription = "Downloaded",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "More")
                }
                // Same themed popup as the Library/Device song
                // menu (HibikiPopupMenu: theme-tinted translucent
                // panel, large curved corners, header with art
                // and metadata) — the old plain black
                // DropdownMenu did not match the waifu theme.
                HibikiPopupMenu(
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    header = { OnlineTrackPopupHeader(track = track) },
                    items = buildList {
                        add(
                            HibikiMenuItem("Play", Icons.Filled.PlayArrow) {
                                menuOpen = false
                                onPlay()
                            }
                        )
                        add(
                            HibikiMenuItem("Play next", Icons.Filled.PlaylistPlay) {
                                menuOpen = false
                                onPlayNext()
                            }
                        )
                        add(
                            HibikiMenuItem("Add to queue", Icons.Filled.PlaylistAdd) {
                                menuOpen = false
                                onAddToQueue()
                            }
                        )
                        add(
                            HibikiMenuItem(
                                if (like == OnlineLike.LIKED) "Unlike" else "Like",
                                if (like == OnlineLike.LIKED) Icons.Filled.Favorite
                                else Icons.Filled.FavoriteBorder
                            ) {
                                menuOpen = false
                                onLike()
                            }
                        )
                        add(
                            HibikiMenuItem(
                                if (like == OnlineLike.DISLIKED) "Remove dislike"
                                else "Dislike",
                                if (like == OnlineLike.DISLIKED) Icons.Filled.ThumbDown
                                else Icons.Filled.ThumbDownOffAlt
                            ) {
                                menuOpen = false
                                onDislike()
                            }
                        )
                        if (isDownloading) {
                            add(
                                HibikiMenuItem("Cancel download", Icons.Filled.Delete) {
                                    menuOpen = false
                                    onCancelDownload()
                                }
                            )
                        } else {
                            add(
                                HibikiMenuItem(
                                    if (isDownloaded) "Downloaded" else "Download",
                                    Icons.Filled.Download,
                                    enabled = !isDownloaded
                                ) {
                                    menuOpen = false
                                    chooseDownload = true
                                }
                            )
                        }
                        add(
                            HibikiMenuItem(
                                "Add to YouTube playlist",
                                Icons.Filled.PlaylistAdd
                            ) {
                                menuOpen = false
                                onAddToPlaylist()
                            }
                        )
                        if (onRemoveFromPlaylist != null) {
                            add(
                                HibikiMenuItem(
                                    "Remove from this playlist",
                                    Icons.Filled.Delete,
                                    destructive = true
                                ) {
                                    menuOpen = false
                                    onRemoveFromPlaylist()
                                }
                            )
                        }
                        if (onSubscribe != null) {
                            add(
                                HibikiMenuItem(
                                    if (isSubscribed) "Unsubscribe from artist"
                                    else "Subscribe to artist",
                                    if (isSubscribed) Icons.Filled.PersonRemove
                                    else Icons.Filled.PersonAdd
                                ) {
                                    menuOpen = false
                                    onSubscribe()
                                }
                            )
                        }
                    }
                )
            }
        }
        // Download progress + cancel: the download is visible
        // while it runs, not only after it finishes or fails.
        if (isDownloading) {
            val (done, total) = downloadProgress ?: (0L to -1L)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 64.dp, end = 4.dp, bottom = 4.dp)
            ) {
                if (total > 0L) {
                    LinearProgressIndicator(
                        progress = (done.toFloat() / total.toFloat()).coerceIn(0f, 1f),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${(done * 100L / total)}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.weight(1f))
                }
                TextButton(onClick = onCancelDownload) { Text("Cancel") }
            }
        }
    }
}

/**
 * Back-stack bridge (0.5.41): OnlineScreen owns its internal
 * sub-views (browse tile, open playlist, Your Library, search),
 * but the system Back press is handled in MainActivity. The
 * screen publishes a handler here that closes one level and
 * reports whether it consumed the press; MainActivity only calls
 * it while the Online tab is showing, and the handler is cleared
 * when the screen leaves the composition, so a stale handler can
 * never fire from another tab.
 */
class OnlineBackStack {
    var onBack: (() -> Boolean)? = null

    // Kept here (owned by MainActivity) so it survives Now Playing,
    // Settings and tab switches, which dispose OnlineScreen.
    val openBrowseTile = mutableStateOf<OnlineBrowseTile?>(null)
    val browseTileTracks = mutableStateOf<List<OnlineTrack>>(emptyList())
    val openYtPlaylist = mutableStateOf<OnlinePlaylist?>(null)
    val ytPlaylistTracks = mutableStateOf<List<OnlineTrack>>(emptyList())
    val showYourLibrary = mutableStateOf(false)
    var loadedTileId: String? = null
    var loadedPlaylistId: String? = null

    /** One scroll position per view. */
    val scroll = HashMap<String, androidx.compose.foundation.lazy.LazyListState>()
}

/**
 * Edits made in this app that YouTube may not return yet, so a
 * refetch right after an add / create / delete does not undo them.
 */
private object PlaylistEdits {
    val created = LinkedHashMap<String, OnlinePlaylist>()
    val deleted = HashSet<String>()
    private val added = HashMap<String, LinkedHashMap<String, OnlineTrack>>()
    private val removed = HashMap<String, HashSet<String>>()

    fun add(id: String, track: OnlineTrack) {
        removed[id]?.remove(track.videoId)
        added.getOrPut(id) { LinkedHashMap() }[track.videoId] = track.copy(setVideoId = null)
    }

    fun remove(id: String, videoId: String) {
        added[id]?.remove(videoId)
        removed.getOrPut(id) { HashSet() }.add(videoId)
    }

    fun playlists(fetched: List<OnlinePlaylist>): List<OnlinePlaylist> {
        fetched.forEach { created.remove(it.id) }
        return created.values.toList() + fetched.filterNot { it.id in deleted }
    }

    fun tracks(id: String, fetched: List<OnlineTrack>): List<OnlineTrack> {
        fetched.forEach { added[id]?.remove(it.videoId) }
        val gone = removed[id].orEmpty()
        return fetched.filterNot { it.videoId in gone } + added[id]?.values.orEmpty()
    }

    fun clear() {
        created.clear()
        deleted.clear()
        added.clear()
        removed.clear()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineScreen(
    onPlayTrack: (OnlineTrack, List<OnlineTrack>) -> Unit,
    onEnqueue: (OnlineTrack, Boolean) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenDeviceWindow: () -> Unit,
    backStack: OnlineBackStack,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Keyboard: tapping the keyboard's Search button (or a search
    // result) must hide the keyboard — 0.5.34 left it open over
    // the results. Hiding also clears focus so it does not pop
    // back up on the next recomposition.
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    fun hideKeyboard() {
        keyboardController?.hide()
        focusManager.clearFocus()
    }
    val auth by OnlineAuthStore.state.collectAsState()
    val likeStates by OnlineLikesStore.likes.collectAsState()
    val subscribedChannels by OnlineSubscriptionsStore.subscribed.collectAsState()
    val downloadProgress by DownloadsStore.progress.collectAsState()
    var isOnline by remember { mutableStateOf(OnlineConnectivity.isOnline(context)) }
    // Tab-return restore (bug 4 fix): the home shelves, diagnosis
    // and playlists live in OnlineHomeCache outside this
    // composition, because `when (tab)` destroys this screen on
    // every tab switch. Restoring them here means coming back to
    // Online shows the loaded feed instantly instead of
    // re-fetching it. The loader effect below only runs the
    // network call when the cache is empty / stale / for another
    // session, or when Retry bumps the nonce.
    var shelves by remember { mutableStateOf(OnlineHomeCache.shelves) }
    // Taste-based suggestions (0.5.77): seeded by Stats top
    // artists/songs, cached with the home feed.
    var tasteTracks by remember {
        mutableStateOf(OnlineHomeCache.tasteTracks)
    }
    var loading by remember { mutableStateOf(false) }
    // Full home diagnosis (problem + technical detail), not a bare
    // "couldn't load" string. Retry is a nonce: every tap bumps it
    // and the loader effect below re-runs for real — the old Retry
    // re-ran the same blind request and always got the same empty
    // parse, so it looked dead.
    var homeResult by remember { mutableStateOf(OnlineHomeCache.homeResult) }
    var homeNonce by remember { mutableStateOf(0) }
    // Guest / temporary session: signed-out browsing with a
    // visitorData bootstrapped from the first browse call. No
    // account, no sign-in; the visitor id is the only thing kept.
    var guestBrowsing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf(OnlineHomeCache.lastSearchQuery) }
    var searchResults by remember { mutableStateOf(OnlineHomeCache.lastSearchResults) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var searchNow by remember { mutableStateOf(0) }
    // Search tabs (0.5.62, §41): Songs / Albums / Artists, like
    // YouTube Music. Songs keeps the existing search flow;
    // Albums/Artists load tiles on first open per query.
    var searchTab by remember { mutableStateOf(0) }
    var albumResults by remember { mutableStateOf<List<OnlineBrowseTile>>(emptyList()) }
    var artistResults by remember { mutableStateOf<List<OnlineBrowseTile>>(emptyList()) }
    var tileSearching by remember { mutableStateOf(false) }
    var tileError by remember { mutableStateOf<String?>(null) }
    // Loaded key per tab, so switching back does not reload.
    var albumLoadedQuery by remember { mutableStateOf("") }
    var artistLoadedQuery by remember { mutableStateOf("") }
    var lastSubmittedQuery by remember { mutableStateOf("") }
    // Search suggestions while typing (0.5.74).
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var suggestionsVisible by remember { mutableStateOf(false) }
    var signInDismissed by remember { mutableStateOf(false) }
    // Profile (account) menu opened from the hero face — the
    // top-corner profile picture is the sign-in control (0.5.31).
    var showAccountMenu by remember { mutableStateOf(false) }
    var playlistDialogTrack by remember { mutableStateOf<OnlineTrack?>(null) }
    // A home card (playlist / album / artist / mix) opened from a shelf.
    var openBrowseTile by backStack.openBrowseTile
    var browseTileTracks by backStack.browseTileTracks
    var browseTileLoading by remember { mutableStateOf(false) }
    val downloadingIds = remember { mutableStateOf<Set<String>>(emptySet()) }
    val downloads by DownloadsStore.downloads.collectAsState()
    // The user's YouTube playlists (signed-in only), loaded when
    // sign-in appears and refreshed after create/delete.
    var userPlaylists by remember { mutableStateOf(OnlineHomeCache.userPlaylists) }
    var playlistsLoading by remember { mutableStateOf(false) }
    var openYtPlaylist by backStack.openYtPlaylist
    var ytPlaylistTracks by backStack.ytPlaylistTracks
    var ytPlaylistLoading by remember { mutableStateOf(false) }
    var confirmDeletePlaylist by remember { mutableStateOf<OnlinePlaylist?>(null) }
    val companion = rememberCurrentCompanion()

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    /**
     * Sign in (again), from a clean slate. A rejected / stale
     * session poisons every verification (YouTube keeps
     * answering logged_in=0 with those cookies), so signing in
     * again first clears the saved auth AND the WebView cookies
     * — otherwise the app keeps saying "rejected" even after a
     * fresh sign-in. The login screen's "Start fresh" does the
     * same thing from inside the WebView flow.
     */
    fun signInAgain() {
        OnlineAuthStore.clear(context)
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        OnlineHomeCache.invalidate()
        onOpenLogin()
    }

    fun loadHome() {
        // Bump the nonce; the loader effect below does the work.
        // One single path, so Retry can never be swallowed by a
        // stale composition the way a direct scope.launch could.
        homeNonce++
    }

    /** Sign out: clear the session and cookies, back to the guest home. */
    fun signOut() {
        PlaylistEdits.clear()
        OnlineAuthStore.clear(context)
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        OnlineHomeCache.invalidate()
        guestBrowsing = false
        signInDismissed = false
        shelves = emptyList()
        homeResult = null
        userPlaylists = emptyList()
        loadHome()
    }

    /**
     * Liked Music count (0.5.41): the FEmusic_liked_playlists
     * grid tile for Liked Music carries no track count in its
     * subtitle, so parseTwoRowPlaylist records 0 and "Your
     * playlists" showed "0 tracks" even though opening it lists
     * every liked song. Patch the LM entry with the real count
     * from the playlist itself (one browse, only while the
     * stored count is 0) and keep the cache in step, so a tab
     * return does not show 0 again. Other playlists are never
     * touched: their subtitle counts are real. Declared before
     * loadUserPlaylists, which calls it.
     */
    fun patchLikedMusicCount() {
        if (!auth.signedIn) return
        val liked = userPlaylists.firstOrNull { it.id == "LM" } ?: return
        if (liked.trackCount > 0) return
        val currentAuth = auth
        scope.launch {
            val tracks = InnertubeClient.getPlaylist("LM", currentAuth)
            if (tracks.isEmpty()) return@launch
            val updated = userPlaylists.map {
                if (it.id == "LM") it.copy(trackCount = tracks.size) else it
            }
            userPlaylists = updated
            val cached = OnlineHomeCache.homeResult
            if (cached != null && shelves.isNotEmpty()) {
                OnlineHomeCache.store(OnlineAuthStore.current(), cached, updated)
            }
        }
    }

    fun loadUserPlaylists() {
        if (!auth.signedIn) {
            userPlaylists = emptyList()
            return
        }
        if (OnlineHomeCache.isFresh(auth) && OnlineHomeCache.userPlaylists.isNotEmpty()) {
            userPlaylists = OnlineHomeCache.userPlaylists
            patchLikedMusicCount()
            return
        }
        scope.launch {
            playlistsLoading = true
            userPlaylists = PlaylistEdits.playlists(InnertubeClient.getUserPlaylists(auth))
            playlistsLoading = false
            patchLikedMusicCount()
            // Keep the cache's playlist copy in step with the
            // screen, so a tab return does not lose them.
            val cached = OnlineHomeCache.homeResult
            if (cached != null && shelves.isNotEmpty()) {
                OnlineHomeCache.store(OnlineAuthStore.current(), cached, userPlaylists)
            }
        }
    }

    // Your Library (0.5.33): the signed-in account's library
    // — Liked Music, playlists, subscribed artists — fetched
    // from the profile menu. Guest mode never loads it: the
    // section shows a sign-in prompt instead.
    var showYourLibrary by backStack.showYourLibrary
    var libraryResult by remember { mutableStateOf(OnlineLibraryCache.result) }
    var libraryLoading by remember { mutableStateOf(false) }

    fun loadYourLibrary(force: Boolean = false) {
        if (!auth.signedIn) {
            libraryResult = null
            return
        }
        if (!force && OnlineLibraryCache.isFresh(auth)) {
            libraryResult = OnlineLibraryCache.result
            return
        }
        scope.launch {
            libraryLoading = true
            val result = InnertubeClient.libraryDetailed(auth)
            libraryLoading = false
            val merged = result.copy(
                playlists = result.playlists.filter { it.id == "LM" } +
                    PlaylistEdits.playlists(result.playlists.filterNot { it.id == "LM" })
            )
            libraryResult = merged
            if (merged.signedIn) OnlineLibraryCache.store(auth, merged)
        }
    }

    // Opening Your Library loads it (cached when fresh).
    LaunchedEffect(showYourLibrary) {
        if (showYourLibrary) loadYourLibrary()
    }

    // Back stack (0.5.41): one level per press, innermost first —
    // browse tile, then open playlist, then Your Library, then the
    // search query. Returns false when the Online home itself is
    // showing, so MainActivity falls through to the tab rule.
    // Re-assigned every composition so it always sees the current
    // sub-view state; cleared when this screen leaves.
    val viewKey = openBrowseTile?.let { "tile:" + it.browseId + it.params }
        ?: openYtPlaylist?.let { "playlist:" + it.id }
        ?: if (showYourLibrary) "library" else "home:$query"
    val listState = backStack.scroll.getOrPut(viewKey) {
        androidx.compose.foundation.lazy.LazyListState()
    }
    backStack.onBack = {
        when {
            openBrowseTile != null -> { openBrowseTile = null; true }
            openYtPlaylist != null -> { openYtPlaylist = null; true }
            showYourLibrary -> { showYourLibrary = false; true }
            query.isNotBlank() -> { query = ""; true }
            // Scrolled down on the Online home: go to the top
            // before the app's exit rule applies.
            listState.firstVisibleItemIndex > 0 -> {
                scope.launch { listState.animateScrollToItem(0) }
                true
            }
            else -> false
        }
    }
    DisposableEffect(Unit) {
        onDispose { backStack.onBack = null }
    }

    // Re-evaluate online/offline when connectivity changes, not
    // only once on first composition (MainActivity does the same
    // for the landing tab; this screen only needs its own card).
    DisposableEffect(Unit) {
        val unregister = OnlineConnectivity.observe(context) { online ->
            scope.launch { isOnline = online }
        }
        onDispose { unregister() }
    }

    LaunchedEffect(shelves.isNotEmpty(), isOnline, auth.signedIn) {
        if (shelves.isEmpty() || !isOnline) return@LaunchedEffect
        if (OnlineHomeCache.tasteTracks.isNotEmpty()) {
            tasteTracks = OnlineHomeCache.tasteTracks
            return@LaunchedEffect
        }
        StatsStore.init(context)
        val snapshot = StatsStore.snapshot()
        if (snapshot.topArtists.isEmpty() &&
            snapshot.topSongs.isEmpty()
        ) {
            return@LaunchedEffect
        }
        val found = try {
            InnertubeClient.tasteSuggestions(
                auth,
                snapshot.topArtists.map { it.artist },
                snapshot.topSongs.map { it.title to it.artist }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        if (found.isNotEmpty()) {
            OnlineHomeCache.tasteTracks = found
            tasteTracks = found
        }
    }
    // Home loader: runs on first composition, on every Retry tap,
    // and when connectivity returns. A failed load keeps the old
    // shelves on screen instead of blanking them.
    //
    // TAB-RETURN SHORT-CIRCUIT (bug 4): when this screen is
    // re-composed after a tab switch, homeNonce is back at 0 and
    // the cache holds the feed loaded for this exact session —
    // restore it and skip the network call entirely. Retry bumps
    // the nonce, so it always forces a fresh load.
    LaunchedEffect(homeNonce, isOnline) {
        if (!isOnline) return@LaunchedEffect
        if (homeNonce == 0 && OnlineHomeCache.isFresh(auth)) {
            shelves = OnlineHomeCache.shelves
            homeResult = OnlineHomeCache.homeResult
            userPlaylists = OnlineHomeCache.userPlaylists
            return@LaunchedEffect
        }
        loading = true
        val result = InnertubeClient.homeDetailed(auth)
        if (result.visitorData.isNotBlank()) {
            // Bootstrap / refresh the guest session from the
            // response — this is the temporary session: a fresh
            // visitor id, no account attached.
            OnlineAuthStore.updateVisitorData(context, result.visitorData)
        }
        // SINGLE TRUTH FOR SIGN-IN (bug 1): the server's answer
        // decides whether the captured session is real. A
        // logged_in=1 verifies it; a logged_in=0 rejects it and
        // the hero stops claiming "signed in" (see
        // OnlineAuthStore.markSessionRejected). The login screen
        // alone never verifies anything.
        if (auth.signedIn && result.loggedIn == true) {
            OnlineAuthStore.markVerified(context)
        } else if (auth.signedIn && result.loggedIn == false) {
            OnlineAuthStore.markSessionRejected(context)
        }
        if (result.shelves.isNotEmpty()) {
            shelves = result.shelves
            // Store under the post-verification session, so the
            // cache key matches the auth state the hero now shows
            // (verified / rejected) and a tab return does not
            // reload once just because verification flipped.
            OnlineHomeCache.store(OnlineAuthStore.current(), result, userPlaylists)
        }
        homeResult = result
        loading = false
    }

    LaunchedEffect(auth.signedIn) {
        // Only reload when a home has already loaded once: on
        // first composition the loader effect above already runs,
        // and reloading here would double the first home load.
        if (homeResult == null || !isOnline) {
            if (auth.signedIn) loadUserPlaylists()
            return@LaunchedEffect
        }
        if (auth.signedIn) {
            loadUserPlaylists()
            // A fresh sign-in changes what home returns: reload
            // with the signed-in session instead of the guest
            // feed — UNLESS the sign-in verification in
            // MainActivity already loaded this session's home
            // into the cache (then just show it, no second load).
            if (!OnlineHomeCache.isFresh(auth)) loadHome()
            else {
                shelves = OnlineHomeCache.shelves
                homeResult = OnlineHomeCache.homeResult
            }
        } else {
            // Signed out (or the session was cleared from the
            // expired-sign-in banner): fall back to the guest feed.
            loadHome()
        }
    }

    LaunchedEffect(auth.sessionVerified) {
        // 0.5.35 (bug 6): signedIn was already true when the
        // login screen saved the session, so the signedIn effect
        // above never re-runs when YouTube confirms the session.
        // Without this, "Your playlists" on the home feed and
        // Your Library keep showing the guest feed after a
        // successful sign-in, even though the hero says
        // "signed in". Reload both the moment verification
        // flips true; the library load is forced so a stale
        // guest (empty) cache does not hide the account's
        // playlists. Runs once per flip, not per composition.
        if (auth.sessionVerified) {
            loadUserPlaylists()
            loadYourLibrary(force = true)
        }
    }

    LaunchedEffect(openBrowseTile) {
        val tile = openBrowseTile ?: return@LaunchedEffect
        val key = tile.browseId + tile.params
        if (backStack.loadedTileId != key || browseTileTracks.isEmpty()) {
            browseTileTracks = emptyList()
            browseTileLoading = true
            browseTileTracks = InnertubeClient.browseTracks(tile.browseId, tile.params, auth)
            backStack.loadedTileId = key
            browseTileLoading = false
        }
    }

    var likedAlbums by remember { mutableStateOf(emptyList<OnlinePlaylist>()) }
    LaunchedEffect(auth) {
        likedAlbums = try {
            InnertubeClient.getLikedAlbums(auth)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    var refreshing by remember { mutableStateOf(false) }

    // Push a playlist list to every place that shows it.
    fun showPlaylists(list: List<OnlinePlaylist>) {
        userPlaylists = list
        val cached = OnlineHomeCache.homeResult
        if (cached != null && shelves.isNotEmpty()) {
            OnlineHomeCache.store(OnlineAuthStore.current(), cached, list)
        }
        OnlineLibraryCache.invalidate()
        libraryResult = libraryResult?.let { library ->
            val liked = library.playlists.filter { it.id == "LM" }
            library.copy(playlists = liked + list.filterNot { it.id == "LM" })
        }
    }

    suspend fun syncPlaylists() {
        val fetched = InnertubeClient.getUserPlaylists(auth)
        // Empty means the request failed: keep what is on screen.
        if (fetched.isNotEmpty()) showPlaylists(PlaylistEdits.playlists(fetched))
    }

    suspend fun syncTracks(id: String) {
        val fetched = InnertubeClient.getPlaylist(id, auth)
        if (backStack.loadedPlaylistId != id) return
        if (fetched.isNotEmpty() || ytPlaylistTracks.size <= 1) {
            ytPlaylistTracks = PlaylistEdits.tracks(id, fetched)
        }
    }

    fun refreshAll() {
        if (refreshing || !isOnline) return
        scope.launch {
            refreshing = true
            try {
                val open = openYtPlaylist
                if (open != null) syncTracks(open.id)
                if (auth.signedIn) {
                    syncPlaylists()
                    likedAlbums = InnertubeClient.getLikedAlbums(auth)
                    if (showYourLibrary) loadYourLibrary(force = true)
                }
                if (open == null && !showYourLibrary && openBrowseTile == null) loadHome()
            } finally {
                refreshing = false
            }
        }
    }

    // Show a successful add at once, then confirm with YouTube.
    fun onAddedToPlaylist(id: String, track: OnlineTrack) {
        PlaylistEdits.add(id, track)
        showPlaylists(userPlaylists.map {
            if (it.id == id && it.id != "LM") it.copy(trackCount = it.trackCount + 1) else it
        })
        if (backStack.loadedPlaylistId == id &&
            ytPlaylistTracks.none { it.videoId == track.videoId }
        ) {
            ytPlaylistTracks = ytPlaylistTracks + track.copy(setVideoId = null)
        }
        scope.launch {
            kotlinx.coroutines.delay(2500)
            syncTracks(id)
        }
    }

    LaunchedEffect(openYtPlaylist) {
        val playlist = openYtPlaylist ?: return@LaunchedEffect
        // Coming back from the player: keep the loaded list, so
        // the scroll position stays where it was.
        if (backStack.loadedPlaylistId != playlist.id || ytPlaylistTracks.isEmpty()) {
            ytPlaylistTracks = emptyList()
            ytPlaylistLoading = true
            ytPlaylistTracks = PlaylistEdits.tracks(playlist.id, InnertubeClient.getPlaylist(playlist.id, auth))
            backStack.loadedPlaylistId = playlist.id
            ytPlaylistLoading = false
        }
        // Liked Music count (0.5.41): the stored count is 0 (see
        // patchLikedMusicCount), but the tracks just loaded are
        // real — patch the cached entry so "Your playlists" shows
        // the real count after the first open, with no extra call.
        // openYtPlaylist itself is NOT replaced here: assigning
        // it would re-key this effect and reload the playlist.
        val loaded = ytPlaylistTracks
        if (loaded.isNotEmpty() && loaded.size != playlist.trackCount) {
            val updated = userPlaylists.map {
                if (it.id == playlist.id) it.copy(trackCount = loaded.size) else it
            }
            if (updated != userPlaylists) {
                userPlaylists = updated
                val cached = OnlineHomeCache.homeResult
                if (cached != null && shelves.isNotEmpty()) {
                    OnlineHomeCache.store(OnlineAuthStore.current(), cached, updated)
                }
            }
        }
    }

    // Suggestions while typing (0.5.74): 250 ms debounce,
    // cancelled by the next keystroke, never shown offline
    // or after a submit/tap.
    LaunchedEffect(query, suggestionsVisible) {
        if (!suggestionsVisible || query.isBlank() || !isOnline) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(250)
        val found = try {
            InnertubeClient.searchSuggestions(query.trim(), auth)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        // Drop the exact typed text; it adds nothing.
        suggestions = found.filter {
            !it.equals(query.trim(), ignoreCase = true)
        }
    }

    // Search with a 300 ms typing debounce (same as Metrolist).
    // Submitting from the keyboard runs it immediately. Search
    // never runs offline (the old code did, then showed "No
    // results" for a request that never happened).
    LaunchedEffect(query, searchNow) {
        if (query.isBlank()) {
            searchResults = emptyList()
            searchError = null
            searching = false
            return@LaunchedEffect
        }
        // Tab-return restore: the last search for this exact
        // query is cached — coming back to Online shows it
        // without re-running the search.
        if (query.trim() == OnlineHomeCache.lastSearchQuery &&
            OnlineHomeCache.lastSearchResults.isNotEmpty()
        ) {
            searchResults = OnlineHomeCache.lastSearchResults
            searchError = null
            searching = false
            return@LaunchedEffect
        }
        if (query.trim() != lastSubmittedQuery) delay(300)
        if (!isOnline) {
            searchError = "You're offline — search needs internet."
            searching = false
            return@LaunchedEffect
        }
        searching = true
        searchError = null
        val result = InnertubeClient.searchDetailed(query.trim(), auth)
        if (result.visitorData.isNotBlank()) {
            OnlineAuthStore.updateVisitorData(context, result.visitorData)
        }
        searchResults = result.tracks
        OnlineHomeCache.storeSearch(query.trim(), result.tracks)
        if (result.problem != HomeProblem.NONE) searchError = result.detail
        searching = false
    }

    // Albums / Artists tab loads (0.5.62, §41): only when that
    // tab is open, once per query per tab.
    LaunchedEffect(searchTab, query, searchNow) {
        if (searchTab == 0 || query.isBlank()) return@LaunchedEffect
        val q = query.trim()
        val loaded = if (searchTab == 1) albumLoadedQuery else artistLoadedQuery
        if (q == loaded) return@LaunchedEffect
        // Never show the previous query's tiles under a new query.
        if (searchTab == 1) albumResults = emptyList() else artistResults = emptyList()
        tileError = null
        if (!isOnline) {
            tileError = "You're offline \u2014 search needs internet."
            tileSearching = false
            return@LaunchedEffect
        }
        tileSearching = true
        if (q != lastSubmittedQuery) delay(300)
        val filter = if (searchTab == 1) {
            InnertubeClient.SearchFilter.ALBUMS
        } else {
            InnertubeClient.SearchFilter.ARTISTS
        }
        try {
            val tiles = InnertubeClient.searchTiles(q, filter, auth)
            if (searchTab == 1) {
                albumResults = tiles
                albumLoadedQuery = q
            } else {
                artistResults = tiles
                artistLoadedQuery = q
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            tileError = "Search failed. Check your connection and try again."
        } finally {
            tileSearching = false
        }
    }

    fun onLike(track: OnlineTrack) {
        if (!auth.hasSapCookie) {
            toast("Sign in to like tracks")
            return
        }
        scope.launch {
            val current = OnlineLikesStore.likeOf(track.videoId)
            val next = if (current == OnlineLike.LIKED) OnlineLike.NONE else OnlineLike.LIKED
            val ok = InnertubeClient.setLike(track.videoId, next, auth)
            if (ok) {
                OnlineLikesStore.set(context, track.videoId, next)
                OnlineTrackRegistry.register(context, track)
            } else toast("Like failed — check your sign-in")
        }
    }

    fun onDislike(track: OnlineTrack) {
        if (!auth.hasSapCookie) {
            toast("Sign in to dislike tracks")
            return
        }
        scope.launch {
            val current = OnlineLikesStore.likeOf(track.videoId)
            val next = if (current == OnlineLike.DISLIKED) OnlineLike.NONE else OnlineLike.DISLIKED
            val ok = InnertubeClient.setLike(track.videoId, next, auth)
            if (ok) {
                OnlineLikesStore.set(context, track.videoId, next)
                OnlineTrackRegistry.register(context, track)
            } else toast("Dislike failed — check your sign-in")
        }
    }

    fun onDownload(track: OnlineTrack) {
        if (DownloadsStore.isDownloaded(track.videoId)) {
            toast("Already downloaded")
            return
        }
        scope.launch {
            downloadingIds.value = downloadingIds.value + track.videoId
            try {
                // 0.5.38: no sts fetch on the download path
                // either — VISIONOS / ANDROID do not need it, and
                // the cached-or-fallback value is enough for the
                // last-resort WEB_REMIX attempt. The fresh sts is
                // refreshed in the background for next time.
                scope.launch { OnlineStsStore.signatureTimestamp(context) }
                val result = InnertubeClient.streamUrlDetailed(
                    track.videoId, auth, OnlineStsStore.currentOrFallback()
                )
                val stream = result.stream
                if (stream == null) {
                    toast(result.detail)
                    return@launch
                }
                DownloadsStore.download(context, track, stream)
                toast("Downloaded: ${track.title}")
            } catch (e: DownloadsStore.DownloadCancelledException) {
                toast("Download cancelled")
            } catch (e: DownloadsStore.DownloadFailedException) {
                toast("Download failed: ${e.message}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Download failed: ${e.message ?: "unknown error"}")
            } finally {
                downloadingIds.value = downloadingIds.value - track.videoId
            }
        }
    }

    fun onCancelDownload(track: OnlineTrack) {
        DownloadsStore.cancel(track.videoId)
        downloadingIds.value = downloadingIds.value - track.videoId
    }

    // Whole-playlist download (0.5.35): one tap downloads every
    // track in the open YouTube playlist. Already-downloaded
    // tracks are skipped, each failure is counted (not fatal —
    // the rest keep downloading), progress is shown as
    // "Downloaded x/y", and Cancel stops the in-flight track
    // too, not just the queue. Uses the same stream resolution
    // as a single download, so a ciphered-only track fails the
    // same way instead of hanging the whole playlist.
    var playlistDownloading by remember { mutableStateOf(false) }
    var playlistDownloadStatus by remember { mutableStateOf("") }
    var playlistDownloadCancel by remember { mutableStateOf(false) }
    // The track currently downloading inside a whole-playlist
    // run, so Cancel can stop it mid-download (not just after
    // it finishes) via DownloadsStore.cancel.
    var playlistCurrentVideoId by remember { mutableStateOf<String?>(null) }

    fun downloadWholePlaylist(playlist: OnlinePlaylist, tracks: List<OnlineTrack>) {
        if (playlistDownloading || tracks.isEmpty()) return
        playlistDownloading = true
        playlistDownloadCancel = false
        // 0.5.38: refresh the sts in the background for the
        // WEB_REMIX fallback; the resolve itself uses the
        // cached-or-fallback value and never waits for it.
        scope.launch { OnlineStsStore.signatureTimestamp(context) }
        scope.launch {
            var done = 0
            var skipped = 0
            var failed = 0
            var cancelled = 0
            try {
                for (track in tracks) {
                    if (playlistDownloadCancel) break
                    if (DownloadsStore.isDownloaded(track.videoId)) {
                        skipped++
                        continue
                    }
                    playlistDownloadStatus =
                        "Downloading ${done + skipped + failed + 1} of ${tracks.size}…"
                    downloadingIds.value = downloadingIds.value + track.videoId
                    playlistCurrentVideoId = track.videoId
                    try {
                        val result = InnertubeClient.streamUrlDetailed(
                            track.videoId, auth,
                            OnlineStsStore.currentOrFallback()
                        )
                        val stream = result.stream
                        if (stream == null) {
                            failed++
                        } else {
                            DownloadsStore.download(context, track, stream)
                            done++
                        }
                    } catch (e: DownloadsStore.DownloadCancelledException) {
                        // A user-cancelled download is cancelled,
                        // not failed — counting it as failed made
                        // the summary read "0 downloaded, 1 failed
                        // (cancelled)".
                        cancelled++
                    } catch (e: DownloadsStore.DownloadFailedException) {
                        failed++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failed++
                    } finally {
                        playlistCurrentVideoId = null
                        downloadingIds.value = downloadingIds.value - track.videoId
                    }
                }
            } finally {
                playlistDownloading = false
                playlistDownloadStatus = ""
            }
            val summary = StringBuilder("Playlist download: $done downloaded")
            if (skipped > 0) summary.append(", $skipped already downloaded")
            if (failed > 0) summary.append(", $failed failed")
            if (cancelled > 0) summary.append(", $cancelled cancelled")
            toast(summary.toString())
        }
    }

    fun onSubscribe(track: OnlineTrack) {
        val channelId = track.channelId ?: return
        if (!auth.hasSapCookie) {
            toast("Sign in to subscribe")
            return
        }
        scope.launch {
            val currently = OnlineSubscriptionsStore.isSubscribed(channelId)
            val ok = InnertubeClient.subscribe(channelId, !currently, auth)
            if (ok) {
                OnlineSubscriptionsStore.set(context, channelId, !currently)
                toast(if (!currently) "Subscribed" else "Unsubscribed")
            } else toast("Subscribe failed — check your sign-in")
        }
    }

    fun onRemoveFromPlaylist(playlist: OnlinePlaylist, track: OnlineTrack) {
        scope.launch {
            val ok = InnertubeClient.removeFromPlaylist(
                playlist.id, track.videoId, track.setVideoId, auth
            )
            if (ok) {
                PlaylistEdits.remove(playlist.id, track.videoId)
                ytPlaylistTracks = ytPlaylistTracks.filter { it.videoId != track.videoId }
                toast("Removed from ${playlist.title}")
            } else toast("Remove failed — check your sign-in")
        }
    }

    fun rowParams(track: OnlineTrack, contextList: List<OnlineTrack>): @Composable () -> Unit = {
        OnlineTrackRow(
            track = track,
            like = likeStates[track.videoId] ?: OnlineLike.NONE,
            isSubscribed = track.channelId?.let {
                it in subscribedChannels
            } ?: false,
            isDownloaded = downloads.any { it.videoId == track.videoId },
            isDownloading = track.videoId in downloadingIds.value ||
                track.videoId in downloadProgress,
            downloadProgress = downloadProgress[track.videoId],
            onPlay = { hideKeyboard(); onPlayTrack(track, contextList) },
            onPlayNext = { onEnqueue(track, true) },
            onAddToQueue = { onEnqueue(track, false) },
            onLike = { onLike(track) },
            onDislike = { onDislike(track) },
            onDownload = { onDownload(track) },
            onCancelDownload = { onCancelDownload(track) },
            onSubscribe = if (track.channelId != null) {
                { onSubscribe(track) }
            } else null,
            onAddToPlaylist = { playlistDialogTrack = track }
        )
    }

    // Add-to-playlist picker: a real list of the user's YouTube
    // playlists (plus create-new), replacing the manual playlist-ID
    // typing dialog. No ID ever has to be typed.
    if (playlistDialogTrack != null) {
        val track = playlistDialogTrack!!
        val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
        LaunchedEffect(track) {
            if (auth.signedIn && userPlaylists.isEmpty() && !playlistsLoading) {
                loadUserPlaylists()
            }
        }
        PlaylistPickerDialog(
            videoId = track.videoId,
            songTitle = track.title,
            playlists = userPlaylists,
            loading = playlistsLoading,
            onDismiss = { playlistDialogTrack = null },
            onConfirm = { ids, title ->
                playlistDialogTrack = null
                if (title.isNotEmpty()) {
                    scope.launch {
                        val created = InnertubeClient.createPlaylist(title, auth)
                        if (created == null) {
                            toast("Could not create the playlist")
                            return@launch
                        }
                        val ok = InnertubeClient.addToPlaylist(created, track.videoId, auth)
                        toast(if (ok) "Added to $title" else "Add failed")
                        val playlist = OnlinePlaylist(created, title, 0, track.thumbnailUrl)
                        PlaylistEdits.created[created] = playlist
                        showPlaylists(listOf(playlist) + userPlaylists.filterNot { it.id == created })
                        if (ok) onAddedToPlaylist(created, track)
                    }
                }
                ids.forEach { id ->
                    scope.launch {
                        val ok = addSongTo(appContext, id, track.videoId)
                        toast(if (ok) "Added to playlist" else "Add failed")
                        if (ok) onAddedToPlaylist(id, track)
                    }
                }
            }
        )
    }

    // Delete-playlist confirmation.
    if (confirmDeletePlaylist != null) {
        val playlist = confirmDeletePlaylist!!
        AlertDialog(
            onDismissRequest = { confirmDeletePlaylist = null },
            title = { Text("Delete playlist?") },
            text = {
                Text(
                    text = "\"${playlist.title}\" will be deleted from " +
                        "your YouTube Music library. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeletePlaylist = null
                    openYtPlaylist = null
                    scope.launch {
                        val ok = InnertubeClient.deletePlaylist(playlist.id, auth)
                        toast(if (ok) "Playlist deleted" else "Delete failed")
                        if (ok) {
                            PlaylistEdits.deleted.add(playlist.id)
                            PlaylistEdits.created.remove(playlist.id)
                            showPlaylists(userPlaylists.filterNot { it.id == playlist.id })
                        }
                    }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePlaylist = null }) { Text("Cancel") }
            }
        )
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { refreshAll() },
        modifier = modifier.fillMaxSize()
    ) {
    // Read here: the LazyColumn builder itself is not @Composable.
    val blazifyLayout =
        LocalDesignIdentity.current == DesignIdentity.BLAZIFY
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item(key = "hero") {
            // Blazify home header (0.5.87): a colourful
            // greeting card in the accent container colour -
            // time-of-day greeting, a "For you" chip and the
            // account avatar as the sign-in control, like the
            // reference home. Waifu / Main keep the glass hero
            // card below exactly as before.
            val blazifyHome =
                LocalDesignIdentity.current == DesignIdentity.BLAZIFY
            // Main-layout hero (0.5.88; Waifu Theme since
            // 0.5.90): slim card so Quick picks and songs
            // show on the first screen. glassCardColor keeps
            // it see-through over the pose background in
            // Waifu Theme; the companion face stays.
            val mainHome = usesMainLayout()
            Card(
                shape = if (blazifyHome) {
                    RoundedCornerShape(24.dp)
                } else {
                    RoundedCornerShape(20.dp)
                },
                colors = CardDefaults.cardColors(
                    containerColor = if (blazifyHome) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        glassCardColor(
                            MaterialTheme.colorScheme
                                .surfaceContainer
                        )
                    },
                    contentColor = if (blazifyHome) {
                        MaterialTheme.colorScheme
                            .onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                ),
                elevation = CardDefaults.cardElevation(
                    defaultElevation = 0.dp
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (mainHome) 4.dp else 6.dp)
                    .liquidGlass(
                        RoundedCornerShape(
                            if (blazifyHome) 24.dp else 22.dp
                        )
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(
                        horizontal = if (blazifyHome) 16.dp else 14.dp,
                        vertical = when {
                            blazifyHome -> 16.dp
                            mainHome -> 10.dp
                            else -> 14.dp
                        }
                    )
                ) {
                    // The top-corner profile picture IS the
                    // sign-in control (0.5.31): tapping the
                    // companion face opens the sign-in options,
                    // with "Google Sign in" below. The small
                    // account badge marks it as tappable; the
                    // face itself stays the waifu-theme art.
                    Box(
                        modifier = Modifier
                            .clickable { showAccountMenu = true }
                    ) {
                        // Signed in: the Google account photo.
                        val photo by androidx.compose.runtime.produceState("", auth) {
                            value = if (auth.signedIn) {
                                try {
                                    InnertubeClient.getAccountInfo(auth)?.thumbnailUrl.orEmpty()
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    ""
                                }
                            } else ""
                        }
                        if (photo.isNotBlank()) {
                            OnlineThumbnail(
                                photo,
                                Modifier.size(if (mainHome) 44.dp else 56.dp).clip(CircleShape)
                            )
                        } else {
                        CompanionFace(
                            character = companion,
                            size = if (mainHome) 44.dp else 56.dp,
                            animated = true
                        )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.AccountCircle,
                                contentDescription = "Account",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        // Same themed popup as the song menu
                        // (HibikiPopupMenu) — the plain black
                        // DropdownMenu did not match the waifu theme.
                        HibikiPopupMenu(
                            expanded = showAccountMenu,
                            onDismiss = { showAccountMenu = false },
                            header = {
                                Text(
                                    text = when {
                                        auth.sessionRejected ->
                                            "Sign-in rejected — try again"
                                        auth.sessionVerified ->
                                            "Signed in to YouTube Music"
                                        auth.signedIn ->
                                            "Sign-in not yet confirmed by YouTube"
                                        else -> "Not signed in"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    // Wraps inside the popup's padded
                                    // header box (0.5.39): a long status
                                    // line must never be cut off.
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            items = buildList {
                                if (auth.sessionVerified || auth.signedIn) {
                                    add(
                                        HibikiMenuItem(
                                            "Your Library",
                                            Icons.Filled.PlaylistPlay
                                        ) {
                                            showAccountMenu = false
                                            showYourLibrary = true
                                        }
                                    )
                                }
                                if (auth.sessionVerified) {
                                    add(
                                        HibikiMenuItem(
                                            "Switch account",
                                            Icons.Filled.PersonAdd
                                        ) {
                                            showAccountMenu = false
                                            signInAgain()
                                        }
                                    )
                                    add(
                                        HibikiMenuItem(
                                            "Sign out",
                                            Icons.Filled.Logout
                                        ) {
                                            showAccountMenu = false
                                            signOut()
                                        }
                                    )
                                } else {
                                    add(
                                        HibikiMenuItem(
                                            "Google Sign in",
                                            Icons.Filled.Login
                                        ) {
                                            showAccountMenu = false
                                            signInAgain()
                                        }
                                    )
                                    add(
                                        HibikiMenuItem(
                                            "Browse as guest",
                                            Icons.Filled.MusicNote
                                        ) {
                                            showAccountMenu = false
                                            guestBrowsing = true
                                            signInDismissed = true
                                            loadHome()
                                        }
                                    )
                                }
                            }
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (blazifyHome) {
                                val hour = java.util.Calendar
                                    .getInstance()
                                    .get(
                                        java.util.Calendar
                                            .HOUR_OF_DAY
                                    )
                                val greeting = when (hour) {
                                    in 5..11 -> "Good morning"
                                    in 12..16 -> "Good afternoon"
                                    in 17..21 -> "Good evening"
                                    else -> "Good night"
                                }
                                "$greeting\nMusic Lover"
                            } else {
                                "Online"
                            },
                            style = when {
                                blazifyHome -> MaterialTheme
                                    .typography.headlineSmall
                                mainHome -> MaterialTheme
                                    .typography.titleMedium
                                else -> MaterialTheme
                                    .typography.titleLarge
                            },
                            fontWeight = FontWeight.Bold,
                            color = if (blazifyHome) {
                                MaterialTheme.colorScheme
                                    .onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (blazifyHome) {
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        MaterialTheme.colorScheme
                                            .surface.copy(alpha = 0.35f)
                                    )
                                    .padding(
                                        horizontal = 12.dp,
                                        vertical = 5.dp
                                    )
                            ) {
                                Text(
                                    text = "For you",
                                    style = MaterialTheme.typography
                                        .labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme
                                        .onPrimaryContainer,
                                    maxLines = 1
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        Text(
                            // ONE truth (bug 1): "signed in" shows
                            // only when YouTube itself answered
                            // logged_in=1 with this session. A
                            // rejected session says so here instead
                            // of claiming signed-in while the banner
                            // below says guest.
                            text = if (auth.sessionRejected) "YouTube Music — sign-in rejected, sign in again"
                            else if (auth.sessionVerified) "YouTube Music — signed in" +
                                auth.accountName.takeIf { it.isNotBlank() }
                                    ?.let { " as $it" }.orEmpty() +
                                auth.accountEmail.takeIf { it.isNotBlank() && auth.accountName.isBlank() }
                                    ?.let { " ($it)" }.orEmpty()
                            else if (auth.signedIn) "YouTube Music — sign-in not yet confirmed by YouTube"
                            else if (guestBrowsing) "YouTube Music — guest browsing (temporary session)"
                            else "YouTube Music — browse, sign in for likes & playlists",
                            style = if (blazifyHome || mainHome) {
                                MaterialTheme.typography.bodySmall
                            } else {
                                MaterialTheme.typography.bodyMedium
                            },
                            maxLines = if (mainHome) 2 else Int.MAX_VALUE,
                            overflow = TextOverflow.Ellipsis,
                            color = if (blazifyHome) {
                                MaterialTheme.colorScheme
                                    .onPrimaryContainer
                                    .copy(alpha = 0.85f)
                            } else {
                                MaterialTheme.colorScheme
                                    .onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
        if (!showYourLibrary && openBrowseTile == null && openYtPlaylist == null) {
            item(key = "library-chips") {
                run {
                    // Shortcut chips: Blazify (0.5.87) outline
                    // pills; Main layout (0.5.88, Waifu Theme
                    // since 0.5.90) the same Metrolist-style
                    // chip row, filled tonal in the identity
                    // colours (see-through in Waifu Theme).
                    // Same three actions in every identity.
                    // horizontally scrolling row of outline
                    // pills under the greeting card, like the
                    // mood chips of the reference home. Same
                    // three actions as the other identities.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(
                                rememberScrollState()
                            )
                            .padding(vertical = 6.dp),
                        horizontalArrangement =
                            Arrangement.spacedBy(8.dp)
                    ) {
                        val chipColors = ButtonDefaults
                            .filledTonalButtonColors(
                                containerColor = if (
                                    usesMainLayout()
                                ) {
                                    // Waifu: light see-through
                                    // companion tint over the
                                    // pose background. Main:
                                    // solid sakura container,
                                    // exactly as before (glass
                                    // would also thin it under
                                    // Liquid Glass there).
                                    if (LocalWaifuTheme.current) {
                                        glassCardColor(
                                            MaterialTheme
                                                .colorScheme
                                                .primaryContainer
                                        )
                                    } else {
                                        MaterialTheme.colorScheme
                                            .primaryContainer
                                    }
                                } else {
                                    MaterialTheme.colorScheme
                                        .surfaceContainer
                                },
                                contentColor = if (
                                    usesMainLayout()
                                ) {
                                    MaterialTheme.colorScheme
                                        .onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme
                                        .onSurface
                                }
                            )
                        val chipBorder = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme
                                .outlineVariant
                        )
                        FilledTonalButton(
                            onClick = { showYourLibrary = true },
                            colors = chipColors,
                            border = chipBorder,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                "Your Library",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        FilledTonalButton(
                            onClick = onOpenDownloads,
                            colors = chipColors,
                            border = chipBorder,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                "Downloads",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        FilledTonalButton(
                            onClick = { refreshAll() },
                            enabled = !refreshing,
                            colors = chipColors,
                            border = chipBorder,
                            shape = RoundedCornerShape(50)
                        ) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Refresh",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
        // YOUR LIBRARY (0.5.33) — the signed-in account's
        // library, opened from the top-corner profile menu:
        // Liked Music, the user's playlists, subscribed
        // artists, each tappable. Guest mode shows a sign-in
        // prompt here instead of a library, never an empty
        // list pretending to be one.
        if (showYourLibrary) {
            item(key = "yourlibrary-head") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                ) {
                    IconButton(onClick = { showYourLibrary = false }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Your Library",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { refreshAll() }, enabled = !refreshing) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                    }
                }
            }
            if (!auth.signedIn) {
                item(key = "yourlibrary-guest") {
                    Column(modifier = Modifier.padding(vertical = 12.dp)) {
                        Text(
                            text = "Sign in to see your YouTube Music library — " +
                                "Liked Music, your playlists and artists.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { signInAgain() }) { Text("Google Sign in") }
                    }
                }
            } else if (libraryLoading) {
                item(key = "yourlibrary-loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center
                    ) { CircularProgressIndicator() }
                }
            } else {
                val library = libraryResult
                if (library?.playlists?.none { it.id == "LM" } != false) {
                    item(key = "yourlibrary-liked") {
                        TextButton(onClick = {
                            openYtPlaylist = OnlinePlaylist(
                                id = "LM", title = "Liked Music",
                                trackCount = 0, thumbnailUrl = null
                            )
                        }) { Text("Liked Music") }
                    }
                }
                val extras = dedupePlaylists(likedAlbums)
                for (entry in extras) {
                    item(key = "yourlibrary-extra-${entry.id}") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openYtPlaylist = entry }
                                .padding(vertical = 8.dp)
                        ) {
                            OnlineThumbnail(
                                entry.thumbnailUrl,
                                Modifier.size(56.dp),
                                cornerRadius = 14.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (library != null) {
                    if (library.playlists.isNotEmpty()) {
                        item(key = "yourlibrary-playlists-title") {
                            Text(
                                text = "Playlists",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }
                    }
                    // Collage art for Liked Music (0.5.79).
                    val libraryCollage = (
                        library.playlists.filterNot { isLikedMusic(it.id, it.title) }.mapNotNull { it.thumbnailUrl } +
                            extras.mapNotNull { it.thumbnailUrl }
                        ).distinct()
                    for (playlist in dedupePlaylists(library.playlists)) {
                        item(key = "yourlibrary-playlist-${playlist.id}") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openYtPlaylist = playlist }
                                    .padding(vertical = 8.dp)
                            ) {
                                if (isLikedMusic(playlist.id, playlist.title)) {
                                    ArtworkCollage(
                                        libraryCollage,
                                        Modifier.size(56.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                    )
                                } else {
                                    OnlineThumbnail(
                                        playlist.thumbnailUrl,
                                        Modifier.size(56.dp),
                                        cornerRadius = 14.dp
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (playlist.trackCount > 0) {
                                            "${playlist.trackCount} tracks"
                                        } else "Playlist",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    if (library.artists.isNotEmpty()) {
                        item(key = "yourlibrary-artists-title") {
                            Text(
                                text = "Artists",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }
                    }
                    for (artist in dedupeByIdThenTitle(library.artists, { it.browseId }, { it.name })) {
                        item(key = "yourlibrary-artist-${artist.browseId}") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        openBrowseTile = OnlineBrowseTile(
                                            browseId = artist.browseId,
                                            params = null,
                                            title = artist.name,
                                            subtitle = artist.subscriberCount,
                                            thumbnailUrl = artist.thumbnailUrl,
                                            kind = BrowseTileKind.ARTIST
                                        )
                                    }
                                    .padding(vertical = 6.dp)
                            ) {
                                OnlineThumbnail(artist.thumbnailUrl, Modifier.size(52.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = artist.subscriberCount
                                            .ifBlank { "Artist" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    item(key = "yourlibrary-detail") {
                        Text(
                            text = library.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    suggestionsVisible = true
                },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                placeholder = {
                    // Main-layout placeholder in Main and
                    // Waifu Theme (0.5.90); Blazify keeps it
                    // too, as before.
                    Text("Search songs, artists, albums...")
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                // Lighter see-through container (0.5.62): the
                // default opaque field hid the waifu background.
                colors = run {
                    // Blazify search (0.5.87): solid filled
                    // pill, no outline. Main layout (0.5.88;
                    // Waifu Theme since 0.5.90): compact
                    // filled pill with a hairline and a
                    // primary focus ring (sakura in Main,
                    // companion colour in Waifu). In Waifu
                    // Theme the container is a light
                    // see-through tint so the pose
                    // background shows and text stays
                    // readable; Main/Blazify stay solid
                    // exactly as before.
                    val searchContainer = if (
                        LocalWaifuTheme.current
                    ) {
                        glassCardColor(
                            MaterialTheme.colorScheme
                                .surfaceContainerHigh
                        )
                    } else {
                        MaterialTheme.colorScheme
                            .surfaceContainerHigh
                    }
                    OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = searchContainer,
                        unfocusedContainerColor = searchContainer,
                        focusedBorderColor = if (
                            usesMainLayout()
                        ) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.Transparent
                        },
                        unfocusedBorderColor = if (
                            usesMainLayout()
                        ) {
                            MaterialTheme.colorScheme
                                .outlineVariant
                        } else {
                            Color.Transparent
                        }
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    hideKeyboard()
                    suggestionsVisible = false
                    lastSubmittedQuery = query.trim()
                    searchNow++
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            )
        }
        if (suggestionsVisible && query.isNotBlank() &&
            suggestions.isNotEmpty() && openBrowseTile == null &&
            openYtPlaylist == null
        ) {
            item(key = "suggestions") {
                Column(
                    modifier = Modifier.fillMaxWidth().then(
                        // Waifu: light see-through panel so
                        // suggestions stay readable over the
                        // pose background.
                        if (LocalWaifuTheme.current) {
                            Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    glassCardColor(
                                        MaterialTheme.colorScheme
                                            .surfaceContainerLow
                                    )
                                )
                        } else {
                            Modifier
                        }
                    )
                ) {
                    for (suggestion in suggestions) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    query = suggestion
                                    lastSubmittedQuery = suggestion
                                    suggestionsVisible = false
                                    searchTab = 0
                                    hideKeyboard()
                                    searchNow++
                                }
                                .padding(
                                    horizontal = 8.dp,
                                    vertical = 10.dp
                                )
                        ) {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme
                                    .onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography
                                    .bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        if (openBrowseTile != null) {
            val tile = openBrowseTile!!
            item(key = "browsetile-head") {
                // Full-bleed artwork header, compact (0.5.81)
                // so tracks show on the first screen.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(
                            if (LocalDesignIdentity.current ==
                                DesignIdentity.BLAZIFY
                            ) 208.dp else 176.dp
                        )
                        .clip(RoundedCornerShape(20.dp))
                ) {
                    OnlineThumbnail(
                        tile.thumbnailUrl,
                        Modifier.fillMaxSize(),
                        cornerRadius = 0.dp
                    )
                    Box(
                        modifier = Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.35f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.72f)
                                )
                            )
                        )
                    )
                    IconButton(
                        onClick = { openBrowseTile = null },
                        modifier = Modifier.align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(
                            Icons.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Column(
                        modifier = Modifier.align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                    ) {
                        Text(
                            text = tile.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOf(
                                when (tile.kind) {
                                    BrowseTileKind.PLAYLIST -> "Playlist"
                                    BrowseTileKind.ALBUM -> "Album"
                                    BrowseTileKind.ARTIST -> "Artist"
                                    BrowseTileKind.MIX -> "Mix"
                                    BrowseTileKind.OTHER -> "YouTube Music"
                                },
                                tile.subtitle
                            ).filter { it.isNotBlank() }
                                .joinToString(" \u2022 "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (browseTileLoading) {
                item(key = "browsetile-loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center
                    ) { CircularProgressIndicator() }
                }
            } else if (browseTileTracks.isEmpty()) {
                item(key = "browsetile-empty") {
                    Text(
                        text = "Couldn't open this — try again, or open it from Search.",
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            } else {
                for ((trackIndex, track) in browseTileTracks.withIndex()) {
                    item(key = "browsetile-$trackIndex-${track.videoId}-${track.setVideoId ?: ""}") {
                        rowParams(track, browseTileTracks)()
                    }
                }
            }
        } else if (openYtPlaylist != null) {
            val playlist = openYtPlaylist!!
            item(key = "ytplaylist-head") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Liked Music count (0.5.41): the stored count
                    // is 0 until the patch lands, but the tracks on
                    // screen are real — show their count instead of
                    // "0 tracks". Only applies when the stored count
                    // is 0, so every other playlist keeps its
                    // subtitle count.
                    val shownTrackCount =
                        if (ytPlaylistTracks.isNotEmpty())
                            ytPlaylistTracks.size
                        else playlist.trackCount
                    // Big artwork header (0.5.79); Liked Music
                    // gets a collage of its own tracks instead
                    // of the giant thumbs-up thumbnail.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(
                            if (LocalDesignIdentity.current ==
                                DesignIdentity.BLAZIFY
                            ) 200.dp else 168.dp
                        )
                            .clip(RoundedCornerShape(20.dp))
                    ) {
                        if (isLikedMusic(playlist.id, playlist.title)) {
                            ArtworkCollage(
                                ytPlaylistTracks.mapNotNull {
                                    it.thumbnailUrl
                                },
                                Modifier.fillMaxSize()
                            )
                        } else {
                            OnlineThumbnail(
                                playlist.thumbnailUrl,
                                Modifier.fillMaxSize(),
                                cornerRadius = 0.dp
                            )
                        }
                        Box(
                            modifier = Modifier.fillMaxSize().background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.55f)
                                    )
                                )
                            )
                        )
                        Text(
                            text = playlist.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.BottomStart)
                                .padding(horizontal = 18.dp, vertical = 16.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { openYtPlaylist = null }) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playlist.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$shownTrackCount tracks • YouTube playlist",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { refreshAll() }, enabled = !refreshing) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                        }
                        if (playlistDownloading) {
                            TextButton(onClick = {
                                // Stop the in-flight track too, not
                                // just the queue: cancel() aborts
                                // the download in progress, the
                                // loop then sees the flag and stops.
                                playlistDownloadCancel = true
                                playlistCurrentVideoId?.let {
                                    DownloadsStore.cancel(it)
                                }
                            }) {
                                Text("Cancel")
                            }
                        } else {
                            TextButton(
                                onClick = {
                                    downloadWholePlaylist(
                                        playlist,
                                        ytPlaylistTracks.filterNot { it.unavailable }
                                    )
                                },
                                enabled = ytPlaylistTracks.isNotEmpty()
                            ) {
                                Text("Download all")
                            }
                        }
                        if (isEditablePlaylist(playlist.id)) {
                            TextButton(onClick = { confirmDeletePlaylist = playlist }) {
                                Text("Delete")
                            }
                        }
                    }
                    if (playlistDownloading && playlistDownloadStatus.isNotBlank()) {
                        Text(
                            text = playlistDownloadStatus,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 56.dp, top = 4.dp)
                        )
                    }
                }
            }
            if (ytPlaylistLoading) {
                item(key = "ytplaylist-loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center
                    ) { CircularProgressIndicator() }
                }
            } else if (ytPlaylistTracks.isEmpty()) {
                item(key = "ytplaylist-empty") {
                    Text(
                        text = "This playlist is empty.",
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            } else {
                for ((trackIndex, track) in ytPlaylistTracks.withIndex()) {
                    item(key = "ytplaylist-$trackIndex-${track.videoId}-${track.setVideoId ?: ""}") {
                        OnlineTrackRow(
                            track = track,
                            like = likeStates[track.videoId] ?: OnlineLike.NONE,
                            isSubscribed = track.channelId?.let {
                                it in subscribedChannels
                            } ?: false,
                            isDownloaded = downloads.any { it.videoId == track.videoId },
                            isDownloading = track.videoId in downloadingIds.value ||
                                track.videoId in downloadProgress,
                            downloadProgress = downloadProgress[track.videoId],
                            onPlay = { onPlayTrack(track, ytPlaylistTracks) },
                            onPlayNext = { onEnqueue(track, true) },
                            onAddToQueue = { onEnqueue(track, false) },
                            onLike = { onLike(track) },
                            onDislike = { onDislike(track) },
                            onDownload = { onDownload(track) },
                            onCancelDownload = { onCancelDownload(track) },
                            onSubscribe = if (track.channelId != null) {
                                { onSubscribe(track) }
                            } else null,
                            onAddToPlaylist = { playlistDialogTrack = track },
                            onRemoveFromPlaylist = if (isEditablePlaylist(playlist.id)) {
                                { onRemoveFromPlaylist(playlist, track) }
                            } else null
                        )
                    }
                }
            }
        } else if (!isOnline) {
            item(key = "offline") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = glassCardColor(
                            MaterialTheme.colorScheme.surfaceVariant
                        )
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(22.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CloudOff, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "You're offline",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Online needs internet. Your downloads and " +
                                "device library are still here — Downloads first.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onOpenDownloads) { Text("Downloads") }
                            TextButton(onClick = onOpenDeviceWindow) { Text("Device") }
                            TextButton(onClick = {
                                isOnline = OnlineConnectivity.isOnline(context)
                                if (isOnline) loadHome()
                            }) { Text("Retry") }
                        }
                    }
                }
            }
        } else if (!auth.signedIn && !signInDismissed) {
            item(key = "signin") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = glassCardColor(
                            MaterialTheme.colorScheme.secondaryContainer
                        )
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(22.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Sign in for likes, playlists & subscriptions",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Browsing works without signing in. Signing in " +
                                "uses your Google account inside YouTube Music " +
                                "— it may violate YouTube's Terms of Service, " +
                                "so it is your choice and your risk.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { signInAgain() }) { Text("Sign in") }
                            TextButton(onClick = {
                                // Guest / temporary session: no
                                // account, just browse. The visitor
                                // id is bootstrapped by the next
                                // home load (see loadHome effect).
                                guestBrowsing = true
                                signInDismissed = true
                                loadHome()
                            }) { Text("Browse as guest") }
                        }
                    }
                }
            }
        }
        if (openBrowseTile == null && openYtPlaylist == null && query.isNotBlank()) {
            item(key = "searchTabs") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 6.dp)
                ) {
                    listOf("Songs", "Albums", "Artists").forEachIndexed { index, label ->
                        FilterChip(
                            selected = searchTab == index,
                            onClick = { searchTab = index },
                            label = { Text(label) }
                        )
                    }
                }
            }
            if (searchTab != 0) {
                val tiles = dedupeTiles(if (searchTab == 1) albumResults else artistResults)
                if (tileSearching) {
                    item(key = "tileSearching") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            horizontalArrangement = Arrangement.Center
                        ) { CircularProgressIndicator() }
                    }
                } else if (tiles.isEmpty()) {
                    item(key = "noTiles") {
                        Text(
                            text = tileError ?: if (searchTab == 1) {
                                "No albums for \"$query\""
                            } else {
                                "No artists for \"$query\""
                            },
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                } else {
                    for (tile in tiles) {
                        item(key = "searchTile-${tile.browseId}") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openBrowseTile = tile }
                                    .padding(vertical = 8.dp)
                            ) {
                                OnlineThumbnail(tile.thumbnailUrl, Modifier.size(64.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tile.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tile.subtitle.ifBlank {
                                            if (tile.kind == BrowseTileKind.ALBUM) {
                                                "Album"
                                            } else {
                                                "Artist"
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (searching) {
                item(key = "searching") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center
                    ) { CircularProgressIndicator() }
                }
            } else if (searchResults.isEmpty()) {
                item(key = "nosearch") {
                    Text(
                        text = searchError ?: "No results for \"$query\"",
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            } else {
                item(key = "searchTitle") {
                    Text(
                        text = "Search results",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                for (track in searchResults.distinctBy { it.videoId }) {
                    item(key = "search-${track.videoId}") {
                        rowParams(track, searchResults)()
                    }
                }
            }
        } else if (openBrowseTile == null && openYtPlaylist == null && loading) {
            item(key = "loading") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center
                ) { CircularProgressIndicator() }
            }
        } else if (openBrowseTile == null && openYtPlaylist == null &&
            homeResult != null && shelves.isEmpty()
        ) {
            // Real reason, not "couldn't load": the diagnosis from
            // homeDetailed (transport / HTTP / signed-out session /
            // cards-only feed). Retry bumps the nonce, so it really
            // re-runs the load with a fresh visitor session.
            val result = homeResult!!
            item(key = "error") {
                Column(modifier = Modifier.padding(vertical = 16.dp)) {
                    Text(
                        text = when (result.problem) {
                            HomeProblem.TRANSPORT -> "No connection to YouTube Music."
                            HomeProblem.HTTP_ERROR -> "YouTube Music didn't answer."
                            HomeProblem.SIGNED_OUT_RESPONSE ->
                                "Your YouTube sign-in stopped working."
                            HomeProblem.EMPTY_CARDS_ONLY ->
                                "Home has no songs to show right now."
                            HomeProblem.EMPTY_NO_TRACKS ->
                                "Home came back empty."
                            HomeProblem.NONE -> "Couldn't load the Online home."
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = result.detail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (result.problem == HomeProblem.SIGNED_OUT_RESPONSE) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "YouTube answered as signed-out even though " +
                                "Hibiki is signed in — the session was " +
                                "rejected or expired. Sign in again, or " +
                                "keep browsing as a guest.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { loadHome() }) { Text("Retry") }
                        if (result.problem == HomeProblem.SIGNED_OUT_RESPONSE) {
                            Button(onClick = { signInAgain() }) { Text("Sign in again") }
                            TextButton(onClick = {
                                OnlineAuthStore.clear(context)
                                guestBrowsing = true
                                signInDismissed = true
                                // Clearing the session flips
                                // auth.signedIn, and that effect
                                // reloads the guest home — no
                                // direct loadHome() here, or the
                                // home would load twice.
                            }) { Text("Continue as guest") }
                        }
                    }
                }
            }
        } else if (openBrowseTile == null && openYtPlaylist == null) {
            // Signed-in request answered as signed-out: the guest
            // shelves are still shown, but say so instead of
            // pretending the sign-in worked.
            if (homeResult?.problem == HomeProblem.SIGNED_OUT_RESPONSE) {
                item(key = "signedout-banner") {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = glassCardColor(
                                MaterialTheme.colorScheme.secondaryContainer
                            )
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(RoundedCornerShape(22.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Showing the guest home — your sign-in was rejected by YouTube.",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Sign in again to get your own home, likes and playlists.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { signInAgain() }) { Text("Sign in again") }
                                TextButton(onClick = { loadHome() }) { Text("Retry") }
                            }
                        }
                    }
                }
            }
            if (homeResult?.usedChartsFallback == true) {
                item(key = "charts-note") {
                    Text(
                        text = "Home had no songs for this account — showing Top songs.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                    )
                }
            }
            val recent = shelves.firstOrNull {
                it.title.contains("Listen again", ignoreCase = true)
            } ?: shelves.firstOrNull()
            // Collage art pool for Liked Music (0.5.79): real
            // thumbnails from playlists, tiles and tracks.
            val collagePool = (
                userPlaylists.filterNot {
                    isLikedMusic(it.id, it.title)
                }.mapNotNull { it.thumbnailUrl } +
                    shelves.flatMap { shelf ->
                        shelf.tiles.filterNot { isLikedMusic(it.browseId, it.title) }.mapNotNull { it.thumbnailUrl } +
                            shelf.tracks.mapNotNull { it.thumbnailUrl }
                    }
                ).distinct()
            val quickRaw = ArrayList<QuickPick>()
            if (auth.signedIn) {
                dedupePlaylists(userPlaylists).take(3)
                    .forEach { playlist ->
                        val liked = isLikedMusic(
                            playlist.id, playlist.title
                        )
                        quickRaw.add(
                            QuickPick(
                                title = playlist.title,
                                thumbnailUrl = if (liked) null
                                    else playlist.thumbnailUrl,
                                subtitle = if (playlist.trackCount > 0) {
                                    "${playlist.trackCount} tracks"
                                } else "Playlist",
                                collageUrls = if (liked) collagePool
                                    else emptyList()
                            ) { openYtPlaylist = playlist }
                        )
                    }
            }
            dedupeTiles(recent?.tiles.orEmpty()).forEach { tile ->
                val liked = isLikedMusic(tile.browseId, tile.title)
                quickRaw.add(
                    QuickPick(
                        title = tile.title,
                        thumbnailUrl = if (liked) null
                            else tile.thumbnailUrl,
                        subtitle = tile.subtitle,
                        collageUrls = if (liked) collagePool
                            else emptyList()
                    ) { openBrowseTile = tile }
                )
            }
            val recentTracks = dedupeTracks(recent?.tracks.orEmpty())
            recentTracks.forEach { track ->
                quickRaw.add(
                    QuickPick(
                        track.title, track.thumbnailUrl, track.artist
                    ) {
                        hideKeyboard()
                        onPlayTrack(track, recentTracks)
                    }
                )
            }
            // One entry per normalised title+subtitle across
            // every source (0.5.79): a playlist that is also a
            // shelf tile no longer shows twice.
            // Title-only here: the same playlist arrives with
            // different subtitles ("12 tracks" vs "Playlist")
            // from different sources, and Quick Picks never
            // needs the same title twice.
            val quick = quickRaw.distinctBy { pick ->
                val sub = pick.subtitle.lowercase()
                dedupeKey(
                    pick.title,
                    if (sub == "playlist" || sub.endsWith(" tracks")) "" else pick.subtitle
                )
            }
            if (quick.isNotEmpty()) {
                item(key = "quick-title") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (LocalDesignIdentity.current ==
                                DesignIdentity.BLAZIFY
                            ) {
                                // Blazify: plain bold section
                                // title over the Quick picks
                                // list rows.
                                Text(
                                    text = "Quick picks",
                                    style = MaterialTheme.typography
                                        .titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(
                                        top = 16.dp, bottom = 10.dp
                                    )
                                )
                            } else {
                                // Main layout (Main + Waifu):
                                // title with no subtitle pill.
                                ShelfHeader("Quick picks", "")
                            }
                        }
                        TextButton(
                            onClick = { loadHome(); loadUserPlaylists() }
                        ) { Text("Refresh") }
                    }
                }
                // Main layout (Main + Waifu): swipe cards,
                // then a grid of the rest. Blazify (0.5.87):
                // the same picks
                // as plain list rows, like the reference home.
                // Pager handles empty (not composed) and
                // single-item lists safely.
                item(key = "quick-pager") {
                    QuickPicksPager(quick.take(8))
                }
                if (quick.size > 8 &&
                    blazifyLayout
                ) {
                    item(key = "jump-back-title") {
                        Text(
                            text = "Jump back in",
                            style = MaterialTheme.typography
                                .titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(
                                top = 20.dp, bottom = 2.dp
                            )
                        )
                    }
                }
                quick.drop(8).take(9).chunked(3)
                    .forEachIndexed { index, row ->
                    item(key = "quick-row-$index") {
                        Row(
                            horizontalArrangement =
                                Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                                .padding(top = 8.dp)
                        ) {
                            row.forEach { pick ->
                                QuickTile(pick, Modifier.weight(1f))
                            }
                            repeat(3 - row.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            val tasteShown = dedupeTracks(tasteTracks).filter {
                it.videoId !in recentTracks.map { t -> t.videoId }.toSet()
            }.take(10)
            if (tasteShown.isNotEmpty()) {
                item(key = "taste-title") {
                    ShelfHeader(
                        "Made for you",
                        if (
                            LocalDesignIdentity.current ==
                                DesignIdentity.BLAZIFY
                        ) {
                            "${tasteShown.size} songs"
                        } else {
                            // Main-layout pill label (Main +
                            // Waifu Theme).
                            "Curated"
                        }
                    )
                }
                for (track in tasteShown) {
                    item(key = "taste-${track.videoId}") {
                        rowParams(track, tasteTracks)()
                    }
                }
            }
            // Quick Picks shows up to 8 pager cards + 9 grid
            // tiles; a recent shelf fully shown there is not
            // repeated below (0.5.79).
            val playlistCount = if (auth.signedIn) {
                minOf(3, dedupePlaylists(userPlaylists).size)
            } else {
                0
            }
            val recentShown = recent != null &&
                dedupeTiles(recent.tiles).size +
                dedupeTracks(recent.tracks).size <=
                17 - playlistCount
            val shownShelves = shelves
                .distinctBy { dedupeKey(it.title) }
            for ((shelfIndex, shelf) in shownShelves.withIndex()) {
                if (shelf === recent && recentShown) continue
                val shelfTiles = dedupeTiles(shelf.tiles)
                val shelfTracks = dedupeTracks(shelf.tracks)
                if (shelfTiles.isEmpty() && shelfTracks.isEmpty()) {
                    continue
                }
                item(key = "shelf-title-$shelfIndex-${shelf.title}") {
                    ShelfHeader(
                        shelf.title,
                        // Count pill in every identity now
                        // that Waifu Theme uses the Main
                        // layout header (0.5.90).
                        run {
                            val count = shelfTiles.size +
                                shelfTracks.size
                            if (count == 1) "1 item"
                            else "$count items"
                        }
                    )
                }
                if (shelfTiles.isNotEmpty()) {
                    item(key = "tiles-$shelfIndex-${shelf.title}") {
                        LazyRow(
                            horizontalArrangement =
                                Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                shelfTiles,
                                key = { index, tile ->
                                    "$index-${tile.browseId}"
                                }
                            ) { _, tile ->
                              if (LocalDesignIdentity.current ==
                                  DesignIdentity.BLAZIFY
                              ) {
                                // Blazify shelf tile (0.5.87):
                                // square artwork with the title
                                // under it, not overlaid, like
                                // the reference Yours shelves.
                                Column(
                                    modifier = Modifier
                                        .width(156.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            openBrowseTile = tile
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(156.dp)
                                            .clip(
                                                RoundedCornerShape(16.dp)
                                            )
                                    ) {
                                        if (isLikedMusic(
                                                tile.browseId, tile.title
                                            )
                                        ) {
                                            ArtworkCollage(
                                                collagePool,
                                                Modifier.size(156.dp)
                                            )
                                        } else {
                                            OnlineThumbnail(
                                                tile.thumbnailUrl,
                                                Modifier.size(156.dp),
                                                cornerRadius = 0.dp
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = tile.title,
                                        style = MaterialTheme
                                            .typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (tile.subtitle.isNotBlank()) {
                                        Text(
                                            text = tile.subtitle,
                                            style = MaterialTheme
                                                .typography.bodySmall,
                                            color = MaterialTheme
                                                .colorScheme
                                                .onSurfaceVariant,
                                            maxLines = 1,
                                            overflow =
                                                TextOverflow.Ellipsis
                                        )
                                    }
                                }
                              } else {
                                // Main-layout shelf tile
                                // (0.5.88; Waifu since
                                // 0.5.90): card, artwork on
                                // top, title under it.
                                // glassCardColor keeps it
                                // see-through in Waifu.
                                Column(
                                    modifier = Modifier
                                        .width(148.dp)
                                        .clip(
                                            RoundedCornerShape(18.dp)
                                        )
                                        .background(
                                            glassCardColor(
                                                MaterialTheme
                                                    .colorScheme
                                                    .surfaceContainer
                                            )
                                        )
                                        .border(
                                            1.dp,
                                            MaterialTheme
                                                .colorScheme
                                                .outlineVariant,
                                            RoundedCornerShape(18.dp)
                                        )
                                        .clickable {
                                            openBrowseTile = tile
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(124.dp)
                                            .clip(
                                                RoundedCornerShape(
                                                    topStart = 18.dp,
                                                    topEnd = 18.dp
                                                )
                                            )
                                    ) {
                                        if (isLikedMusic(
                                                tile.browseId,
                                                tile.title
                                            )
                                        ) {
                                            ArtworkCollage(
                                                collagePool,
                                                Modifier.fillMaxSize()
                                            )
                                        } else {
                                            OnlineThumbnail(
                                                tile.thumbnailUrl,
                                                Modifier.fillMaxSize(),
                                                cornerRadius = 0.dp
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.padding(
                                            horizontal = 12.dp,
                                            vertical = 10.dp
                                        )
                                    ) {
                                        Text(
                                            text = tile.title,
                                            style = MaterialTheme
                                                .typography
                                                .titleSmall,
                                            fontWeight =
                                                FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow =
                                                TextOverflow.Ellipsis
                                        )
                                        if (tile.subtitle
                                                .isNotBlank()
                                        ) {
                                            Text(
                                                text = tile.subtitle,
                                                style = MaterialTheme
                                                    .typography
                                                    .bodySmall,
                                                color = MaterialTheme
                                                    .colorScheme
                                                    .onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow
                                                    .Ellipsis
                                            )
                                        }
                                    }
                                }
                              }
                            }
                        }
                    }
                }
                for (track in shelfTracks) {
                    item(
                        key = "shelf-$shelfIndex-${shelf.title}-" +
                            track.videoId
                    ) {
                        rowParams(track, shelfTracks)()
                    }
                }
            }
        }
        item(key = "bottomSpace") { Spacer(Modifier.height(24.dp)) }
    }
    }
}

/** False for auto lists (liked, uploads) and albums. */
private fun isEditablePlaylist(id: String): Boolean =
    id != "LM" && id != "LL" && !id.startsWith("MPRE") && !id.startsWith("FEmusic_")

private class QuickPick(
    val title: String,
    val thumbnailUrl: String?,
    val subtitle: String = "",
    /** Non-empty only for Liked Music: collage instead of art. */
    val collageUrls: List<String> = emptyList(),
    val onClick: () -> Unit
)

/**
 * Square art tile. Main layout (Main + Waifu Theme): card
 * with artwork on top and the title under it. Blazify
 * (0.5.87): artwork with the title under it, like the
 * reference Yours shelves.
 */
@Composable
private fun QuickTile(pick: QuickPick, modifier: Modifier = Modifier) {
    if (LocalDesignIdentity.current == DesignIdentity.BLAZIFY) {
        Column(
            modifier = modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = pick.onClick)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                if (pick.collageUrls.isNotEmpty() ||
                    isLikedMusic("", pick.title)
                ) {
                    ArtworkCollage(
                        pick.collageUrls, Modifier.fillMaxSize()
                    )
                } else {
                    OnlineThumbnail(
                        pick.thumbnailUrl,
                        Modifier.fillMaxSize(),
                        cornerRadius = 0.dp
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = pick.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (pick.subtitle.isNotBlank()) {
                Text(
                    text = pick.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme
                        .onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        return
    }
    if (usesMainLayout()) {
        // Main-layout grid tile (0.5.88; Waifu since
        // 0.5.90): card, artwork on top, title under it -
        // same family as the Quick picks swipe cards.
        // glassCardColor keeps it see-through in Waifu.
        Column(
            modifier = modifier
                .clip(RoundedCornerShape(18.dp))
                .background(
                    glassCardColor(
                        MaterialTheme.colorScheme
                            .surfaceContainer
                    )
                )
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(18.dp)
                )
                .clickable(onClick = pick.onClick)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.15f)
                    .clip(
                        RoundedCornerShape(
                            topStart = 18.dp, topEnd = 18.dp
                        )
                    )
            ) {
                if (pick.collageUrls.isNotEmpty() ||
                    isLikedMusic("", pick.title)
                ) {
                    ArtworkCollage(
                        pick.collageUrls, Modifier.fillMaxSize()
                    )
                } else {
                    OnlineThumbnail(
                        pick.thumbnailUrl,
                        Modifier.fillMaxSize(),
                        cornerRadius = 0.dp
                    )
                }
            }
            Column(
                modifier = Modifier.padding(
                    horizontal = 10.dp, vertical = 8.dp
                )
            ) {
                Text(
                    text = pick.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (pick.subtitle.isNotBlank()) {
                    Text(
                        text = pick.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme
                            .onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        return
    }
}

/**
 * Quick Picks. Main layout (Main + Waifu Theme): swipeable
 * cards, artwork on top, title/artist under it, first card
 * ringed with a play pill. Blazify (0.5.87): the same
 * picks as plain list rows - small square artwork, title and
 * artist, a round play button on the right - like the
 * reference home. Empty lists are never composed by the
 * caller; a single pick renders as one card/row with no dots.
 */
@Composable
private fun QuickPicksPager(picks: List<QuickPick>) {
    if (picks.isEmpty()) return
    if (LocalDesignIdentity.current == DesignIdentity.BLAZIFY) {
        Column(modifier = Modifier.fillMaxWidth()) {
            picks.forEachIndexed { index, pick ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = pick.onClick)
                        .padding(vertical = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(8.dp))
                    ) {
                        if (pick.collageUrls.isNotEmpty() ||
                            isLikedMusic("", pick.title)
                        ) {
                            ArtworkCollage(
                                pick.collageUrls,
                                Modifier.fillMaxSize()
                            )
                        } else {
                            OnlineThumbnail(
                                pick.thumbnailUrl,
                                Modifier.fillMaxSize(),
                                cornerRadius = 0.dp
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pick.title,
                            style = MaterialTheme.typography
                                .titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (pick.subtitle.isNotBlank()) {
                            Text(
                                text = pick.subtitle,
                                style = MaterialTheme.typography
                                    .bodyMedium,
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                MaterialTheme.colorScheme
                                    .surfaceContainerHigh
                            )
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Play",
                            tint = MaterialTheme.colorScheme
                                .onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                if (index < picks.lastIndex) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(
                                MaterialTheme.colorScheme
                                    .outlineVariant
                                    .copy(alpha = 0.5f)
                            )
                    )
                }
            }
        }
        return
    }
    if (usesMainLayout()) {
        // Main-layout Quick picks (0.5.88; Waifu since
        // 0.5.90): swipeable cards from the approved
        // mockup - artwork on top, title/artist under it
        // inside a card, the first card ringed in the
        // identity primary with a play pill.
        // glassCardColor keeps cards see-through in Waifu.
        // Metrolist-style shelf pattern, Hibiki's own code.
        // Compact height so Made for you rows show at once.
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(
                picks,
                key = { index, pick ->
                    "$index-${pick.title}-${pick.subtitle}"
                }
            ) { index, pick ->
                Column(
                    modifier = Modifier
                        .width(148.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            glassCardColor(
                                MaterialTheme.colorScheme
                                    .surfaceContainer
                            )
                        )
                        .border(
                            1.dp,
                            if (index == 0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme
                                    .outlineVariant
                            },
                            RoundedCornerShape(20.dp)
                        )
                        .clickable(onClick = pick.onClick)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(124.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 20.dp,
                                    topEnd = 20.dp
                                )
                            )
                    ) {
                        if (pick.collageUrls.isNotEmpty() ||
                            isLikedMusic("", pick.title)
                        ) {
                            ArtworkCollage(
                                pick.collageUrls,
                                Modifier.fillMaxSize()
                            )
                        } else {
                            OnlineThumbnail(
                                pick.thumbnailUrl,
                                Modifier.fillMaxSize(),
                                cornerRadius = 0.dp
                            )
                        }
                        if (index == 0) {
                            Box(
                                contentAlignment =
                                    Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(8.dp)
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        MaterialTheme.colorScheme
                                            .primary
                                    )
                            ) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = "Play",
                                    tint = MaterialTheme
                                        .colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    Column(
                        modifier = Modifier.padding(
                            horizontal = 12.dp, vertical = 10.dp
                        )
                    ) {
                        Text(
                            text = pick.title,
                            style = MaterialTheme.typography
                                .titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (pick.subtitle.isNotBlank()) {
                            Text(
                                text = pick.subtitle,
                                style = MaterialTheme.typography
                                    .bodySmall,
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        return
    }
}
