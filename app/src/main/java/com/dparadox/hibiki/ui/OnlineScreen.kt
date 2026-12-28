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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.lazy.items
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
private fun OnlineThumbnail(url: String?, modifier: Modifier = Modifier) {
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
    val shape = RoundedCornerShape(10.dp)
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
            Icon(
                Icons.Filled.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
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
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (track.unavailable) 0.38f else 1f)
                .clickable { if (track.unavailable) showRemoved = true else onPlay() }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                OnlineThumbnail(track.thumbnailUrl, Modifier.size(52.dp))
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
                    text = listOf(track.artist, track.album)
                        .filter { it.isNotBlank() }.joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (track.durationMs > 0L) {
                    Text(
                        text = formatDuration(track.durationMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
    // Dedupe: identical suggestion query never refetches.
    var lastSuggestionQuery by remember { mutableStateOf("") }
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

    // Suggestions while typing (0.5.74): 350 ms debounce,
    // cancelled by the next keystroke, never shown offline
    // or after a submit/tap. One-character queries fetch
    // nothing (useless suggestions, wasted request). Every
    // keystroke also pauses background preload resolves.
    LaunchedEffect(query, suggestionsVisible) {
        InnertubeClient.noteSearchActivity()
        if (!suggestionsVisible || query.trim().length < 2 || !isOnline) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        if (query.trim() == lastSuggestionQuery && suggestions.isNotEmpty()) {
            return@LaunchedEffect
        }
        delay(350)
        lastSuggestionQuery = query.trim()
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

    // Search with a 900 ms typing debounce: full search does
    // NOT run per keystroke (suggestions cover typing), only
    // when typing pauses. Submitting from the keyboard or
    // tapping a suggestion runs it immediately. Search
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
        if (query.trim() != lastSubmittedQuery) delay(900)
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
        if (q != lastSubmittedQuery) delay(900)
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
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item(key = "hero") {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = glassCardColor(
                        MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .liquidGlass(RoundedCornerShape(22.dp))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp)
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
                                Modifier.size(56.dp).clip(CircleShape)
                            )
                        } else {
                        CompanionFace(
                            character = companion,
                            size = 56.dp,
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
                            text = "Online",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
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
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        if (!showYourLibrary && openBrowseTile == null && openYtPlaylist == null) {
            item(key = "library-chips") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { showYourLibrary = true },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = glassCardColor(
                                MaterialTheme.colorScheme.secondaryContainer
                            )
                        )
                    ) {
                        Text("Your Library")
                    }
                    FilledTonalButton(
                        onClick = onOpenDownloads,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = glassCardColor(
                                MaterialTheme.colorScheme.secondaryContainer
                            )
                        )
                    ) {
                        Text("Downloads")
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { refreshAll() }, enabled = !refreshing) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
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
                val extras = likedAlbums
                for (entry in extras) {
                    item(key = "yourlibrary-extra-${entry.id}") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openYtPlaylist = entry }
                                .padding(vertical = 8.dp)
                        ) {
                            Icon(
                                Icons.Filled.Album,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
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
                    for (playlist in library.playlists) {
                        item(key = "yourlibrary-playlist-${playlist.id}") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openYtPlaylist = playlist }
                                    .padding(vertical = 8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.PlaylistPlay,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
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
                    for (artist in library.artists) {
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
                placeholder = { Text("Search YouTube Music") },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                // Lighter see-through container (0.5.62): the
                // default opaque field hid the waifu background.
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = glassCardColor(
                        MaterialTheme.colorScheme.surface
                    ),
                    unfocusedContainerColor = glassCardColor(
                        MaterialTheme.colorScheme.surface
                    )
                ),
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
                Column(modifier = Modifier.fillMaxWidth()) {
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
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { openBrowseTile = null }) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tile.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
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
                                ).filter { it.isNotBlank() }.joinToString(" • "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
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
                for (track in browseTileTracks) {
                    item(key = "browsetile-${track.videoId}-${track.setVideoId ?: ""}") {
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
                for (track in ytPlaylistTracks) {
                    item(key = "ytplaylist-${track.videoId}-${track.setVideoId ?: ""}") {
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
                val tiles = if (searchTab == 1) albumResults else artistResults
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
                                OnlineThumbnail(tile.thumbnailUrl, Modifier.size(52.dp))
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
                for (track in searchResults) {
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
            val quick = ArrayList<QuickPick>()
            if (auth.signedIn) {
                userPlaylists.take(3).forEach { playlist ->
                    quick.add(QuickPick(playlist.title, playlist.thumbnailUrl) {
                        openYtPlaylist = playlist
                    })
                }
            }
            recent?.tiles?.forEach { tile ->
                quick.add(QuickPick(tile.title, tile.thumbnailUrl) {
                    openBrowseTile = tile
                })
            }
            val recentTracks = recent?.tracks.orEmpty()
            recentTracks.forEach { track ->
                quick.add(QuickPick(track.title, track.thumbnailUrl) {
                    hideKeyboard()
                    onPlayTrack(track, recentTracks)
                })
            }
            if (quick.isNotEmpty()) {
                item(key = "quick-title") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                    ) {
                        Text(
                            text = "Recent",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { loadHome(); loadUserPlaylists() }) {
                            Text("Refresh")
                        }
                    }
                }
                quick.take(9).chunked(3).forEachIndexed { index, row ->
                    item(key = "quick-row-$index") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
                        ) {
                            row.forEach { pick ->
                                QuickTile(pick, Modifier.weight(1f))
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            // The first 9 entries of the recent shelf may already be in
            // the grid; a shelf fully shown there is not repeated.
            val playlistCount = if (auth.signedIn) minOf(3, userPlaylists.size) else 0
            val recentShown = recent != null &&
                recent.tiles.size + recent.tracks.size <= 9 - playlistCount
            for (shelf in shelves) {
                if (shelf === recent && recentShown) continue
                item(key = "shelf-title-${shelf.title}") {
                    Text(
                        text = shelf.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                    )
                }
                if (shelf.tiles.isNotEmpty()) {
                    item(key = "tiles-${shelf.title}") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(shelf.tiles) { tile ->
                                Column(
                                    modifier = Modifier
                                        .width(150.dp)
                                        .clickable { openBrowseTile = tile }
                                ) {
                                    OnlineThumbnail(tile.thumbnailUrl, Modifier.size(150.dp))
                                    Text(
                                        text = tile.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tile.subtitle,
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
                for (track in shelf.tracks) {
                    item(key = "shelf-${shelf.title}-${track.videoId}") {
                        rowParams(track, shelf.tracks)()
                    }
                }
            }
        }
        item(key = "bottomSpace") { Spacer(Modifier.height(110.dp)) }
    }
    }
}

/** False for auto lists (liked, uploads) and albums. */
private fun isEditablePlaylist(id: String): Boolean =
    id != "LM" && id != "LL" && !id.startsWith("MPRE") && !id.startsWith("FEmusic_")

private class QuickPick(val title: String, val thumbnailUrl: String?, val onClick: () -> Unit)

/** Square art tile with the title over its bottom edge. */
@Composable
private fun QuickTile(pick: QuickPick, modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = pick.onClick)
    ) {
        OnlineThumbnail(pick.thumbnailUrl, Modifier.size(maxWidth))
        Text(
            text = pick.title,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}
