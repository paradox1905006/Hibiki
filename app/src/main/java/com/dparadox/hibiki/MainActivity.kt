package com.dparadox.hibiki

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dparadox.hibiki.audio.EqualizerManager
import com.dparadox.hibiki.data.HibikiPrefs
import com.dparadox.hibiki.data.MusicRepository
import com.dparadox.hibiki.data.Song
import com.dparadox.hibiki.data.CompanionStore
import com.dparadox.hibiki.data.WaifuThemeStore
import com.dparadox.hibiki.data.LibrarySettingsStore
import com.dparadox.hibiki.data.PlaylistStore
import com.dparadox.hibiki.data.UpdateChecker
import com.dparadox.hibiki.data.ThemeSettingsStore
import com.dparadox.hibiki.data.VisualizerSettingsStore
import com.dparadox.hibiki.data.LyricsRepository
import com.dparadox.hibiki.player.FloatingVisualizer
import com.dparadox.hibiki.player.HibikiWidgets
import com.dparadox.hibiki.player.PlayerController
import com.dparadox.hibiki.ui.AlbumArt
import com.dparadox.hibiki.ui.EqualizerScreen
import com.dparadox.hibiki.ui.HibikiTheme
import com.dparadox.hibiki.ui.HomeScreen
import com.dparadox.hibiki.ui.LibraryFilter
import com.dparadox.hibiki.ui.AddToPlaylistDialog
import com.dparadox.hibiki.ui.BottomWaveVisualizer
import com.dparadox.hibiki.ui.NowPlayingScreen
import com.dparadox.hibiki.ui.HIBIKI_TERMS_VERSION
import com.dparadox.hibiki.ui.SettingsScreen
import com.dparadox.hibiki.ui.TermsScreen
import com.dparadox.hibiki.ui.OnboardingScreen
import android.content.Intent
import android.net.Uri
import com.dparadox.hibiki.ui.CompanionCharacter
import com.dparadox.hibiki.ui.LocalWaifuTheme
import com.dparadox.hibiki.ui.logoResFor
import com.dparadox.hibiki.ui.rememberCurrentCompanion
import com.dparadox.hibiki.ui.liquidGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class HibikiTab { LIBRARY, EQUALIZER }

/**
 * Process-wide library cache. Closing/re-entering Hibiki while the
 * process is alive (back-exit, task swipe that keeps the playback
 * service, activity recreation) must NOT rescan: the cached list
 * is shown instantly and only manual refresh / a Settings source
 * change rescans. A real process death clears this, so the next
 * cold start scans once - there is no list to show otherwise.
 */
private object LibraryCache {
    var songs: List<Song> = emptyList()
    var settings: com.dparadox.hibiki.data.LibrarySettings? = null
    var loadedAtMs: Long = 0L

