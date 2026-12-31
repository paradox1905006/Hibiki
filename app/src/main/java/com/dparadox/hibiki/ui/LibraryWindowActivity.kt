// Hibiki — GPL-3.0. Device library in the SAME task as the
// main window (0.5.29 fix).
//
// Tapping "Device" in the Library corners opens the current
// Library section on top of the main window — same task, same
// Recents entry, back button / swipe gesture returns to the
// Library underneath. It used to be launched with
// FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_MULTIPLE_TASK and
// documentLaunchMode="always", which made every tap a new
// document task with its own Recents entry (three taps = three
// "apps") and left the window with no back stack to return to,
// so back / swipe-back did nothing useful. That is gone:
// launch() now uses REORDER_TO_FRONT, the manifest has no
// documentLaunchMode, and onNewIntent() re-applies a new
// section to the one window already open instead of opening
// another. It is the same device library — same songs, same
// PlayerController playback, same EQ and visualizer — just a
// screen on top of the section the user was looking at.
//
// Intent extras:
//   EXTRA_FILTER: "ALL" | "FAVORITES" | "RECENT"
//   EXTRA_PLAYLIST_ID: Long (-1 = none)
//   EXTRA_ALBUM: album name, "" = none
//   EXTRA_FOLDER_KEY: folder key, "" = none
//   EXTRA_SORT_ORDER: LibrarySortOrder name ("" = NAME_ASC)
//   EXTRA_QUERY: Library search query, "" = none
package com.dparadox.hibiki.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.audio.EqualizerManager
import com.dparadox.hibiki.data.CompanionStore
import com.dparadox.hibiki.data.DownloadsStore
import com.dparadox.hibiki.data.HibikiPrefs
import com.dparadox.hibiki.data.LibrarySettingsStore
import com.dparadox.hibiki.data.LibrarySortOrder
import com.dparadox.hibiki.data.MusicRepository
import com.dparadox.hibiki.data.OnlineId
import com.dparadox.hibiki.data.OnlineTrackRegistry
import com.dparadox.hibiki.data.PlaylistStore
import com.dparadox.hibiki.data.Song
import com.dparadox.hibiki.data.DesignIdentity
import com.dparadox.hibiki.data.ThemeSettingsStore
import com.dparadox.hibiki.data.VisualizerSettingsStore
import com.dparadox.hibiki.data.WaifuThemeStore
import com.dparadox.hibiki.data.formatDuration
import com.dparadox.hibiki.data.sortedForLibrary
import com.dparadox.hibiki.data.toDisplaySong
import com.dparadox.hibiki.player.FloatingVisualizer
import com.dparadox.hibiki.player.PlayerController

class LibraryWindowActivity : ComponentActivity() {

    companion object {
        const val EXTRA_FILTER = "extra_filter"
        const val EXTRA_PLAYLIST_ID = "extra_playlist_id"
        const val EXTRA_ALBUM = "extra_album"
        const val EXTRA_FOLDER_KEY = "extra_folder_key"
        const val EXTRA_SORT_ORDER = "extra_sort_order"
        const val EXTRA_QUERY = "extra_query"

        /** Open the current Library section in the same task.
         * REORDER_TO_FRONT (no NEW_TASK / MULTIPLE_TASK): if
         * the window is already open it is brought forward and
         * onNewIntent() re-applies the section — a second tap
         * never opens a second window or a second Recents entry.
         */
        fun launch(
            context: Context,
            filter: String = "ALL",
            playlistId: Long = -1L,
            album: String = "",
            folderKey: String = "",
            sortOrder: String = "",
            query: String = ""
        ) {
            val intent = Intent(context, LibraryWindowActivity::class.java).apply {
                putExtra(EXTRA_FILTER, filter)
                putExtra(EXTRA_PLAYLIST_ID, playlistId)
                putExtra(EXTRA_ALBUM, album)
                putExtra(EXTRA_FOLDER_KEY, folderKey)
                putExtra(EXTRA_SORT_ORDER, sortOrder)
                putExtra(EXTRA_QUERY, query)
                // Same task as the caller: bring the one open
                // window forward instead of starting a new task.
                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            }
            context.startActivity(intent)
        }
    }

