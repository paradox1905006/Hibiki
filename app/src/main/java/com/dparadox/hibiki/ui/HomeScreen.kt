package com.dparadox.hibiki.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableLongStateOf
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.data.DesignIdentity
import com.dparadox.hibiki.data.DownloadsStore
import com.dparadox.hibiki.data.HibikiPrefs
import com.dparadox.hibiki.data.LibraryMode
import com.dparadox.hibiki.data.LibrarySortOrder
import com.dparadox.hibiki.data.sortedForLibrary
import com.dparadox.hibiki.data.PlaylistStore
import com.dparadox.hibiki.data.OnlineId
import com.dparadox.hibiki.data.OnlineTrackRegistry
import com.dparadox.hibiki.data.Song
import com.dparadox.hibiki.data.formatDuration
import com.dparadox.hibiki.data.toDisplaySong
import com.dparadox.hibiki.player.PlayerUiState
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.launch

enum class LibraryFilter { ALL, FAVORITES, RECENT }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    songs: List<Song>,
    favorites: Set<Long>,
    recents: List<Long>,
    playerState: PlayerUiState,
    currentSong: Song?,
    onSongClick: (List<Song>, Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onPlayNext: (Song) -> Unit = {},
    onAddToQueue: (Song) -> Unit = {},
    onToggleFavorite: (Song) -> Unit = {},
    onOpenDeviceWindow: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    libraryMode: LibraryMode = LibraryMode.ALL,
    modifier: Modifier = Modifier,
    // Hoisted by MainActivity (above navigation) so leaving for Now
    // Playing / Settings / Equalizer and coming back restores the
    // exact list position and filter context instead of jumping to
    // the top. AnimatedContent disposes this screen while another
    // screen shows, so local remember state would be lost.
    listState: LazyListState = rememberLazyListState(),
    playlistListState: LazyListState = rememberLazyListState(),
    drawerListState: LazyListState = rememberLazyListState(),
    queryState: MutableState<String> = remember { mutableStateOf("") },
    // Hoisted by MainActivity so the Device window can open with
    // the same sort order (and so the sort survives the tab
    // switch); MainActivity always passes its own state.
    sortOrderState: MutableState<LibrarySortOrder> =
        remember { mutableStateOf(LibrarySortOrder.NAME_ASC) },
    filterState: MutableState<LibraryFilter> =
        remember { mutableStateOf(LibraryFilter.ALL) },
    sourceFilterState: MutableState<String?> =
        remember { mutableStateOf(null) },
    selectedPlaylistIdState: MutableState<Long?> =
        remember { mutableStateOf(null) },
    selectedAlbumState: MutableState<String?> =
        remember { mutableStateOf(null) },
    selectedFolderKeyState: MutableState<String?> =
        remember { mutableStateOf(null) }
) {
    var query by queryState
    var filter by filterState
    var sourceFilter by sourceFilterState
    var selectedPlaylistId by selectedPlaylistIdState
    var selectedAlbum by selectedAlbumState
    var selectedFolderKey by selectedFolderKeyState
    val playlists by PlaylistStore.playlists.collectAsState()
    val downloads by DownloadsStore.downloads.collectAsState()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Keyboard: the Library search had no imeAction at all, so
    // the keyboard stayed open over the results (same bug as
    // Online search, 0.5.34). The controller/focus manager are
    // read here, next to the search field's scope.
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    // Sort order persists until the user changes it (sort icon in
    // the pinned top row). Hoisted: see sortOrderState above.
    var sortOrder by sortOrderState
    var sortMenuOpen by remember { mutableStateOf(false) }
    // Search bar auto hide/unhide on scroll (like VaultX): scroll
    // down hides it, scroll up brings it back. Always shown at the
    // top, while typing, and while a query is active.
    var searchVisible by remember { mutableStateOf(true) }
    var searchFocused by remember { mutableStateOf(false) }
    val searchAtTop by remember {
        derivedStateOf { !listState.canScrollBackward }
    }
    val searchScrollConnection = remember {
        object : NestedScrollConnection {
            private var accumulated = 0f
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                // Observe only, never consume: list scrolling and
                // pull-to-refresh must keep every pixel.
                if (available.y != 0f &&
                    (accumulated == 0f ||
                        (accumulated > 0f) == (available.y > 0f))
                ) {
                    accumulated += available.y
                } else if (available.y != 0f) {
                    // Direction changed: start counting fresh so
                    // re-showing never needs a long scroll back.
                    accumulated = available.y
                }
                if (source == NestedScrollSource.UserInput ||
                    source == NestedScrollSource.SideEffect
                ) {
                    when {
                        accumulated < -140f -> {
                            searchVisible = false
                            accumulated = 0f
                        }
                        accumulated > 60f -> {
                            searchVisible = true
                            accumulated = 0f
                        }
                    }
                }
                return Offset.Zero
            }
        }
    }
    // A new filter/search/selection is a new list: start it at the
    // top. Plain navigation (Now Playing, Settings, Equalizer) does
    // NOT call this, so the saved position is restored on return.
    fun resetListScroll() {
        searchVisible = true
        scope.launch { listState.scrollToItem(0) }
    }
    fun closeDrawer() {
        scope.launch { drawerState.close() }
    }

    // A source chip can outlive its source (folder removed, SD
    // ejected): clear a stale filter instead of trapping the
    // library empty with the chip row hidden.
    LaunchedEffect(songs, libraryMode) {
        val current = sourceFilter
        if (current != null && songs.isNotEmpty() &&
            songs.none { it.source == current }
        ) {
            sourceFilter = null
        }
        if (songs.isNotEmpty()) {
            if (selectedAlbum != null &&
                songs.none { it.album == selectedAlbum }
            ) selectedAlbum = null
            if (selectedFolderKey != null &&
                songs.none { it.folderKey == selectedFolderKey }
            ) selectedFolderKey = null
        }
    }

    // Online tracks the user played / liked / favourited, so
    // Library Favourites / Recent can resolve them (the old code
    // mapped recents/favourites through the local song list only,
    // so online ids were stored but invisible). Downloaded copies
    // win over the registry copy (file plays offline); the
    // registry copy is display-only and must be re-resolved
    // before playback (MainActivity intercepts it).
    val onlineTracks by OnlineTrackRegistry.tracks.collectAsState()
    fun resolveId(id: Long): Song? {
        songs.firstOrNull { it.id == id }?.let { return it }
        downloads.firstOrNull { OnlineId.idFor(it.videoId) == id }
            ?.let { return it.toSong(context) }
        return onlineTracks.values.firstOrNull {
            OnlineId.idFor(it.videoId) == id
        }?.toDisplaySong()
    }

    // Full ordered context BEFORE the search query is applied
    // (filter / source / album / folder still apply). Playing a
    // search result queues from THIS list, so the songs below it
    // in the full library order are Up Next instead of playback
    // ending after the single searched song.
    val queueSongs = remember(
        songs, favorites, recents, filter, sourceFilter,
        selectedAlbum, selectedFolderKey, libraryMode, sortOrder,
        downloads, onlineTracks
    ) {
        val base = when (filter) {
            LibraryFilter.ALL -> songs
            LibraryFilter.FAVORITES -> {
                val local = songs.filter { it.id in favorites }
                val online = favorites.mapNotNull { id ->
                    if (local.any { it.id == id }) null else resolveId(id)
                }
                local + online
            }
            LibraryFilter.RECENT -> recents.mapNotNull { id -> resolveId(id) }
        }
        val bySource = if (libraryMode == LibraryMode.ALL && sourceFilter != null) {
            base.filter { it.source == sourceFilter }
        } else base
        val byAlbum = if (selectedAlbum != null) {
            bySource.filter { it.album == selectedAlbum }
        } else bySource
        val byFolder = if (selectedFolderKey != null) {
            byAlbum.filter { it.folderKey == selectedFolderKey }
        } else byAlbum
        // Recent keeps its own recency order; every other list
        // follows the persisted sort order, and that order is also
        // the Up Next order when a song is tapped.
        if (filter == LibraryFilter.RECENT) byFolder
        else byFolder.sortedForLibrary(sortOrder)
    }
    val visibleSongs = remember(queueSongs, query) {
        if (query.isBlank()) queueSongs else queueSongs.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true)
        }
    }

    // Back closes the drawer first when it is open (the playlist /
    // album / folder handlers below only run while it is closed).
    BackHandler(enabled = drawerState.isOpen) {
        closeDrawer()
    }

    // Playlists / albums / library sources live in the side drawer
    // (ModalNavigationDrawer's own edge swipe, or the menu button
    // above the hero), keeping the library screen itself clean.
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet(
                // Transparent like the player: theme/waifu background
                // shows through instead of a solid dark/light panel.
                drawerContainerColor = MaterialTheme.colorScheme
                    .surfaceContainerLow.copy(alpha = 0.72f)
            ) {
                HibikiDrawerContent(
                    listState = drawerListState,
                    songs = songs,
                    // Counts only songs that still exist, so a
                    // deleted folder drops them back to zero.
                    // Online favourites/recents count too, via
                    // resolveId (downloaded file or registry).
                    favoritesCount = songs.count { it.id in favorites } +
                        favorites.count { id ->
                            songs.none { it.id == id } &&
                                resolveId(id) != null
                        },
                    recentsCount = recents.count { id ->
                        resolveId(id) != null
                    },
                    filter = filter,
                    selectedPlaylistId = selectedPlaylistId,
                    selectedAlbum = selectedAlbum,
                    selectedFolderKey = selectedFolderKey,
                    onShowAll = {
                        filter = LibraryFilter.ALL
                        query = ""
                        sourceFilter = null
                        selectedPlaylistId = null
                        selectedAlbum = null
                        selectedFolderKey = null
                        resetListScroll()
                        closeDrawer()
                    },
                    onShowFavorites = {
                        filter = LibraryFilter.FAVORITES
                        selectedPlaylistId = null
                        selectedAlbum = null
                        selectedFolderKey = null
                        resetListScroll()
                        closeDrawer()
                    },
                    onShowRecent = {
                        filter = LibraryFilter.RECENT
                        selectedPlaylistId = null
                        selectedAlbum = null
                        selectedFolderKey = null
                        resetListScroll()
                        closeDrawer()
                    },
                    onSelectPlaylist = { playlistId ->
                        if (playlistId != selectedPlaylistId) {
                            scope.launch {
                                playlistListState.scrollToItem(0)
                            }
                        }
                        selectedPlaylistId = playlistId
                        selectedAlbum = null
                        selectedFolderKey = null
                        closeDrawer()
                    },
                    onSelectAlbum = { album ->
                        query = ""
                        selectedAlbum = album
                        selectedFolderKey = null
                        selectedPlaylistId = null
                        filter = LibraryFilter.ALL
                        sourceFilter = null
                        resetListScroll()
                        closeDrawer()
                    },
                    onSelectFolder = { folderKey ->
                        // Null = clear the folder filter from a
                        // library-source row: stay in the drawer so
                        // the user can keep choosing. A real folder
                        // selects it and closes the drawer.
                        selectedFolderKey = folderKey
                        if (folderKey != null) {
                            query = ""
                            selectedAlbum = null
                            selectedPlaylistId = null
                            filter = LibraryFilter.ALL
                            sourceFilter = null
                            resetListScroll()
                            closeDrawer()
                        }
                    },
                    onPlaylistDeleted = { playlistId ->
                        if (selectedPlaylistId == playlistId) {
                            selectedPlaylistId = null
                        }
                    }
                )
            }
        },
        modifier = modifier
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
    // Playlist detail replaces the library until back/close; the
    // drawer stays reachable by swipe from here too.
    val selectedPlaylist = playlists.firstOrNull { it.id == selectedPlaylistId }
    if (selectedPlaylist != null) {
        BackHandler(enabled = drawerState.isClosed) {
            selectedPlaylistId = null
        }
        PlaylistDetail(
            listState = playlistListState,
            playlist = selectedPlaylist,
            playerState = playerState,
            onClose = { selectedPlaylistId = null },
            onPlaySongs = onSongClick,
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
        )
    } else {
    if (selectedAlbum != null) {
        BackHandler(enabled = drawerState.isClosed) {
            selectedAlbum = null
            resetListScroll()
        }
    }
    if (selectedFolderKey != null) {
        BackHandler(enabled = drawerState.isClosed) {
            selectedFolderKey = null
            resetListScroll()
        }
    }
    // Pinned header above the list: the drawer hamburger stays
    // reachable however far the song list is scrolled (the edge
    // swipe on ModalNavigationDrawer keeps working too). No
    // "Hibiki" title here: MainActivity's TopAppBar already shows
    // it pinned above this screen, so repeating it was a duplicate.
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 16.dp, top = 2.dp, bottom = 2.dp)
        ) {
            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                Icon(
                    Icons.Filled.Menu,
                    contentDescription = "Open playlists, albums, folders and library menu"
                )
            }
            Text(
                text = "Playlists, albums, folders and sources are in the side menu",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box {
                IconButton(onClick = { sortMenuOpen = true }) {
                    Icon(
                        Icons.Filled.Sort,
                        contentDescription = "Sort songs: ${sortOrder.label}"
                    )
                }
                // Themed card instead of the plain (AMOLED black) menu.
                val scheme = MaterialTheme.colorScheme
                MaterialTheme(
                    colorScheme = scheme.copy(
                        surface = scheme.secondaryContainer,
                        surfaceContainer = scheme.secondaryContainer,
                        onSurface = scheme.onSecondaryContainer,
                        onSurfaceVariant = scheme.onSecondaryContainer
                    ),
                    shapes = MaterialTheme.shapes.copy(
                        extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
                    ),
                    typography = MaterialTheme.typography
                ) {
                DropdownMenu(
                    expanded = sortMenuOpen,
                    onDismissRequest = { sortMenuOpen = false }
                ) {
                    LibrarySortOrder.values().forEach { order ->
                        DropdownMenuItem(
                            text = { Text(order.label) },
                            leadingIcon = {
                                if (order == sortOrder) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Selected"
                                    )
                                }
                            },
                            onClick = {
                                sortMenuOpen = false
                                if (order != sortOrder) {
                                    sortOrder = order
                                    HibikiPrefs(context)
                                        .setLibrarySortOrder(order)
                                    searchVisible = true
                                    resetListScroll()
                                }
                            }
                        )
                    }
                }
                }
            }
            IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                Icon(
                    Icons.Filled.Refresh,
                    contentDescription = "Refresh library"
                )
            }
        }
    // Pull down on the library (or tap the refresh button above)
    // to rescan: deleted folders/files disappear, new songs appear.
    // Threshold is a FULL pull (150dp, like Google apps): a short
    // or half pull only shows the indicator partway and releasing
    // it does NOT refresh. Auto-refresh is fully off elsewhere.
    val pullState = rememberPullToRefreshState()
    Box(
        modifier = Modifier.weight(1f).fillMaxWidth()
            .pullToRefresh(
                state = pullState,
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                threshold = 150.dp
            )
    ) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize()
            .nestedScroll(searchScrollConnection),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "hero") {
            HeroCard(
                songCount = songs.size,
                currentSong = currentSong,
                isPlaying = playerState.isPlaying,
                onTogglePlayPause = onTogglePlayPause,
                onOpenNowPlaying = onOpenNowPlaying,
                onOpenEqualizer = onOpenEqualizer
            )
            Spacer(Modifier.height(10.dp))
            LibraryCornersRow(
                deviceCount = songs.size,
                downloadsCount = downloads.size,
                onOpenDevice = onOpenDeviceWindow,
                onOpenDownloads = onOpenDownloads
            )
            Spacer(Modifier.height(10.dp))
        }
        // Sticky: once scrolled a bit (past the hero) the search
        // bar pins to the top and stays visible however deep the
        // list is scrolled, instead of scrolling away and forcing
        // a trip back to the top to search.
        stickyHeader(key = "search") {
            androidx.compose.animation.AnimatedVisibility(
                visible = searchVisible || searchFocused ||
                    query.isNotBlank() || searchAtTop,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        // Lighter, clearly see-through bar (2026-12-26
                        // redesign) instead of the old near-opaque
                        // 0.94-alpha surface, so the waifu background
                        // reads through it like every other card.
                        glassCardColor(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                        ),
                        RoundedCornerShape(28.dp)
                    )
                    .padding(vertical = 4.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        if (it != query) {
                            val wasSearching = query.isNotBlank()
                            query = it
                            if (it.isNotBlank()) {
                                // Keep the sticky bar at the top with
                                // results right below it (index 1 =
                                // search, after the hero at 0) instead
                                // of jumping back over the hero.
                                scope.launch {
                                    listState.scrollToItem(1)
                                }
                            } else if (wasSearching) {
                                // Clearing the search restores the
                                // full list from the top, hero first,
                                // instead of leaving the list parked
                                // at the sticky search bar.
                                resetListScroll()
                            }
                        }
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                    placeholder = { Text("Search songs, artists, albums") },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    // Transparent field container (0.5.62): the
                    // glass wrapper behind it must show through.
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        // 0.5.35: hide the keyboard on submit so
                        // the filtered list is visible right away.
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    }),
                    modifier = Modifier.fillMaxWidth()
                        .onFocusChanged { searchFocused = it.isFocused }
                )
            }
            }
        }
        item(key = "filters") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = filter == LibraryFilter.ALL,
                    onClick = {
                        filter = LibraryFilter.ALL
                        selectedAlbum = null
                        selectedFolderKey = null
                        resetListScroll()
                    },
                    label = { Text("All songs", maxLines = 1, softWrap = false) },
                    leadingIcon = {
                        Icon(Icons.Filled.LibraryMusic, contentDescription = null,
                            modifier = Modifier.size(18.dp))
                    }
                )
                FilterChip(
                    selected = filter == LibraryFilter.FAVORITES,
                    onClick = {
                        filter = LibraryFilter.FAVORITES
                        selectedAlbum = null
                        selectedFolderKey = null
                        resetListScroll()
                    },
                    label = { Text("Favorites", maxLines = 1, softWrap = false) },
                    leadingIcon = {
                        Icon(Icons.Filled.Favorite, contentDescription = null,
                            modifier = Modifier.size(18.dp))
                    }
                )
                FilterChip(
                    selected = filter == LibraryFilter.RECENT,
                    onClick = {
                        filter = LibraryFilter.RECENT
                        selectedAlbum = null
                        selectedFolderKey = null
                        resetListScroll()
                    },
                    label = { Text("Recent", maxLines = 1, softWrap = false) },
                    leadingIcon = {
                        Icon(Icons.Filled.History, contentDescription = null,
                            modifier = Modifier.size(18.dp))
                    }
                )
            }
        }
        if (libraryMode == LibraryMode.ALL) {
            val sources = songs.map { it.source }.distinct()
            if (sources.size > 1) {
                item(key = "sources") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        FilterChip(
                            selected = sourceFilter == null,
                            onClick = {
                                sourceFilter = null
                                resetListScroll()
                            },
                            label = { Text("All sources", maxLines = 1, softWrap = false) }
                        )
                        sources.forEach { source ->
                            FilterChip(
                                selected = sourceFilter == source,
                                onClick = {
                                    sourceFilter = source
                                    resetListScroll()
                                },
                                label = {
                                    Text(
                                        "$source (" +
                                            "${songs.count { it.source == source }})",
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
        if (selectedAlbum != null) {
            item(key = "albumBanner") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = glassCardColor(
                            MaterialTheme.colorScheme.secondaryContainer
                        )
                    ),
                    modifier = Modifier.fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(20.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(
                            horizontal = 14.dp, vertical = 10.dp
                        )
                    ) {
                        Icon(
                            Icons.Filled.Album,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme
                                .onSecondaryContainer
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedAlbum?.ifBlank { "Unknown album" }
                                    ?: "Unknown album",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme
                                    .onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${visibleSongs.size} songs in this album",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme
                                    .onSecondaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        TextButton(onClick = {
                            selectedAlbum = null
                            resetListScroll()
                        }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Clear", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
        if (visibleSongs.isEmpty()) {
            item(key = "empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CompanionFace(
                        character = rememberCurrentCompanion(),
                        size = 72.dp
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = when {
                            songs.isEmpty() && libraryMode == LibraryMode.FOLDERS ->
                                "No songs in the selected folders. Add a folder " +
                                    "in Settings or the side menu, or turn off " +
                                    "selected folders only."
                            songs.isEmpty() -> "No songs found on this device yet."
                            query.isNotBlank() -> "Nothing matches \"$query\"."
                            selectedAlbum != null -> "No songs from this album in the current library source."
                            selectedFolderKey != null -> "No songs from this folder in the current library source."
                            filter == LibraryFilter.FAVORITES -> "No favorites yet. Tap the heart while a song plays."
                            else -> "Nothing here yet."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        items(visibleSongs, key = { it.id }) { song ->
            SongRow(
                song = song,
                isCurrent = song.id == playerState.currentSongId,
                isPlaying = playerState.isPlaying && song.id == playerState.currentSongId,
                isFavorite = song.id in favorites,
                onClick = {
                    // Queue the full pre-search context (see
                    // queueSongs): songs below this one in the
                    // library order become Up Next, even when it
                    // was found through search. Popup "Play"
                    // uses this same onClick.
                    focusManager.clearFocus()
                    onSongClick(
                        queueSongs,
                        queueSongs.indexOfFirst { it.id == song.id }
                    )
                },
                onPlayNext = { onPlayNext(song) },
                onAddToQueue = { onAddToQueue(song) },
                onToggleFavorite = { onToggleFavorite(song) },
                modifier = Modifier.animateItem(
                    fadeInSpec = spring(stiffness = Spring.StiffnessLow),
                    placementSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                )
            )
        }
    }
    PullToRefreshDefaults.Indicator(
        state = pullState,
        isRefreshing = isRefreshing,
        modifier = Modifier.align(Alignment.TopCenter)
    )
    }
    }
    }
    }
    }
}

@Composable
private fun HeroCard(
    songCount: Int,
    currentSong: Song?,
    isPlaying: Boolean,
    onTogglePlayPause: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenEqualizer: () -> Unit
) {
    // Compact hero (0.5.81): fixed height, so songs are visible
    // on the first screen. The old card used fillMaxSize plus a
    // weighted spacer inside the LazyColumn, which stretched it
    // to most of the viewport. Greeting, face, song count, EQ
    // shortcut and now-playing row all stay, just tighter.
    var minuteTick by remember { mutableLongStateOf(System.currentTimeMillis() / 60_000L) }
    val greeting = remember(minuteTick / 60L) { kawaiiGreeting() }
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            minuteTick = now / 60_000L
            delay(60_000L - (now % 60_000L) + 250L)
        }
    }
    val companion = rememberCurrentCompanion()
    val timeExpression = rememberTimeExpression()
    var tapExpression by remember(timeExpression) {
        mutableStateOf<CompanionExpression?>(null)
    }
    val expression = tapExpression ?: timeExpression
    val blazify =
        LocalDesignIdentity.current == DesignIdentity.BLAZIFY
    // Fixed compact height at normal font scale; grows a
    // little with large accessibility fonts so the greeting
    // and now-playing row never clip inside the card.
    val heroFontScale =
        androidx.compose.ui.platform.LocalDensity.current
            .fontScale.coerceIn(1f, 1.35f)
    val heroContainer = MaterialTheme.colorScheme.primaryContainer
    val onHero = MaterialTheme.colorScheme.onPrimaryContainer
    if (blazify) {
        // Blazify library header (0.5.87): "Yours" title plus
        // two summary tiles - a different arrangement from the
        // greeting hero card below, which Waifu / Main keep
        // unchanged.
        BlazifyLibraryHeader(
            songCount = songCount,
            currentSong = currentSong,
            isPlaying = isPlaying,
            onTogglePlayPause = onTogglePlayPause,
            onOpenNowPlaying = onOpenNowPlaying,
            onOpenEqualizer = onOpenEqualizer
        )
        return
    }
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(heroContainer)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(
                (168f * heroFontScale).dp
            )
            .liquidGlass(RoundedCornerShape(24.dp))
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.secondaryContainer
                    )
                )
            )
        ) {
            // Waifu identity only: character pose art fading in
            // from the right edge, gradient keeps text readable.
            if (LocalWaifuTheme.current) {
                Crossfade(
                    targetState = companion.poseRes,
                    label = "heroPose",
                    modifier = Modifier.matchParentSize()
                ) { poseRes ->
                    Image(
                        painter = painterResource(poseRes),
                        contentDescription = companion.name,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .fillMaxWidth(0.42f)
                    )
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.primaryContainer
                                        .copy(alpha = 0.55f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = rotatingGreeting(
                                companion, minuteTick * 60_000L
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = onHero,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = buildString {
                                    append(
                                        if (songCount == 1) "1 song"
                                        else "$songCount songs"
                                    )
                                    append(" \u00b7 ")
                                    if (LocalWaifuTheme.current) {
                                        append(greeting.title)
                                        append(" - ")
                                        append(companion.name)
                                    } else {
                                        append(greeting.subline)
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = onHero.copy(alpha = 0.85f),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onOpenEqualizer,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Filled.GraphicEq,
                                    contentDescription = "Equalizer",
                                    tint = onHero,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                        Spacer(Modifier.width(10.dp))
                        Column(
                            horizontalAlignment =
                                Alignment.CenterHorizontally
                        ) {
                            CompanionFace(
                                character = companion,
                                size = 44.dp,
                                animated = true,
                                expression = expression,
                                onTap = {
                                    tapExpression = expression.next()
                                }
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = companion.shortName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = onHero.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                }
                Spacer(Modifier.weight(1f))
                AnimatedContent(
                    targetState = currentSong,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "heroNowPlaying"
                ) { song ->
                    if (song == null) {
                        Text(
                            text = "Pick a song and let Hibiki resonate.",
                            style = MaterialTheme.typography.titleSmall,
                            color = onHero,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onOpenNowPlaying() }
                                .padding(2.dp)
                        ) {
                            AlbumArt(
                                song = song, size = 40.dp,
                                cornerRadius = 10.dp,
                                companionFallback = true
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = (if (isPlaying) {
                                        "Now playing"
                                    } else {
                                        "Paused"
                                    }) + if (song.artist.isNotBlank()) {
                                        " \u00b7 " + song.artist
                                    } else {
                                        ""
                                    },
                                    style = MaterialTheme.typography
                                        .labelSmall,
                                    color = onHero.copy(alpha = 0.75f),
                                    maxLines = 1
                                )
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography
                                        .titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = onHero
                                )
                            }
                            IconButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) {
                                        Icons.Filled.Pause
                                    } else {
                                        Icons.Filled.PlayArrow
                                    },
                                    contentDescription = if (isPlaying) {
                                        "Pause"
                                    } else {
                                        "Play"
                                    },
                                    tint = onHero,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


/**
 * Blazify identity library header (0.5.87): a "Yours" title
 * like the reference library tab, then two summary tiles side
 * by side - song count on the left, now playing on the right,
 * with an equalizer circle beside the title. No greeting, no
 * companion art. Same callbacks as the Waifu/Main hero card.
 */
@Composable
private fun BlazifyLibraryHeader(
    songCount: Int,
    currentSong: Song?,
    isPlaying: Boolean,
    onTogglePlayPause: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenEqualizer: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Yours",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (songCount == 1) {
                        "1 song on this device"
                    } else {
                        "$songCount songs on this device"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme
                        .onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        MaterialTheme.colorScheme
                            .surfaceContainerHigh
                    )
                    .clickable { onOpenEqualizer() }
            ) {
                Icon(
                    Icons.Filled.GraphicEq,
                    contentDescription = "Equalizer",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme
                        .surfaceContainer,
                    contentColor = MaterialTheme.colorScheme
                        .onSurface
                ),
                modifier = Modifier.weight(1f).height(96.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                MaterialTheme.colorScheme
                                    .primaryContainer
                            )
                    ) {
                        Icon(
                            Icons.Filled.LibraryMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme
                                .onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "$songCount",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = "Songs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme
                            .onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme
                        .surfaceContainer,
                    contentColor = MaterialTheme.colorScheme
                        .onSurface
                ),
                modifier = Modifier
                    .weight(1.4f)
                    .height(96.dp)
                    .clickable(enabled = currentSong != null) {
                        onOpenNowPlaying()
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (currentSong != null) {
                        AlbumArt(
                            song = currentSong,
                            size = 48.dp,
                            cornerRadius = 12.dp,
                            companionFallback = true
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (currentSong == null) {
                                "Nothing playing"
                            } else if (isPlaying) {
                                "Now playing"
                            } else {
                                "Paused"
                            },
                            style = MaterialTheme.typography
                                .labelMedium,
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant,
                            maxLines = 1
                        )
                        Text(
                            text = currentSong?.title
                                ?: "Pick a song to start",
                            style = MaterialTheme.typography
                                .titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (currentSong != null) {
                        IconButton(onClick = onTogglePlayPause) {
                            Icon(
                                imageVector = if (isPlaying) {
                                    Icons.Filled.Pause
                                } else {
                                    Icons.Filled.PlayArrow
                                },
                                contentDescription = if (isPlaying) {
                                    "Pause"
                                } else {
                                    "Play"
                                },
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SongRow(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onPlayNext: () -> Unit = {},
    onAddToQueue: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    val rowContext = LocalContext.current
    if (showDetails) {
        SongDetailsDialog(song = song, onDismiss = { showDetails = false })
    }
    if (showAddToPlaylist) {
        AddToPlaylistDialog(
            song = song,
            onDismiss = { showAddToPlaylist = false },
            onPicked = { message ->
                Toast.makeText(rowContext, message, Toast.LENGTH_SHORT).show()
            }
        )
    }
    // Blazify library rows (0.5.87): plain list rows on the
    // canvas with square artwork; only the current song gets a
    // soft container. Waifu / Main keep the translucent card.
    val blazifyRow =
        LocalDesignIdentity.current == DesignIdentity.BLAZIFY
    Card(
        shape = RoundedCornerShape(if (blazifyRow) 16.dp else 20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (blazifyRow) {
                if (isCurrent) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    androidx.compose.ui.graphics.Color.Transparent
                }
            } else {
                glassCardColor(
                    if (isCurrent) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                            .copy(alpha = 0.55f)
                    }
                )
            },
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(
                RoundedCornerShape(if (blazifyRow) 16.dp else 20.dp)
            )
            .clickable { onClick() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Box {
                AlbumArt(
                    song = song,
                    size = 52.dp,
                    cornerRadius = if (blazifyRow) 8.dp else 14.dp,
                    companionFallback = true
                )
                PlayingOverlay(song.id)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme
                        .onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isFavorite) {
                Icon(
                    Icons.Filled.Favorite,
                    contentDescription = "Favorite",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            if (isCurrent) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.GraphicEq
                    else Icons.Filled.Pause,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = formatDuration(song.durationMs),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "Song options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                // Redesigned song popup (approved prototype):
                // custom theme-tinted translucent panel, large
                // curved corners, header with metadata chips.
                HibikiPopupMenu(
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    header = { SongPopupHeader(song = song) },
                    items = listOf(
                        HibikiMenuItem("Play", Icons.Filled.PlayArrow) {
                            onClick()
                        },
                        HibikiMenuItem("Play next",
                            Icons.Filled.PlaylistPlay) { onPlayNext() },
                        HibikiMenuItem("Add to queue",
                            Icons.Filled.PlaylistAdd) { onAddToQueue() },
                        HibikiMenuItem(
                            if (isFavorite) "Remove from favorites"
                            else "Add to favorites",
                            if (isFavorite) Icons.Filled.Favorite
                            else Icons.Filled.FavoriteBorder) {
                            onToggleFavorite()
                        },
                        HibikiMenuItem("Add to playlist",
                            Icons.Filled.QueueMusic) {
                            showAddToPlaylist = true
                        },
                        HibikiMenuItem("Song info", Icons.Filled.Info) {
                            showDetails = true
                        }
                    )
                )
            }
        }
    }
}

/** Playlist songs: play all / tap to play, rename, delete, remove songs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistDetail(
    listState: LazyListState,
    playlist: com.dparadox.hibiki.data.Playlist,
    playerState: PlayerUiState,
    onClose: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    val playlistSongs = remember(playlist.entries) {
        playlist.entries.map { it.toSong() }
    }

    if (showRename) {
        var name by remember { mutableStateOf(playlist.name) }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Rename playlist") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        PlaylistStore.rename(playlist.id, name)
                        showRename = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("Cancel") }
            }
        )
    }
    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Delete playlist?") },
            text = {
                Text("\"${playlist.name}\" will be deleted. Songs stay in your library.")
            },
            confirmButton = {
                TextButton(onClick = {
                    PlaylistStore.delete(playlist.id)
                    showDelete = false
                    onClose()
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("Cancel") }
            }
        )
    }

    val playlistPullState = rememberPullToRefreshState()
    Box(
        modifier = modifier.fillMaxSize()
            .pullToRefresh(
                state = playlistPullState,
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                threshold = 150.dp
            )
    ) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = 12.dp, bottom = 110.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "playlistHeader") {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${playlist.entries.size} songs",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { showRename = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Rename")
                    }
                    IconButton(onClick = { showDelete = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete")
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (playlistSongs.isNotEmpty()) {
                            onPlaySongs(playlistSongs, 0)
                        }
                    },
                    enabled = playlistSongs.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Play playlist")
                }
            }
        }
        if (playlistSongs.isEmpty()) {
            item(key = "playlistEmpty") {
                Text(
                    text = "This playlist is empty. Add songs from a " +
                        "song's three-dot menu.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            }
        }
        items(playlistSongs, key = { it.uri.toString() }) { song ->
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = glassCardColor(
                        if (song.id == playerState.currentSongId) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                                .copy(alpha = 0.55f)
                        }
                    )
                ),
                modifier = Modifier.fillMaxWidth()
                    .liquidGlass(RoundedCornerShape(20.dp))
                    .clickable {
                        onPlaySongs(
                            playlistSongs, playlistSongs.indexOf(song)
                        )
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    AlbumArt(song = song, size = 52.dp, cornerRadius = 14.dp, companionFallback = true)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = song.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = formatDuration(song.durationMs),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(onClick = {
                        PlaylistStore.removeEntry(
                            playlist.id, song.uri.toString()
                        )
                        Toast.makeText(
                            context, "Removed from playlist", Toast.LENGTH_SHORT
                        ).show()
                    }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Remove from playlist",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
    PullToRefreshDefaults.Indicator(
        state = playlistPullState,
        isRefreshing = isRefreshing,
        modifier = Modifier.align(Alignment.TopCenter)
    )
    }
}


private data class KawaiiGreeting(val title: String, val subline: String)

/**
 * Cute greeting by time of day. Several variants per slot; the pick
 * is seeded by day-of-year + slot, so it stays stable while the app
 * is open but feels fresh on another day.
 */
private fun kawaiiGreeting(): KawaiiGreeting {
    val now = Calendar.getInstance()
    val hour = now.get(Calendar.HOUR_OF_DAY)
    val (slot, variants) = when (hour) {
        in 0..3 -> 0 to listOf(
            KawaiiGreeting(
                "Still awake, Master?",
                "The night is quiet... one soft song before sleep?"
            ),
            KawaiiGreeting(
                "Midnight melody, Master~",
                "Hibiki will keep the volume gentle for you."
            ),
            KawaiiGreeting(
                "Can't sleep, Master?",
                "Let a calm tune hug you to dreamland."
            )
        )
        in 4..6 -> 1 to listOf(
            KawaiiGreeting(
                "Early bird, Master~",
                "The sun is still sleepy, but your music is ready."
            ),
            KawaiiGreeting(
                "Dawn chorus, Master",
                "A fresh day deserves a fresh song."
            ),
            KawaiiGreeting(
                "Up so early, Master?",
                "Hibiki brewed you some morning melodies."
            )
        )
        in 7..11 -> 2 to listOf(
            KawaiiGreeting(
                "Good morning, Master",
                "Rise and shine~ what shall we play first?"
            ),
            KawaiiGreeting(
                "Morning, Master~",
                "Your library missed you. Pick a happy tune!"
            ),
            KawaiiGreeting(
                "Ohayou, Master!",
                "A brand-new day, a brand-new playlist."
            )
        )
        in 12..15 -> 3 to listOf(
            KawaiiGreeting(
                "Good afternoon, Master~",
                "A little music break makes everything softer."
            ),
            KawaiiGreeting(
                "Afternoon vibes, Master",
                "Sun is high, spirits higher with a song."
            ),
            KawaiiGreeting(
                "Hello again, Master~",
                "Lunch done? Then it is music time."
            )
        )
        in 16..18 -> 4 to listOf(
            KawaiiGreeting(
                "Good evening, Master",
                "Golden hour, golden melodies."
            ),
            KawaiiGreeting(
                "Evening glow, Master~",
                "The day is winding down, the music is warming up."
            ),
            KawaiiGreeting(
                "Welcome back, Master!",
                "Sunset songs are waiting for you."
            )
        )
        in 19..22 -> 5 to listOf(
            KawaiiGreeting(
                "Good night vibes, Master",
                "Stars are out. Time for your favorite tunes."
            ),
            KawaiiGreeting(
                "Night mode, Master~",
                "Cozy songs for a cozy night."
            ),
            KawaiiGreeting(
                "Evening, Master~",
                "Hibiki saved the best melodies for tonight."
            )
        )
        else -> 6 to listOf(
            KawaiiGreeting(
                "Almost midnight, Master~",
                "One last song, then sweet dreams?"
            ),
            KawaiiGreeting(
                "Late-night tune, Master",
                "The stars are listening with you."
            ),
            KawaiiGreeting(
                "Still here, Master?",
                "Hibiki will sing you to sleep softly."
            )
        )
    }
    val seed = now.get(Calendar.DAY_OF_YEAR) * 7 + slot
    return variants[seed % variants.size]
}

// Metadata chips per song, kept for the process lifetime so
// reopening a song's popup does not re-query the provider or
// re-open a MediaMetadataRetriever for the same file. Keyed by
// id + URI, not id alone: the same id can reappear with a
// different URI (playlist entry vs library row, folder song),
// and an id-only key would show the other file's size / bitrate.
private val songMetaCache = mutableMapOf<String, List<String>>()

/**
 * Short format label (MP3, FLAC, ...) for the popup chip, from
 * the provider MIME type first and the file extension second.
 * Null when neither identifies the format.
 */
private fun songFormatLabel(
    mimeType: String?,
    displayName: String?,
    uri: android.net.Uri
): String? {
    val mime = mimeType?.lowercase(Locale.US)?.substringBefore(';')
        ?.trim()
    when (mime) {
        "audio/mpeg", "audio/mp3", "audio/x-mpeg" -> return "MP3"
        "audio/flac", "audio/x-flac" -> return "FLAC"
        "audio/mp4", "audio/x-m4a", "audio/m4a" -> return "M4A"
        "audio/aac", "audio/x-aac", "audio/aacp" -> return "AAC"
        "audio/ogg", "application/ogg" -> return "OGG"
        "audio/opus" -> return "OPUS"
        "audio/wav", "audio/x-wav", "audio/wave", "audio/vnd.wave" ->
            return "WAV"
        "audio/x-ms-wma" -> return "WMA"
        "audio/amr", "audio/amr-wb" -> return "AMR"
        "audio/3gpp", "audio/3gpp2" -> return "3GP"
        "audio/midi", "audio/x-midi" -> return "MIDI"
        "audio/x-ape" -> return "APE"
        "audio/x-alac", "audio/alac" -> return "ALAC"
        "audio/aiff", "audio/x-aiff" -> return "AIFF"
    }
    val name = displayName?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment
    val extension = name
        ?.let { android.net.Uri.decode(it) }
        ?.substringAfterLast('.', "")
        ?.lowercase(Locale.US)
        ?.takeIf { it.isNotBlank() && it.length <= 5 }
        ?: return null
    return when (extension) {
        "mp3" -> "MP3"
        "flac" -> "FLAC"
        "m4a", "mp4" -> "M4A"
        "aac" -> "AAC"
        "ogg", "oga" -> "OGG"
        "opus" -> "OPUS"
        "wav" -> "WAV"
        "wma" -> "WMA"
        "amr" -> "AMR"
        "3gp", "3gpp" -> "3GP"
        "mid", "midi" -> "MIDI"
        "ape" -> "APE"
        "alac" -> "ALAC"
        "aif", "aiff" -> "AIFF"
        "dsf" -> "DSF"
        "dff" -> "DFF"
        else -> null
    }
}

/**
 * Sample rate via MediaExtractor, for Android versions below 31
 * where MediaMetadataRetriever has no METADATA_KEY_SAMPLERATE
 * (and as a fallback when the retriever returns nothing).
 * Returns null on any failure; the chip is then simply omitted.
 */
private fun sampleRateHzViaExtractor(
    context: android.content.Context,
    uri: android.net.Uri
): Int? {
    val extractor = android.media.MediaExtractor()
    try {
        extractor.setDataSource(context, uri, null)
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(
                android.media.MediaFormat.KEY_MIME
            ) ?: continue
            if (!mime.startsWith("audio/")) continue
            if (format.containsKey(
                    android.media.MediaFormat.KEY_SAMPLE_RATE
                )
            ) {
                val rate = format.getInteger(
                    android.media.MediaFormat.KEY_SAMPLE_RATE
                )
                if (rate > 0) return rate
            }
        }
    } catch (e: Exception) {
        // Unreadable / unsupported file: no sample-rate chip.
    } finally {
        try {
            extractor.release()
        } catch (e: Exception) { }
    }
    return null
}

/** Popup header: face/art, title, artist and metadata chips. */
@Composable
internal fun SongPopupHeader(song: Song) {
    val context = LocalContext.current
    val cacheKey = "${song.id}|${song.uri}"
    var meta by remember(cacheKey) {
        mutableStateOf(songMetaCache[cacheKey] ?: emptyList())
    }
    LaunchedEffect(cacheKey) {
        if (songMetaCache.containsKey(cacheKey)) {
            meta = songMetaCache.getValue(cacheKey)
            return@LaunchedEffect
        }
        val loaded = kotlinx.coroutines.withContext(
            kotlinx.coroutines.Dispatchers.IO
        ) {
            val chips = mutableListOf<String>()
            var displayName: String? = null
            var sizeChip: String? = null
            try {
                context.contentResolver.query(
                    song.uri,
                    arrayOf(
                        android.provider.OpenableColumns.SIZE,
                        android.provider.OpenableColumns.DISPLAY_NAME
                    ),
                    null, null, null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val sizeIndex = c.getColumnIndex(
                            android.provider.OpenableColumns.SIZE
                        )
                        val nameIndex = c.getColumnIndex(
                            android.provider.OpenableColumns.DISPLAY_NAME
                        )
                        if (nameIndex >= 0) {
                            displayName = c.getString(nameIndex)
                        }
                        val bytes = if (sizeIndex >= 0) {
                            c.getLong(sizeIndex)
                        } else {
                            0L
                        }
                        if (bytes > 0) {
                            sizeChip = if (bytes >= 1024 * 1024) {
                                String.format(
                                    Locale.US, "%.1f MB",
                                    bytes / 1048576.0
                                )
                            } else {
                                "${bytes / 1024} KB"
                            }
                        }
                    }
                }
            } catch (e: Exception) { }
            // Format chip first (MP3 / FLAC / ...), from the
            // provider MIME type or the file extension.
            val mimeType = try {
                context.contentResolver.getType(song.uri)
            } catch (e: Exception) {
                null
            }
            songFormatLabel(mimeType, displayName, song.uri)
                ?.let { chips += it }
            sizeChip?.let { chips += it }
            val retriever = android.media.MediaMetadataRetriever()
            var sampleRateHz: Int? = null
            try {
                retriever.setDataSource(context, song.uri)
                retriever.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_BITRATE
                )?.toIntOrNull()?.let { chips += "${it / 1000} kbps" }
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    sampleRateHz = retriever.extractMetadata(
                        android.media.MediaMetadataRetriever
                            .METADATA_KEY_SAMPLERATE
                    )?.toIntOrNull()
                }
            } catch (e: Exception) {
                // Unreadable file: chips just stay shorter.
            } finally {
                // Always release, even when setDataSource throws.
                try {
                    retriever.release()
                } catch (e: Exception) { }
            }
            // Pre-API 31 (or retriever gave nothing): read the
            // sample rate from the audio track via MediaExtractor.
            if (sampleRateHz == null) {
                sampleRateHz = sampleRateHzViaExtractor(context, song.uri)
            }
            sampleRateHz?.takeIf { it > 0 }?.let {
                chips += String.format(Locale.US, "%.1f kHz", it / 1000.0)
            }
            if (song.album.isNotBlank() &&
                !song.album.equals("Unknown album", true)
            ) {
                chips += song.album
            }
            chips
        }
        songMetaCache[cacheKey] = loaded
        meta = loaded
    }
    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(
                song = song, size = 48.dp, cornerRadius = 24.dp,
                companionFallback = true
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (meta.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                meta.forEach { chip ->
                    Text(
                        text = chip,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                MaterialTheme.colorScheme.primaryContainer
                                    .copy(alpha = 0.75f)
                            )
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * Library corners (Device / Downloads), shown under the hero card.
 * Device opens the current section on a screen in the same task
 * (LibraryWindowActivity, no separate Recents entry); Downloads opens the offline Downloads
 * screen. Counts come from the device library and DownloadsStore.
 */
@Composable
private fun LibraryCornersRow(
    deviceCount: Int,
    downloadsCount: Int,
    onOpenDevice: () -> Unit,
    onOpenDownloads: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = glassCardColor(
                    MaterialTheme.colorScheme.secondaryContainer
                )
            ),
            modifier = Modifier
                .weight(1f)
                .clickable { onOpenDevice() }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.PhoneAndroid,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Device",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$deviceCount songs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = glassCardColor(
                    MaterialTheme.colorScheme.secondaryContainer
                )
            ),
            modifier = Modifier
                .weight(1f)
                .clickable { onOpenDownloads() }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Downloads",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$downloadsCount tracks",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