    /**
     * Load the disk-persisted library before first composition so
     * a cold start (process killed in background, 5-10 min away,
     * task swipe) shows the cached list instantly and NEVER
     * auto-rescans. Only a never-scanned install (no cache file)
     * scans once to build the cache.
     */
    fun loadFromDisk(context: android.content.Context) {
        if (loadedAtMs != 0L) return
        val cached = HibikiPrefs(context).loadLibraryCache() ?: return
        songs = cached.songs
        settings = cached.settings
        loadedAtMs = cached.loadedAtMs
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        EqualizerManager.init(this)
        ThemeSettingsStore.init(this)
        VisualizerSettingsStore.init(this)
        LibrarySettingsStore.init(this)
        CompanionStore.init(this)
        WaifuThemeStore.init(this)
        PlaylistStore.init(this)
        LibraryCache.loadFromDisk(this)
        FloatingVisualizer.init(this)
        // GitHub update check: keep the 3-hour alarm armed and check
        // now if the last check is older than 3 hours.
        UpdateChecker.schedule(this)
        UpdateChecker.checkInBackground(this)
        setContent {
            val theme by ThemeSettingsStore.settings.collectAsState()
            val waifu by WaifuThemeStore.state.collectAsState()
            // Auto companion: waifu theme follows the rotating character.
            val companion = rememberCurrentCompanion()
            HibikiTheme(
                mode = theme.mode,
                liquidGlass = theme.liquidGlass,
                waifuChoice = if (waifu.enabled) companion.choice else null
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().then(
                            if (theme.liquidGlass) {
                                Modifier.background(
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
                            } else Modifier
                        )
                    ) {
                        if (waifu.enabled && waifu.backgroundOpacity > 0f) {
                            Crossfade(
                                targetState = companion.poseRes,
                                label = "waifuBackground"
                            ) { poseRes ->
                                Image(
                                    painter = painterResource(poseRes),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alpha = waifu.backgroundOpacity,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        HibikiApp(companion)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Hibiki is visible: hide the floating overlay so it doesn't
        // double up with the in-app bottom visualizer. Started/stopped
        // (not resumed/paused) so dialogs and multi-window focus loss
        // don't pop the overlay over the still-visible app.
        FloatingVisualizer.setAppForeground(true)
    }

    override fun onResume() {
        super.onResume()
        // User may have just granted "Display over other apps".
        // refresh() respects foreground state, so this won't show the
        // overlay while Hibiki itself is on screen.
        FloatingVisualizer.refresh()
    }

    override fun onStop() {
        // User left Hibiki (home / other app / screen off): the overlay
        // may now show over other apps while music keeps playing.
        FloatingVisualizer.setAppForeground(false)
        super.onStop()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HibikiApp(companion: CompanionCharacter) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { HibikiPrefs(context) }
    val controller = remember { PlayerController(context) }

    var songs by remember { mutableStateOf(LibraryCache.songs) }
    var isRefreshingLibrary by remember { mutableStateOf(false) }
    var pendingLibraryReload by remember { mutableStateOf(false) }
    var pendingLibraryAnnounce by remember { mutableStateOf(false) }
    var libraryScanSettings by remember {
        mutableStateOf<com.dparadox.hibiki.data.LibrarySettings?>(null)
    }
    var lastLibraryScanSettings by remember {
        mutableStateOf(LibraryCache.settings)
    }
    var lastLibraryScanAtMs by remember {
        mutableStateOf(LibraryCache.loadedAtMs)
    }
    var favorites by remember { mutableStateOf(prefs.favorites()) }
    var recents by remember { mutableStateOf(prefs.recents()) }
    var tab by remember { mutableStateOf(HibikiTab.LIBRARY) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showEqUnsavedDialog by remember { mutableStateOf(false) }
    // Where the user was heading when the unsaved-EQ dialog
    // intercepted them (Library tab, Settings, or Now Playing via
    // the mini-player); run after Save/Discard, dropped on dismiss.
    var pendingEqExit by remember {
        mutableStateOf<(() -> Unit)?>(null)
    }
    // Library scroll + filter context live here, above navigation:
    // AnimatedContent disposes HomeScreen while Now Playing /
    // Settings / Equalizer show, so hoisting keeps the exact list
    // position (and search/filter/selection) for the return trip,
    // including mini-player tap -> Now Playing -> back.
    val homeListState = remember { LazyListState() }
    val playlistListState = remember { LazyListState() }
    val drawerListState = remember { LazyListState() }
    val homeQueryState = remember { mutableStateOf("") }
    val homeFilterState = remember { mutableStateOf(LibraryFilter.ALL) }
    val homeSourceFilterState = remember { mutableStateOf<String?>(null) }
    val homeSelectedPlaylistIdState =
        remember { mutableStateOf<Long?>(null) }
    val homeSelectedAlbumState = remember { mutableStateOf<String?>(null) }
    val homeSelectedFolderKeyState =
        remember { mutableStateOf(prefs.selectedFolderKey()) }
    var lastBackPressMs by remember { mutableStateOf(0L) }
    var termsAccepted by remember {
        mutableStateOf(prefs.acceptedTermsVersion() >= HIBIKI_TERMS_VERSION)
    }
    var onboardingDone by remember {
        mutableStateOf(prefs.onboardingDone())
    }
    var permissionSkipped by remember {
        mutableStateOf(prefs.permissionSkipped())
    }
    // Persist the folder filter so "only this folder" survives
    // process death, until the user clears/changes it.
    val selectedFolderKey by homeSelectedFolderKeyState
    LaunchedEffect(selectedFolderKey) {
        prefs.setSelectedFolderKey(selectedFolderKey)
    }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val librarySettings by LibrarySettingsStore.settings.collectAsState()
    var showAddCurrentToPlaylist by remember { mutableStateOf(false) }

    /**
     * Rescan the library from MediaStore / chosen folders and drop
     * everything pointing at deleted files: stale song rows,
     * favorites/recents counts and playlist entries. Runs once on
     * first start, on manual pull-to-refresh / refresh buttons, and
     * when the user changes library source/folders in Settings.
     * Never auto-runs on resume/re-enter. [announce] shows the
     * resulting count (manual only).
     */
    fun reloadLibrary(
        announce: Boolean = false,
        force: Boolean = false,
        settingsOverride: com.dparadox.hibiki.data.LibrarySettings? = null
    ) {
        if (announce) {
            // Manual refresh also drops cached local lyrics, so an
            // externally added/edited/removed .lrc sidecar is seen
            // on the next lyrics open instead of the stale copy.
            LyricsRepository.invalidateLocalCache()
        }
        if (isRefreshingLibrary) {
            // Refresh is fine, but duplicate auto-refresh triggers
            // (start + resume + settings effect firing together)
            // must not stack scans. Only queue another pass when
            // the user asked manually or the source actually
            // changed during the scan. The current list and the
            // playing queue stay untouched while a scan runs.
            if (librarySettings != libraryScanSettings) {
                pendingLibraryReload = true
                if (announce) pendingLibraryAnnounce = true
            } else if (announce) {
                // Same-source scan already running: attach the
                // announcement to it instead of a second full scan.
                pendingLibraryAnnounce = true
            }
            return
        }
        if (!force && !announce && lastLibraryScanAtMs > 0L &&
            librarySettings == lastLibraryScanSettings &&
            System.currentTimeMillis() - lastLibraryScanAtMs < 3_000L
        ) {
            // Same-source auto-refresh burst on re-enter: the scan
            // that just finished already removed missing songs.
            return
        }
        // Snapshot: prune decisions must use the settings this load
        // actually used, not whatever is selected after the await.
        val settingsSnapshot = settingsOverride ?: librarySettings
        // Set synchronously, before launching: previously this was
        // set inside the coroutine, so back-to-back triggers all
        // passed the guard and ran overlapping scans that kept
        // replacing the list (and re-pruning) under the user.
        isRefreshingLibrary = true
        libraryScanSettings = settingsSnapshot
        scope.launch {
            try {
                val scan = MusicRepository.loadSongs(
                    context, settingsSnapshot
                )
                if (!scan.authoritative) {
                    // Partial/failed scan: keep old list, disk
                    // cache, favorites and playlists untouched.
                    if (announce) Toast.makeText(
                        context, "Library refresh failed",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }
                val fresh = scan.songs
                // Old list stayed visible for the whole scan; only
                // now are missing songs removed from it. Playback
                // and the queue are never touched by a refresh.
                songs = fresh
                lastLibraryScanSettings = settingsSnapshot
                lastLibraryScanAtMs = System.currentTimeMillis()
                LibraryCache.songs = fresh
                LibraryCache.settings = settingsSnapshot
                LibraryCache.loadedAtMs = lastLibraryScanAtMs
                // Persist for cold start: no auto-rescan ever again
                // until the user manually refreshes.
                withContext(Dispatchers.IO) {
                    prefs.saveLibraryCache(
                        fresh, settingsSnapshot, lastLibraryScanAtMs
                    )
                }
                // Playlist stale entries: probe existence on IO in
                // every mode (not only ALL / not playing, which
                // left deleted entries forever). Favorites/recents
                // ID pruning only after an authoritative ALL scan
                // that actually found songs, so a temporary empty
                // scan (SD ejected / provider error) cannot wipe
                // them.
                withContext(Dispatchers.IO) {
                    // SD counts as available if this scan saw SD
                    // songs OR a removable volume is mounted (so
                    // internal-only users still get stale pruning,
                    // while an ejected card protects SD entries).
                    val sdAvailable = fresh.any {
                        it.storage == com.dparadox.hibiki.data.Song.SOURCE_SD
                    } || try {
                        val sm = context.getSystemService(
                            android.content.Context.STORAGE_SERVICE
                        ) as android.os.storage.StorageManager
                        sm.storageVolumes.any {
                            it.isRemovable &&
                                it.state == android.os.Environment.MEDIA_MOUNTED
                        }
                    } catch (e: Exception) {
                        false
                    }
                    PlaylistStore.pruneMissing(
                        context, fresh.map { it.uri.toString() }.toSet(),
                        sdAvailable = sdAvailable
                    )
                    // Favorites/recents may include SD songs: only
                    // prune when SD is visible in this scan, or a
                    // temporarily ejected card would wipe them even
                    // though internal songs keep the scan non-empty.
                    // (Mounted-but-empty SD still prunes, above.)
                    if (settingsSnapshot.mode ==
                        com.dparadox.hibiki.data.LibraryMode.ALL &&
                        fresh.isNotEmpty() && sdAvailable
                    ) {
                        prefs.pruneMissingSongs(fresh.map { it.id }.toSet())
                    }
                }
                favorites = prefs.favorites()
                recents = prefs.recents()
                if (announce) {
                    Toast.makeText(
                        context,
                        if (fresh.size == 1) {
                            "Library refreshed: 1 song"
                        } else {
                            "Library refreshed: ${fresh.size} songs"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // A bad MediaStore column/provider must not crash
                // the app on refresh; keep the previous library.
                if (announce) {
                    Toast.makeText(
                        context, "Library refresh failed",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } finally {
                isRefreshingLibrary = false
                libraryScanSettings = null
                if (!pendingLibraryReload && pendingLibraryAnnounce) {
                    pendingLibraryAnnounce = false
                    Toast.makeText(
                        context,
                        "Library refreshed: ${songs.size} songs",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                if (pendingLibraryReload) {
                    val announceAgain = pendingLibraryAnnounce
                    pendingLibraryReload = false
                    pendingLibraryAnnounce = false
                    reloadLibrary(announce = announceAgain, force = true)
                }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasAudioPermission = result[audioPermission] == true ||
            ContextCompat.checkSelfPermission(context, audioPermission) ==
            PackageManager.PERMISSION_GRANTED
        // First grant with no cache ever: one scan to build it.
        // Re-grant with a cache present must not auto-refresh.
        if (hasAudioPermission && LibraryCache.loadedAtMs == 0L) {
            reloadLibrary()
        }
        if (hasAudioPermission) {
            prefs.setPermissionSkipped(false)
            permissionSkipped = false
            if (!onboardingDone) {
                // "Allow all audio" on the first-install screen.
                prefs.setOnboardingDone(true)
                onboardingDone = true
            }
        }
    }
    // First-install "Choose a folder": SAF grant, no audio
    // permission needed; only that folder's songs appear.
    val onboardingFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
                // Some providers do not offer persistable grants;
                // the folder still works for this session.
            }
            val chosen = librarySettings.copy(
                mode = com.dparadox.hibiki.data.LibraryMode.FOLDERS,
                folderUris = (librarySettings.folderUris + uri.toString()).distinct()
            )
            LibrarySettingsStore.update(context, chosen)
            prefs.setOnboardingDone(true)
            onboardingDone = true
            // Explicit snapshot: the settings state has not
            // recomposed yet, so a plain reload would scan the
            // old source.
            reloadLibrary(force = true, settingsOverride = chosen)
        }
    }

    LaunchedEffect(termsAccepted, onboardingDone) {
        controller.connect()
        if (!termsAccepted || !onboardingDone) return@LaunchedEffect
        if (hasAudioPermission ||
            librarySettings.mode ==
            com.dparadox.hibiki.data.LibraryMode.FOLDERS
        ) {
            // Auto-refresh FULLY OFF: any cached library (memory
            // or disk) is shown as-is on cold start / re-enter,
            // even after process death. Scan only when no cache
            // has ever been built (first install / cleared data).
            // Manual pull/button refresh and a Settings source
            // change the user makes are the only rescans.
            if (LibraryCache.loadedAtMs == 0L) {
                reloadLibrary()
            }
            if (hasAudioPermission &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS)
                )
            }
        } else if (!permissionSkipped) {
            val wanted = mutableListOf(audioPermission)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                wanted.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            permissionLauncher.launch(wanted.toTypedArray())
        }
    }
    // Permission granted in system settings while backgrounded:
    // if the library was never loaded, load it once on return.
    // Guarded by loadedAtMs, so this can never become an
    // auto-refresh on ordinary resume/re-enter.
    LaunchedEffect(hasAudioPermission, termsAccepted) {
        if (hasAudioPermission && permissionSkipped) {
            prefs.setPermissionSkipped(false)
            permissionSkipped = false
        }
        if (hasAudioPermission && termsAccepted &&
            LibraryCache.loadedAtMs == 0L
        ) {
            reloadLibrary()
        }
    }
    DisposableEffect(Unit) {
        onDispose { controller.release() }
    }

    val playerState by controller.state.collectAsState()
    val currentSong = remember(
        songs, playerState.currentSongId, playerState.title,
        playerState.artist, playerState.album, playerState.currentUri,
        playerState.durationMs
    ) {
        songs.firstOrNull { it.id == playerState.currentSongId }
            // Refresh may have removed the playing song from the
            // list (deleted folder / source change): keep the
            // mini-player and controls alive from queue metadata
            // instead of vanishing mid-playback. If the file is
            // truly gone, playback itself will error/skip in the
            // service, which is a separate matter.
            ?: playerState.currentSongId?.let { id ->
                val uri = playerState.currentUri ?: return@let null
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
    LaunchedEffect(playerState.currentSongId) {
        recents = prefs.recents()
    }
    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
    // Leaving the Equalizer with unsaved Custom edits asks
    // Save/Discard first, whichever door the user takes: bottom
    // nav, the Settings gear, or the mini-player. The pending
    // destination runs only after they choose.
    fun guardEqExit(destination: () -> Unit) {
        if (tab == HibikiTab.EQUALIZER && !showNowPlaying &&
            !showSettings &&
            EqualizerManager.state.value.hasUnsavedCustom
        ) {
            pendingEqExit = destination
            showEqUnsavedDialog = true
        } else {
            destination()
        }
    }
    fun toggleFavorite(song: Song) {
        val next = song.id !in favorites
        prefs.setFavorite(song.id, next)
        favorites = prefs.favorites()
        // Widget heart must not stay stale after an in-app toggle.
        HibikiWidgets.refreshAll(context)
    }

    // Favorites can change outside this screen while Hibiki is in
    // the background (the Main widget heart button writes the same
    // prefs), so reload them every time the app resumes instead of
    // showing the stale in-memory set until the next library load.
    DisposableEffect(Unit) {
        val lifecycle = (context as? ComponentActivity)?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                favorites = prefs.favorites()
                // Permission may have been granted/revoked in
                // system settings while Hibiki was backgrounded.
                hasAudioPermission =
                    ContextCompat.checkSelfPermission(
                        context, audioPermission
                    ) == PackageManager.PERMISSION_GRANTED
                // QS / notification controls must keep working
                // after backgrounding: reconnect if the controller
                // dropped, restoring the persisted queue paused if
                // the service lost it.
                controller.ensureConnected()
                // NO auto-refresh on resume/re-enter (user request):
                // backgrounding and coming back must never rescan
                // the library. Deleted/added songs are picked up
                // only by manual pull-to-refresh / refresh button
                // (or a library-source change in Settings).
            }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }

    // Reload only when the user actually changes the library
    // source/folders in Settings - not on first composition and
    // never on resume/re-enter.
    var previousLibrarySettings by remember {
        mutableStateOf<com.dparadox.hibiki.data.LibrarySettings?>(
            LibraryCache.settings
        )
    }
    LaunchedEffect(librarySettings) {
        val previous = previousLibrarySettings
        previousLibrarySettings = librarySettings
        val effectiveChange = previous != null &&
            (previous.mode != librarySettings.mode ||
                // ALL includes chosen SAF folders in its scan, so
                // removing/adding a folder in ALL mode must reload
                // too (previously only FOLDERS mode did, leaving
                // removed-folder songs in the list).
                ((previous.mode ==
                    com.dparadox.hibiki.data.LibraryMode.FOLDERS ||
                    previous.mode ==
                    com.dparadox.hibiki.data.LibraryMode.ALL ||
                    librarySettings.mode ==
                    com.dparadox.hibiki.data.LibraryMode.FOLDERS ||
                    librarySettings.mode ==
                    com.dparadox.hibiki.data.LibraryMode.ALL) &&
                    previous.folderUris != librarySettings.folderUris))
        if (effectiveChange && termsAccepted && onboardingDone &&
            !hasAudioPermission &&
            librarySettings.mode !=
            com.dparadox.hibiki.data.LibraryMode.FOLDERS
        ) {
            // Skipped / folder-only user chose All, Internal or
            // SD: that needs audio permission, so ask for it
            // instead of leaving an empty library with no way in.
            val wanted = mutableListOf(audioPermission)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                wanted.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            permissionLauncher.launch(wanted.toTypedArray())
        } else if (effectiveChange && termsAccepted && onboardingDone &&
            (hasAudioPermission ||
                librarySettings.mode ==
                com.dparadox.hibiki.data.LibraryMode.FOLDERS)
        ) {
            reloadLibrary()
        } else if (previous != null && !effectiveChange) {
            // Non-effective edit (e.g. folder list while in
            // Internal/SD-only mode): keep cache markers in sync,
            // never rescan.
            LibraryCache.settings = librarySettings
            lastLibraryScanSettings = librarySettings
        }
    }
    if (showAddCurrentToPlaylist && currentSong != null) {
        AddToPlaylistDialog(
            song = currentSong,
            onDismiss = { showAddCurrentToPlaylist = false },
            onPicked = { message -> toast(message) }
        )
    }

    // Back behavior: Now Playing / Settings / Equalizer -> music list
    // first; on the list, first back hints, second within 2s exits.
    BackHandler {
        when {
            !termsAccepted || !onboardingDone ->
                (context as? android.app.Activity)?.finish()
            showNowPlaying -> showNowPlaying = false
            showSettings -> {
                showSettings = false
                tab = HibikiTab.LIBRARY
            }
            tab != HibikiTab.LIBRARY -> tab = HibikiTab.LIBRARY
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressMs < 2000L) {
                    (context as? android.app.Activity)?.finish()
                } else {
                    lastBackPressMs = now
                    toast("Press back once more to exit")
                }
            }
        }
    }

    if (!termsAccepted) {
        TermsScreen(
            onAccept = {
                prefs.setAcceptedTermsVersion(HIBIKI_TERMS_VERSION)
                termsAccepted = true
            }
        )
        return
    }

    if (!onboardingDone) {
        OnboardingScreen(
            onChooseFolder = { onboardingFolderPicker.launch(null) },
            onAllowAllAudio = {
                LibrarySettingsStore.update(
                    context,
                    librarySettings.copy(
                        mode = com.dparadox.hibiki.data.LibraryMode.ALL
                    )
                )
                val wanted = mutableListOf(audioPermission)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    wanted.add(Manifest.permission.POST_NOTIFICATIONS)
                }
                permissionLauncher.launch(wanted.toTypedArray())
            },
            onSkip = {
                prefs.setOnboardingDone(true)
                onboardingDone = true
                prefs.setPermissionSkipped(true)
                permissionSkipped = true
            }
        )
        return
    }

    // Folder-only libraries need no audio permission, and a user
    // who skipped onboarding enters the app (empty library, with
    // the side menu / Settings to choose a source later) instead
    // of being trapped on the permission screen.
    val folderOnlyLibrary = librarySettings.mode ==
        com.dparadox.hibiki.data.LibraryMode.FOLDERS &&
        librarySettings.folderUris.isNotEmpty()
    if (!hasAudioPermission && !folderOnlyLibrary &&
        !permissionSkipped
    ) {
        PermissionScreen(
            onGrant = {
                val wanted = mutableListOf(audioPermission)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    wanted.add(Manifest.permission.POST_NOTIFICATIONS)
                }
                permissionLauncher.launch(wanted.toTypedArray())
            },
            onChooseFolder = { onboardingFolderPicker.launch(null) },
            onSkip = {
                prefs.setPermissionSkipped(true)
                permissionSkipped = true
            }
        )
        return
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            if (!showNowPlaying && !showSettings) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent
                    ),
                    title = {
                        Row(
                            verticalAlignment =
                                androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            // In-app logo follows the selected
                            // character (waifu theme); default logo
                            // otherwise. Launcher icon stays default
                            // (activity-alias icon swaps can break
                            // home-screen shortcuts).
                            if (LocalWaifuTheme.current) {
                                // Per-character headphone logo for the
                                // companion already resolved for the
                                // theme/background above.
                                Image(
                                    painter = painterResource(
                                        logoResFor(companion)
                                    ),
                                    contentDescription = "Hibiki logo",
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(
                                            androidx.compose.foundation
                                                .shape.RoundedCornerShape(12.dp)
                                        )
                                )
                            } else {
                                Image(
                                    painter = painterResource(
                                        R.drawable.hibiki_logo
                                    ),
                                    contentDescription = "Hibiki logo",
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(
                                            androidx.compose.foundation
                                                .shape.CircleShape
                                        )
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Hibiki",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "響き · let it resonate",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            guardEqExit { showSettings = true }
                        }) {
                            Icon(
                                Icons.Filled.Settings,
                                contentDescription = "Settings"
                            )
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (!showNowPlaying && !showSettings) {
                Column {
                    AnimatedVisibility(
                        visible = currentSong != null,
                        enter = slideInVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessLow
                            ),
                            initialOffsetY = { it }
                        ) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                    ) {
                        currentSong?.let { song ->
                            MiniPlayer(
                                song = song,
                                isPlaying = playerState.isPlaying,
                                positionMs = playerState.positionMs,
                                durationMs = playerState.durationMs,
                                onOpen = {
                                    guardEqExit { showNowPlaying = true }
                                },
                                onTogglePlayPause = { controller.togglePlayPause() },
                                onNext = { controller.next() }
                            )
                        }
                    }
                    NavigationBar(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent
                    ) {
                        NavigationBarItem(
                            selected = tab == HibikiTab.LIBRARY,
                            onClick = {
                                guardEqExit { tab = HibikiTab.LIBRARY }
                            },
                            icon = {
                                Icon(Icons.Filled.LibraryMusic, contentDescription = "Library")
                            },
                            label = { Text("Library") }
                        )
                        NavigationBarItem(
                            selected = tab == HibikiTab.EQUALIZER,
                            onClick = { tab = HibikiTab.EQUALIZER },
                            icon = {
                                Icon(Icons.Filled.GraphicEq, contentDescription = "Equalizer")
                            },
                            label = { Text("Equalizer") }
                        )
                    }
                }
            }
        }
    ) { padding ->
        if (showEqUnsavedDialog) {
            AlertDialog(
                // Dismissing keeps editing and drops the destination.
                onDismissRequest = {
                    showEqUnsavedDialog = false
                    pendingEqExit = null
                },
                title = { Text("Save Custom preset?") },
                text = {
                    Text(
                        "You changed the equalizer. Save these bands " +
                            "and effects as your Custom preset, or " +
                            "discard them and go back to the previous " +
                            "preset?"
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        EqualizerManager.saveUnsavedCustom()
                        showEqUnsavedDialog = false
                        val destination = pendingEqExit
                        pendingEqExit = null
                        if (destination != null) destination()
                        else tab = HibikiTab.LIBRARY
                    }) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        EqualizerManager.discardUnsavedCustom()
                        showEqUnsavedDialog = false
                        val destination = pendingEqExit
                        pendingEqExit = null
                        if (destination != null) destination()
                        else tab = HibikiTab.LIBRARY
                    }) { Text("Discard") }
                }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (showSettings) {
                SettingsScreen(
                    onClose = {
                        showSettings = false
                        tab = HibikiTab.LIBRARY
                    }
                )
            } else AnimatedContent(
                targetState = showNowPlaying,
                transitionSpec = {
                    if (targetState) {
                        (slideInVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessLow
                            ),
                            initialOffsetY = { it / 3 }
                        ) + fadeIn()) togetherWith fadeOut()
                    } else {
                        fadeIn() togetherWith
                            (slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut())
                    }
                },
                label = "playerTransition"
            ) { nowPlaying ->
                if (nowPlaying) {
                    NowPlayingScreen(
                        song = currentSong,
                        playerState = playerState,
                        isFavorite = currentSong?.id in favorites,
                        onToggleFavorite = {
                            currentSong?.let { song ->
                                val next = song.id !in favorites
                                prefs.setFavorite(song.id, next)
                                favorites = prefs.favorites()
                                HibikiWidgets.refreshAll(context)
                            }
                        },
                        onTogglePlayPause = { controller.togglePlayPause() },
                        onNext = { controller.next() },
                        onPrevious = { controller.previous() },
                        onSeek = { controller.seekTo(it) },
                        onToggleShuffle = { controller.toggleShuffle() },
                        onCycleRepeat = { controller.cycleRepeat() },
                        onOpenEqualizer = {
                            showNowPlaying = false
                            tab = HibikiTab.EQUALIZER
                        },
                        onClose = { showNowPlaying = false },
                        onSeekBy = { controller.seekBy(it) },
                        onPlayNextCurrent = {
                            currentSong?.let {
                                controller.playNext(it)
                                toast("Will play next")
                            }
                        },
                        onAddCurrentToQueue = {
                            currentSong?.let {
                                controller.addToQueue(it)
                                toast("Added to queue")
                            }
                        },
                        onJumpToQueue = { controller.jumpToQueueIndex(it) },
                        onRemoveFromQueue = { controller.removeQueueIndex(it) },
                        onAddCurrentToPlaylist = {
                            showAddCurrentToPlaylist = true
                        },
                        onSetSleepTimer = { minutes ->
                            controller.setSleepTimer(minutes)
                            toast(
                                if (minutes == null) "Sleep timer cancelled"
                                else "Sleep timer: $minutes min"
                            )
                        },
                        onSetSleepTimerEndOfSong = { enabled ->
                            controller.setSleepTimerEndOfSong(enabled)
                            toast(
                                if (enabled) {
                                    "Sleep timer: end of this song"
                                } else {
                                    "Sleep timer cancelled"
                                }
                            )
                        }
                    )
                } else {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "tabTransition"
                    ) { currentTab ->
                        when (currentTab) {
                            HibikiTab.LIBRARY -> HomeScreen(
                                songs = songs,
                                favorites = favorites,
                                recents = recents,
                                playerState = playerState,
                                currentSong = currentSong,
                                onSongClick = { queue, index ->
                                    controller.playQueue(queue, index)
                                    showNowPlaying = true
                                },
                                onTogglePlayPause = { controller.togglePlayPause() },
                                onOpenNowPlaying = { showNowPlaying = true },
                                onOpenEqualizer = { tab = HibikiTab.EQUALIZER },
                                onPlayNext = { song ->
                                    controller.playNext(song)
                                    toast("Will play next")
                                },
                                onAddToQueue = { song ->
                                    controller.addToQueue(song)
                                    toast("Added to queue")
                                },
                                onToggleFavorite = { song -> toggleFavorite(song) },
                                isRefreshing = isRefreshingLibrary,
                                onRefresh = {
                                    if (!hasAudioPermission &&
                                        librarySettings.mode !=
                                        com.dparadox.hibiki.data
                                            .LibraryMode.FOLDERS
                                    ) {
                                        val wanted =
                                            mutableListOf(audioPermission)
                                        if (Build.VERSION.SDK_INT >=
                                            Build.VERSION_CODES.TIRAMISU
                                        ) {
                                            wanted.add(
                                                Manifest.permission
                                                    .POST_NOTIFICATIONS
                                            )
                                        }
                                        permissionLauncher.launch(
                                            wanted.toTypedArray()
                                        )
                                    } else {
                                        reloadLibrary(announce = true)
                                    }
                                },
                                libraryMode = librarySettings.mode,
                                listState = homeListState,
                                playlistListState = playlistListState,
                                drawerListState = drawerListState,
                                queryState = homeQueryState,
                                filterState = homeFilterState,
                                sourceFilterState = homeSourceFilterState,
                                selectedPlaylistIdState =
                                    homeSelectedPlaylistIdState,
                                selectedAlbumState = homeSelectedAlbumState,
                                selectedFolderKeyState =
                                    homeSelectedFolderKeyState
                            )
                            HibikiTab.EQUALIZER -> EqualizerScreen(
                                onClose = { tab = HibikiTab.LIBRARY }
                            )
                        }
                    }
                }
            }
            // Bottom visualizer on every screen while playing
            // (library, equalizer, now playing) - but NOT Settings,
            // which has its own preview; showing the real wave
            // there too was the double-visualizer bug.
            val visSettings by VisualizerSettingsStore.settings.collectAsState()
            if (visSettings.enabled && currentSong != null &&
                !showSettings
            ) {
                BottomWaveVisualizer(
                    isPlaying = playerState.isPlaying,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height((88f * visSettings.sizeScale).dp)
                )
            }
        }
    }
}

@Composable
private fun MiniPlayer(
    song: Song,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onOpen: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = com.dparadox.hibiki.ui.glassCardColor(
                MaterialTheme.colorScheme.secondaryContainer
            )
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .liquidGlass(RoundedCornerShape(24.dp))
            .clickable { onOpen() }
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                // Real album art when the song has it (waifu mode
                // included); the companion face is only the
                // fallback for songs without a thumbnail.
                AlbumArt(
                    song = song, size = 48.dp, cornerRadius = 12.dp,
                    companionFallback = true
                )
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
                        text = song.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onTogglePlayPause) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause
                        else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(32.dp)
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            val progress = if (durationMs > 0) {
                (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
            } else 0f
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
            )
        }
    }
}

@Composable
private fun PermissionScreen(
    onGrant: () -> Unit,
    onChooseFolder: () -> Unit = {},
    onSkip: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Filled.LibraryMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp)
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Hibiki needs your music",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Allow access to audio files so Hibiki can build your " +
                "offline library. Nothing leaves your phone — Hibiki has " +
                "internet only for lyrics you ask it to fetch.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onGrant) {
            Text("Allow all audio")
        }
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = onChooseFolder) {
            Text("Choose a folder instead")
        }
        TextButton(onClick = onSkip) {
            Text("Skip for now")
        }
    }
}