    // Section the window is showing, as state so onNewIntent()
    // can re-apply a new section to the already-open window and
    // the content recomposes (the old onCreate-only vals could
    // never change after the first launch).
    private var windowFilter by mutableStateOf("ALL")
    private var windowPlaylistId by mutableStateOf(-1L)
    private var windowAlbum by mutableStateOf("")
    private var windowFolderKey by mutableStateOf("")
    private var windowSortOrder by mutableStateOf(LibrarySortOrder.NAME_ASC)
    private var windowQuery by mutableStateOf("")
    private var windowTitle by mutableStateOf("Device")

    private fun applyIntent(intent: Intent) {
        val filter = intent.getStringExtra(EXTRA_FILTER) ?: "ALL"
        val playlistId = intent.getLongExtra(EXTRA_PLAYLIST_ID, -1L)
        val album = intent.getStringExtra(EXTRA_ALBUM) ?: ""
        val folderKey = intent.getStringExtra(EXTRA_FOLDER_KEY) ?: ""
        val sortOrder = runCatching {
            LibrarySortOrder.valueOf(
                intent.getStringExtra(EXTRA_SORT_ORDER)
                    ?.takeIf { it.isNotBlank() }
                    ?: LibrarySortOrder.NAME_ASC.name
            )
        }.getOrDefault(LibrarySortOrder.NAME_ASC)
        val query = intent.getStringExtra(EXTRA_QUERY) ?: ""
        windowFilter = filter
        windowPlaylistId = playlistId
        windowAlbum = album
        windowFolderKey = folderKey
        windowSortOrder = sortOrder
        windowQuery = query
        windowTitle = when {
            playlistId >= 0L -> "Playlist"
            album.isNotBlank() -> album
            folderKey.isNotBlank() -> folderKey.substringAfter("|")
            filter == "FAVORITES" -> "Favorites"
            filter == "RECENT" -> "Recent"
            else -> "Device"
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // singleTop + REORDER_TO_FRONT: the window was already
        // open, so onCreate never re-ran — this is the only path
        // that honours a second Device tap, and it re-applies
        // the section to the same window instead of opening
        // another one.
        applyIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Same edge-to-edge handling as MainActivity, so the
        // window fills the screen the same way instead of
        // sitting inset at the top.
        enableEdgeToEdge()
        // Same store init as MainActivity (guarded: no-ops when the
        // main activity already initialised them in this process).
        EqualizerManager.init(this)
        ThemeSettingsStore.init(this)
        VisualizerSettingsStore.init(this)
        LibrarySettingsStore.init(this)
        CompanionStore.init(this)
        WaifuThemeStore.init(this)
        PlaylistStore.init(this)
        OnlineTrackRegistry.init(this)
        DownloadsStore.init(this)
        FloatingVisualizer.init(this)

        applyIntent(intent)

        setContent {
            val theme by ThemeSettingsStore.settings.collectAsState()
            val companion = rememberCurrentCompanion()
            // Back button / swipe-back gesture: finish this
            // window and return to the Library underneath it in
            // the same task. (In the old separate document task
            // there was no Library underneath to return to, which
            // is why back did nothing useful there.)
            BackHandler { finish() }
            HibikiTheme(
                mode = theme.mode,
                liquidGlass = theme.liquidGlass,
                dynamicColor = theme.materialYou &&
                    theme.identity != DesignIdentity.WAIFU,
                waifuChoice = if (
                    theme.identity == DesignIdentity.WAIFU
                ) companion.choice else null,
                identity = theme.identity
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    DeviceWindowContent(
                        title = windowTitle,
                        filter = windowFilter,
                        playlistId = windowPlaylistId,
                        album = windowAlbum,
                        folderKey = windowFolderKey,
                        sortOrder = windowSortOrder,
                        query = windowQuery,
                        onClose = { finish() }
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceWindowContent(
    title: String,
    filter: String,
    playlistId: Long,
    album: String,
    folderKey: String,
    sortOrder: LibrarySortOrder,
    query: String,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val controller = remember { PlayerController(context) }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    val playerState by controller.state.collectAsState()
    val playlists by PlaylistStore.playlists.collectAsState()
    val downloads by DownloadsStore.downloads.collectAsState()
    val onlineTracks by OnlineTrackRegistry.tracks.collectAsState()
    val theme by ThemeSettingsStore.settings.collectAsState()
    val waifu by WaifuThemeStore.state.collectAsState()
    val companion = rememberCurrentCompanion()

    LaunchedEffect(Unit) { controller.connect() }
    DisposableEffect(Unit) { onDispose { controller.release() } }

    // The window used to rescan the whole library on every open.
    // It now reads the same disk cache the main window shows
    // (LibraryCache): a cold start with no cache scans once to
    // build it, but opening the window never rescans. Manual
    // refresh lives in the main Library, as before.
    // Keyed on the section (not Unit): a second Device tap while
    // the window is open re-applies a new section via
    // onNewIntent(), and the list must follow it instead of
    // staying on the old section.
    LaunchedEffect(filter, playlistId, album, folderKey, query, sortOrder) {
        loading = true
        val prefs = HibikiPrefs(context)
        val settings = LibrarySettingsStore.settings.value
        val cached = prefs.loadLibraryCache()
        val all = if (cached != null && cached.settings == settings) {
            cached.songs
        } else {
            val scan = MusicRepository.loadSongs(context, settings)
            if (scan.authoritative) scan.songs else emptyList()
        }
        fun resolveId(id: Long): Song? {
            all.firstOrNull { it.id == id }?.let { return it }
            downloads.firstOrNull { OnlineId.idFor(it.videoId) == id }
                ?.let { return it.toSong(context) }
            return onlineTracks.values.firstOrNull {
                OnlineId.idFor(it.videoId) == id
            }?.toDisplaySong()
        }
        val section = when {
            playlistId >= 0L ->
                playlists.firstOrNull { it.id == playlistId }
                    ?.entries?.map { it.toSong() } ?: emptyList()
            album.isNotBlank() -> all.filter { it.album == album }
            folderKey.isNotBlank() -> all.filter { it.folderKey == folderKey }
            filter == "FAVORITES" -> {
                val favs = prefs.favorites()
                val local = all.filter { it.id in favs }
                local + favs.mapNotNull { id ->
                    if (local.any { it.id == id }) null else resolveId(id)
                }
            }
            filter == "RECENT" -> {
                val recentIds = prefs.recents()
                recentIds.mapNotNull { id -> resolveId(id) }
            }
            else -> all
        }
        val queried = if (query.isBlank()) section else section.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true)
        }
        // Recent keeps recency order; every other list follows
        // the sort order the main window was using.
        songs = if (filter == "RECENT") queried
        else queried.sortedForLibrary(sortOrder)
        loading = false
    }

    // The playing song may be online / downloaded and not in this
    // window's list: resolve it from the queue metadata (same
    // fallback MainActivity uses) so the mini-player and the
    // visualizer stay visible instead of vanishing mid-playback.
    val currentSong = remember(
        songs, playerState.currentSongId, playerState.title,
        playerState.artist, playerState.album, playerState.currentUri,
        playerState.durationMs, downloads, onlineTracks
    ) {
        songs.firstOrNull { it.id == playerState.currentSongId }
            ?: playerState.currentSongId?.let { id ->
                downloads.firstOrNull { OnlineId.idFor(it.videoId) == id }
                    ?.toSong(context)
                    ?: onlineTracks.values.firstOrNull {
                        OnlineId.idFor(it.videoId) == id
                    }?.toDisplaySong()
                    ?: playerState.currentUri?.let { uri ->
                        Song(
                            id = id,
                            title = playerState.title ?: "Unknown title",
                            artist = playerState.artist ?: "Unknown artist",
                            album = playerState.album ?: "",
                            albumId = 0L,
                            durationMs = playerState.durationMs,
                            uri = uri
                        )
                    }
            }
    }

    // Same wallpaper design as the main window: Liquid Glass
    // vertical gradient + waifu pose background at 0-40%
    // opacity, not a solid-colour window.
    Box(modifier = Modifier.fillMaxSize()) {
        if (theme.liquidGlass) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primaryContainer
                                    .copy(alpha = 0.55f),
                                MaterialTheme.colorScheme.background,
                                MaterialTheme.colorScheme.secondaryContainer
                                    .copy(alpha = 0.45f)
                            )
                        )
                    )
            )
        }
        if (theme.identity == DesignIdentity.WAIFU &&
            waifu.backgroundOpacity > 0f
        ) {
            Image(
                painter = painterResource(companion.poseRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = waifu.backgroundOpacity,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                // Edge-to-edge like the main window: the wallpaper
                // still fills the whole screen behind, but the
                // content itself stays clear of the status bar at
                // the top and the gesture bar at the bottom.
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "${songs.size} songs",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (loading) {
            Text(
                text = "Loading device library…",
                modifier = Modifier.padding(16.dp)
            )
        } else if (songs.isEmpty()) {
            Text(
                text = "No songs in this section.",
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                items(items = songs, key = { it.id }) { song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                // Online display rows carry the
                                // watch page as uri, not a stream,
                                // so this window cannot play them
                                // itself: ask the main window to
                                // play them (it re-resolves the
                                // stream). Device + downloaded rows
                                // play here, as before.
                                if (song.source == "YouTube Music") {
                                    val track =
                                        OnlineTrackRegistry.trackForId(song.id)
                                    if (track != null) {
                                        val intent = Intent(
                                            context,
                                            com.dparadox.hibiki.MainActivity::class.java
                                        ).apply {
                                            putExtra(
                                                "play_online_video_id",
                                                track.videoId
                                            )
                                            addFlags(
                                                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                                            )
                                        }
                                        context.startActivity(intent)
                                    } else {
                                        android.widget.Toast.makeText(
                                            context,
                                            "Couldn't play this track — its info isn't saved here yet",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                } else {
                                    val index = songs.indexOf(song)
                                    controller.playQueue(songs, index)
                                }
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AlbumArt(song = song, size = 48.dp, cornerRadius = 12.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = listOf(song.artist, formatDuration(song.durationMs))
                                    .filter { it.isNotBlank() }
                                    .joinToString(" • "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                item(key = "bottomSpace") { Spacer(Modifier.height(24.dp)) }
            }
        }
        // Mini-player + the same bottom-wave visualizer as the
        // main window (MainActivity draws it globally there; here
        // the window draws its own, from the same VisualizerBus).
        // It shows whenever something is playing, even when the
        // playing track is online/downloaded and not in this list.
        if (currentSong != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                AlbumArt(song = currentSong, size = 48.dp, cornerRadius = 12.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentSong.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentSong.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { controller.togglePlayPause() }) {
                    Icon(
                        if (playerState.isPlaying) Icons.Filled.Pause
                        else Icons.Filled.PlayArrow,
                        contentDescription = if (playerState.isPlaying) "Pause" else "Play"
                    )
                }
                IconButton(onClick = { controller.next() }) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "Next")
                }
            }
        }
        val visSettings by VisualizerSettingsStore.settings.collectAsState()
        if (visSettings.enabled && currentSong != null) {
            BottomWaveVisualizer(
                isPlaying = playerState.isPlaying,
                modifier = Modifier
                    .fillMaxWidth()
                    .height((88f * visSettings.sizeScale).dp)
            )
        }
        }
    }
}
