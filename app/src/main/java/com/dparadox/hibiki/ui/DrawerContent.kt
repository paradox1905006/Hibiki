package com.dparadox.hibiki.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.dparadox.hibiki.data.DesignIdentity
import com.dparadox.hibiki.data.LibraryMode
import com.dparadox.hibiki.data.LibrarySettingsStore
import com.dparadox.hibiki.data.libraryFolderDisplayPath
import com.dparadox.hibiki.data.Playlist
import com.dparadox.hibiki.data.PlaylistStore
import com.dparadox.hibiki.data.Song

/**
 * Content of the library side drawer (swipe from the left edge or the
 * menu button on HomeScreen). Folders, albums, playlists and library sources
 * live here (in that order) so the library screen itself stays clean.
 *
 * Selection callbacks are owned by HomeScreen; this file only reads /
 * writes the same process-wide stores Settings uses
 * ([PlaylistStore], [LibrarySettingsStore]), so persistence keys and
 * existing playlists are untouched.
 */
@Composable
fun HibikiDrawerContent(
    songs: List<Song>,
    listState: LazyListState = rememberLazyListState(),
    favoritesCount: Int,
    recentsCount: Int,
    filter: LibraryFilter,
    selectedPlaylistId: Long?,
    selectedAlbum: String?,
    selectedFolderKey: String? = null,
    onShowAll: () -> Unit,
    onShowFavorites: () -> Unit,
    onShowRecent: () -> Unit,
    onSelectPlaylist: (Long) -> Unit,
    onSelectAlbum: (String) -> Unit,
    onSelectFolder: (String?) -> Unit = {},
    onPlaylistDeleted: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        PlaylistStore.init(context)
        LibrarySettingsStore.init(context)
    }
    val companion = rememberCurrentCompanion()
    val playlists by PlaylistStore.playlists.collectAsState()
    val library by LibrarySettingsStore.settings.collectAsState()

    var showCreatePlaylist by remember { mutableStateOf(false) }
    // Internal / SD sections expand to show their audio folders.
    var internalExpanded by rememberSaveable { mutableStateOf(true) }
    var sdExpanded by rememberSaveable { mutableStateOf(false) }
    var playlistToRename by remember { mutableStateOf<Playlist?>(null) }
    var playlistToDelete by remember { mutableStateOf<Playlist?>(null) }

    // Same SAF folder-picker pattern as SettingsScreen's library section.
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
                // Some providers do not offer persistable grants; the
                // folder still works for this session.
            }
            val updated = (library.folderUris + uri.toString()).distinct()
            LibrarySettingsStore.update(
                context,
                library.copy(mode = LibraryMode.FOLDERS, folderUris = updated)
            )
            Toast.makeText(context, "Folder added to library", Toast.LENGTH_SHORT)
                .show()
        }
    }

    if (showCreatePlaylist) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylist = false },
            onCreate = { name ->
                PlaylistStore.create(name)
                showCreatePlaylist = false
                Toast.makeText(context, "Playlist created", Toast.LENGTH_SHORT)
                    .show()
            }
        )
    }
    playlistToRename?.let { playlist ->
        var name by remember(playlist.id) { mutableStateOf(playlist.name) }
        AlertDialog(
            onDismissRequest = { playlistToRename = null },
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
                        playlistToRename = null
                    },
                    enabled = name.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { playlistToRename = null }) {
                    Text("Cancel")
                }
            }
        )
    }
    playlistToDelete?.let { playlist ->
        AlertDialog(
            onDismissRequest = { playlistToDelete = null },
            title = { Text("Delete playlist?") },
            text = {
                Text(
                    "\"${playlist.name}\" will be deleted. " +
                        "Songs stay in your library."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    PlaylistStore.delete(playlist.id)
                    playlistToDelete = null
                    onPlaylistDeleted(playlist.id)
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { playlistToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Albums derived from the songs currently in the library. Blank
    // album tags group under "Unknown album" (key stays "" so the
    // HomeScreen filter matches those songs exactly).
    val albums = remember(songs) {
        songs.groupBy { it.album }
            .entries
            .sortedWith(
                compareBy<Map.Entry<String, List<Song>>> { it.key.isBlank() }
                    .thenBy { it.key.lowercase() }
            )
    }

    // Folders that contain songs, grouped file-manager style by
    // storage (Internal first, then SD card). Display only: tapping
    // a folder filters the library to that folder's songs; nothing
    // here browses or touches non-music files.
    data class FolderGroup(
        val key: String,
        val name: String,
        val path: String,
        val storage: String,
        val count: Int
    )
    val folderGroups = remember(songs) {
        songs.groupBy { it.folderKey }
            .map { (key, folderSongs) ->
                val first = folderSongs.first()
                FolderGroup(
                    key = key,
                    name = first.folderName.ifBlank { "Music" },
                    path = first.folderPath.ifBlank { first.folderName },
                    storage = first.storage,
                    count = folderSongs.size
                )
            }
            .sortedWith(
                compareBy<FolderGroup> { it.storage != Song.SOURCE_INTERNAL }
                    .thenBy { it.path.lowercase() }
            )
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 12.dp, end = 12.dp, top = 16.dp, bottom = 32.dp
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        item(key = "drawerHeader") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(
                                    alpha = if (
                                        LocalDesignIdentity.current ==
                                            DesignIdentity.BLAZIFY
                                    ) 1f else 0.75f
                                ),
                                MaterialTheme.colorScheme.secondaryContainer.copy(
                                    alpha = if (
                                        LocalDesignIdentity.current ==
                                            DesignIdentity.BLAZIFY
                                    ) 1f else 0.75f
                                )
                            )
                        )
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(18.dp)
                ) {
                    CompanionFace(character = companion, size = 60.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hibiki",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (
                                LocalDesignIdentity.current ==
                                    DesignIdentity.BLAZIFY
                            ) {
                                "Your music, your way"
                            } else {
                                "${companion.name} · ${companion.series}"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                .copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (songs.size == 1) {
                                "1 song · on this device"
                            } else {
                                "${songs.size} songs · on this device"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                .copy(alpha = 0.8f)
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // ---- Library source (top) --------------------------------------
        // First thing in the drawer, so a new user finds it without
        // hunting: All / Internal / SD card / Selected folders.
        // Tapping Internal or SD card selects that storage and
        // expands its audio folders; tapping a folder shows only
        // that folder's songs (checkmark on the selected folder).
        item(key = "sourcesHeader") {
            DrawerSectionHeader(title = "Library source")
        }
        item(key = "sourceAll") {
            NavigationDrawerItem(
                label = { Text("All") },
                icon = {
                    Icon(Icons.Filled.LibraryMusic, contentDescription = null)
                },
                badge = {
                    if (library.mode == LibraryMode.ALL &&
                        selectedFolderKey == null
                    ) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                selected = library.mode == LibraryMode.ALL &&
                    selectedFolderKey == null,
                onClick = {
                    LibrarySettingsStore.update(
                        context, library.copy(mode = LibraryMode.ALL)
                    )
                    onSelectFolder(null)
                },
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
            )
        }
        for (storage in listOf(Song.SOURCE_INTERNAL, Song.SOURCE_SD)) {
            val isInternal = storage == Song.SOURCE_INTERNAL
            val mode = if (isInternal) {
                LibraryMode.INTERNAL
            } else {
                LibraryMode.SD_CARD
            }
            val expanded = if (isInternal) internalExpanded else sdExpanded
            val inStorage = folderGroups.filter { it.storage == storage }
            item(key = "sourceStorage-$storage") {
                NavigationDrawerItem(
                    label = {
                        Text(
                            if (isInternal) "Internal" else "SD card"
                        )
                    },
                    icon = {
                        Icon(
                            if (isInternal) {
                                Icons.Filled.Smartphone
                            } else {
                                Icons.Filled.SdCard
                            },
                            contentDescription = null
                        )
                    },
                    badge = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (inStorage.isNotEmpty()) {
                                Text("${inStorage.sumOf { it.count }}")
                                Spacer(Modifier.width(4.dp))
                            }
                            // Chevron expands/collapses only, so
                            // folders are reachable without switching
                            // the library source; the row itself
                            // selects the storage.
                            IconButton(
                                onClick = {
                                    if (isInternal) {
                                        internalExpanded =
                                            !internalExpanded
                                    } else {
                                        sdExpanded = !sdExpanded
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    if (expanded) {
                                        Icons.Filled.ExpandLess
                                    } else {
                                        Icons.Filled.ExpandMore
                                    },
                                    contentDescription = if (expanded) {
                                        "Collapse folders"
                                    } else {
                                        "Show folders"
                                    }
                                )
                            }
                        }
                    },
                    selected = library.mode == mode,
                    onClick = {
                        if (library.mode != mode) {
                            LibrarySettingsStore.update(
                                context, library.copy(mode = mode)
                            )
                            // A folder filter from the other storage
                            // would trap this list empty.
                            val selected = folderGroups.firstOrNull {
                                it.key == selectedFolderKey
                            }
                            if (selected != null &&
                                selected.storage != storage
                            ) {
                                onSelectFolder(null)
                            }
                            if (isInternal) {
                                internalExpanded = true
                            } else {
                                sdExpanded = true
                            }
                        } else if (isInternal) {
                            internalExpanded = !internalExpanded
                        } else {
                            sdExpanded = !sdExpanded
                        }
                    },
                    modifier = Modifier.padding(
                        NavigationDrawerItemDefaults.ItemPadding
                    )
                )
            }
            if (expanded) {
                if (inStorage.isEmpty()) {
                    item(key = "storageFoldersEmpty-$storage") {
                        Text(
                            text = if (library.mode == mode) {
                                "No song folders here yet."
                            } else {
                                "Tap ${if (isInternal) "Internal" else "SD card"} " +
                                    "to load its folders."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                start = 44.dp, end = 16.dp,
                                top = 4.dp, bottom = 6.dp
                            )
                        )
                    }
                }
                items(inStorage, key = { "songFolder-${it.key}" }) { folder ->
                    val isSelected = selectedFolderKey == folder.key &&
                        selectedPlaylistId == null && selectedAlbum == null
                    NavigationDrawerItem(
                        label = {
                            Column {
                                Text(
                                    text = folder.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = folder.path,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme
                                        .onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        icon = {
                            if (isSelected) {
                                // Material 3 checkmark on the
                                // selected folder.
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(
                                            androidx.compose.foundation
                                                .shape.CircleShape
                                        )
                                        .background(
                                            MaterialTheme.colorScheme.primary
                                        )
                                ) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Selected folder",
                                        tint = MaterialTheme.colorScheme
                                            .onPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                Icon(
                                    Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        badge = { Text("${folder.count}") },
                        selected = isSelected,
                        onClick = {
                            // Tap again to clear back to the whole
                            // storage.
                            onSelectFolder(
                                if (isSelected) null else folder.key
                            )
                        },
                        modifier = Modifier.padding(
                            start = 28.dp, end = 12.dp
                        )
                    )
                }
            }
        }
        item(key = "sourceFolders") {
            NavigationDrawerItem(
                label = { Text("Selected folders only") },
                icon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                badge = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (library.folderUris.isNotEmpty()) {
                            Text("${library.folderUris.size}")
                            Spacer(Modifier.width(4.dp))
                        }
                        if (library.mode == LibraryMode.FOLDERS) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                selected = library.mode == LibraryMode.FOLDERS,
                onClick = {
                    LibrarySettingsStore.update(
                        context, library.copy(mode = LibraryMode.FOLDERS)
                    )
                    onSelectFolder(null)
                },
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
            )
        }
        items(library.folderUris, key = { "folder-$it" }) { uriString ->
            val name = remember(uriString) {
                try {
                    DocumentFile.fromTreeUri(context, Uri.parse(uriString))
                        ?.name ?: uriString
                } catch (e: Exception) {
                    uriString
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 4.dp)
            ) {
                Icon(
                    Icons.Filled.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = libraryFolderDisplayPath(uriString),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = {
                    try {
                        context.contentResolver.releasePersistableUriPermission(
                            Uri.parse(uriString),
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (e: Exception) { /* not persisted */ }
                    LibrarySettingsStore.update(
                        context,
                        library.copy(
                            folderUris = library.folderUris
                                .filter { it != uriString }
                        )
                    )
                }) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Remove folder"
                    )
                }
            }
        }
        item(key = "addFolder") {
            Button(
                onClick = { folderPicker.launch(null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    Icons.Filled.CreateNewFolder,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Add folder")
            }
            if (library.folderUris.isNotEmpty()) {
                TextButton(
                    onClick = {
                        library.folderUris.forEach { uriString ->
                            try {
                                context.contentResolver
                                    .releasePersistableUriPermission(
                                        Uri.parse(uriString),
                                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    )
                            } catch (e: Exception) { /* not persisted */ }
                        }
                        LibrarySettingsStore.update(
                            context,
                            library.copy(
                                mode = LibraryMode.ALL,
                                folderUris = emptyList()
                            )
                        )
                        Toast.makeText(
                            context, "Folder selection cleared",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Text("Clear folder selection")
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Only songs from the selected source appear in " +
                    "your library. \"All\" groups Internal, SD card and " +
                    "folders with section chips above the song list.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
        // ---- Shortcuts -------------------------------------------------
        item(key = "shortcutAll") {
            NavigationDrawerItem(
                label = { Text("All songs") },
                icon = {
                    Icon(Icons.Filled.LibraryMusic, contentDescription = null)
                },
                badge = { Text("${songs.size}") },
                selected = selectedPlaylistId == null && selectedAlbum == null &&
                    selectedFolderKey == null &&
                    filter == LibraryFilter.ALL,
                onClick = onShowAll,
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
            )
        }
        item(key = "shortcutFavorites") {
            NavigationDrawerItem(
                label = { Text("Favorites") },
                icon = { Icon(Icons.Filled.Favorite, contentDescription = null) },
                badge = { Text("$favoritesCount") },
                selected = selectedPlaylistId == null && selectedAlbum == null &&
                    selectedFolderKey == null &&
                    filter == LibraryFilter.FAVORITES,
                onClick = onShowFavorites,
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
            )
        }
        item(key = "shortcutRecent") {
            NavigationDrawerItem(
                label = { Text("Recent") },
                icon = { Icon(Icons.Filled.History, contentDescription = null) },
                badge = { Text("$recentsCount") },
                selected = selectedPlaylistId == null && selectedAlbum == null &&
                    selectedFolderKey == null &&
                    filter == LibraryFilter.RECENT,
                onClick = onShowRecent,
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
            )
        }

        // ---- Albums ----------------------------------------------------
        item(key = "albumsHeader") {
            DrawerSectionHeader(title = "Albums")
        }
        if (albums.isEmpty()) {
            item(key = "albumsEmpty") {
                Text(
                    text = "No albums yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }
        items(albums, key = { "album-${it.key}" }) { (album, albumSongs) ->
            NavigationDrawerItem(
                label = {
                    Text(
                        text = album.ifBlank { "Unknown album" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                icon = {
                    AlbumArt(
                        song = albumSongs.firstOrNull(),
                        size = 40.dp,
                        cornerRadius = 10.dp
                    )
                },
                badge = { Text("${albumSongs.size}") },
                selected = selectedAlbum == album && selectedPlaylistId == null &&
                    selectedFolderKey == null,
                onClick = { onSelectAlbum(album) },
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
            )
        }

        // ---- Playlists -------------------------------------------------
        item(key = "playlistsHeader") {
            DrawerSectionHeader(
                title = "Playlists",
                actionLabel = "New",
                onAction = { showCreatePlaylist = true }
            )
        }
        if (playlists.isEmpty()) {
            item(key = "playlistsEmpty") {
                Text(
                    text = "No playlists yet. Tap New, or add songs from " +
                        "a song's three-dot menu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }
        items(playlists, key = { "playlist-${it.id}" }) { playlist ->
            var menuOpen by remember(playlist.id) { mutableStateOf(false) }
            NavigationDrawerItem(
                label = {
                    Text(
                        text = playlist.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                icon = {
                    Icon(Icons.Filled.QueueMusic, contentDescription = null)
                },
                badge = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${playlist.entries.size}")
                        Box {
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = "Playlist options",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            HibikiPopupMenu(
                                expanded = menuOpen,
                                onDismiss = { menuOpen = false },
                                header = {
                                    // Playlist name + song count, so
                                    // Rename / Delete clearly belong
                                    // to this playlist.
                                    Column(
                                        modifier = Modifier.padding(
                                            horizontal = 18.dp,
                                            vertical = 14.dp
                                        )
                                    ) {
                                        Row(
                                            verticalAlignment =
                                                Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Filled.QueueMusic,
                                                contentDescription = null,
                                                tint = MaterialTheme
                                                    .colorScheme.primary,
                                                modifier = Modifier
                                                    .size(22.dp)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = playlist.name,
                                                style = MaterialTheme
                                                    .typography.titleMedium,
                                                fontWeight =
                                                    FontWeight.Bold,
                                                maxLines = 1,
                                                overflow =
                                                    TextOverflow.Ellipsis,
                                                modifier =
                                                    Modifier.weight(1f)
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = if (
                                                playlist.entries.size == 1
                                            ) {
                                                "1 song"
                                            } else {
                                                "${playlist.entries.size} songs"
                                            },
                                            style = MaterialTheme
                                                .typography.bodySmall,
                                            color = MaterialTheme
                                                .colorScheme
                                                .onSurfaceVariant
                                        )
                                    }
                                },
                                items = listOf(
                                    HibikiMenuItem("Rename",
                                        Icons.Filled.Edit) {
                                        playlistToRename = playlist
                                    },
                                    HibikiMenuItem(
                                        "Delete",
                                        Icons.Filled.Delete,
                                        destructive = true
                                    ) {
                                        playlistToDelete = playlist
                                    }
                                )
                            )
                        }
                    }
                },
                selected = playlist.id == selectedPlaylistId,
                onClick = { onSelectPlaylist(playlist.id) },
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
            )
        }


    }
}

@Composable
private fun DrawerSectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column {
        Spacer(Modifier.height(14.dp))
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(actionLabel)
                }
            }
        }
    }
}
