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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dparadox.hibiki.audio.EqualizerManager
import com.dparadox.hibiki.data.HibikiPrefs
import com.dparadox.hibiki.data.StatsStore
import com.dparadox.hibiki.data.MusicRepository
import com.dparadox.hibiki.data.Song
import com.dparadox.hibiki.data.CompanionStore
import com.dparadox.hibiki.data.CrashReporter
import com.dparadox.hibiki.data.WaifuThemeStore
import com.dparadox.hibiki.data.LibrarySettingsStore
import com.dparadox.hibiki.data.PlaylistStore
import com.dparadox.hibiki.data.UpdateChecker
import com.dparadox.hibiki.data.ThemeSettingsStore
import com.dparadox.hibiki.data.VisualizerSettingsStore
import com.dparadox.hibiki.data.DownloadsStore
import com.dparadox.hibiki.data.InnertubeClient
import com.dparadox.hibiki.data.AppLog
import com.dparadox.hibiki.data.JioSaavnFallback
import com.dparadox.hibiki.data.LyricsRepository
import com.dparadox.hibiki.data.OnlineAuthStore
import com.dparadox.hibiki.data.OnlineStsStore
import com.dparadox.hibiki.data.OnlineConnectivity
import com.dparadox.hibiki.data.OnlineHomeCache
import com.dparadox.hibiki.data.OnlineId
import com.dparadox.hibiki.data.OnlineLikesStore
import com.dparadox.hibiki.data.OnlineSubscriptionsStore
import com.dparadox.hibiki.data.OnlineTrack
import com.dparadox.hibiki.data.OnlineTrackRegistry
import com.dparadox.hibiki.data.StreamProblem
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
import com.dparadox.hibiki.ui.DownloadsScreen
import com.dparadox.hibiki.ui.LibraryWindowActivity
import com.dparadox.hibiki.ui.OnlineLoginScreen
import com.dparadox.hibiki.ui.OnlineBackStack
import com.dparadox.hibiki.ui.OnlineScreen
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private enum class HibikiTab { ONLINE, LIBRARY, EQUALIZER }

/**
 * Stream URLs from YouTube expire after roughly 6 hours; a
 * queued Online track is re-resolved once its URL is older than
 * 4 hours, so the queue never stalls on a dead URL.
 */
private const val ONLINE_STREAM_MAX_AGE_MS = 4L * 60L * 60L * 1000L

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
    companion object {
        /**
         * Equalizer-open requests for the main window. The Device
         * window's EQ button fires an intent at this singleTop
         * activity; onNewIntent() bumps this flow and HibikiApp
         * opens the Equalizer tab. A flow (not a one-shot extra
         * read in LaunchedEffect(Unit)) because onNewIntent can
         * arrive any number of times while the activity is alive.
         */
        val openEqualizerRequests = MutableStateFlow(0L)

        /**
         * Play-an-Online-track requests from the Device window
         * (videoId). The Device window has no stream resolver of
         * its own; it asks the main window to play the track.
         * Null = no pending request.
         */
        val playOnlineRequests = MutableStateFlow<String?>(null)
    }

    /** A tapped YouTube Music link waiting to be opened. */
    private val pendingLink = androidx.compose.runtime.mutableStateOf<android.net.Uri?>(null)

    private fun readLink(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW &&
            intent.data?.scheme?.startsWith("http") == true
        ) pendingLink.value = intent.data
    }

    override fun onNewIntent(intent: Intent) {
        readLink(intent)
        super.onNewIntent(intent)
        setIntent(intent)
        // singleTop reorder: the activity was already alive, so
        // onCreate / LaunchedEffect(Unit) never re-ran — this is
        // the only path that honours the extra (P0-2 fix).
        if (intent.getBooleanExtra("open_equalizer", false)) {
            openEqualizerRequests.value = System.currentTimeMillis()
        }
        intent.getStringExtra("play_online_video_id")
            ?.takeIf { it.isNotBlank() }
            ?.let { playOnlineRequests.value = it }
    }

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
        com.dparadox.hibiki.data.AppLog.init(this)
        OnlineAuthStore.init(this)
        // 0.5.73: a visitorData refreshed inside the stream
        // chain is persisted too, so the next process start
        // reuses it instead of fetching the homepage again.
        com.dparadox.hibiki.data.InnertubeClient
            .onVisitorDataRefreshed = { fresh ->
                OnlineAuthStore.updateVisitorData(applicationContext, fresh)
            }
        com.dparadox.hibiki.data.AppLog.info(
            "Auth",
            if (OnlineAuthStore.current().signedIn) {
                "Signed in to YouTube Music"
            } else {
                "Guest mode (not signed in)"
            }
        )
        OnlineLikesStore.init(this)
        OnlineSubscriptionsStore.init(this)
        OnlineStsStore.init(this)
        OnlineTrackRegistry.init(this)
        DownloadsStore.init(this)
        LibraryCache.loadFromDisk(this)
        FloatingVisualizer.init(this)
        // Cold start from the Device window's EQ button: honour
        // the extra through the same flow HibikiApp collects.
        if (intent.getBooleanExtra("open_equalizer", false)) {
            openEqualizerRequests.value = System.currentTimeMillis()
        }
        intent.getStringExtra("play_online_video_id")
            ?.takeIf { it.isNotBlank() }
            ?.let { playOnlineRequests.value = it }
        // GitHub update check: keep the 3-hour alarm armed and check
        // now if the last check is older than 3 hours.
        UpdateChecker.schedule(this)
        UpdateChecker.checkInBackground(this)
        if (savedInstanceState == null) readLink(intent)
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
                        HibikiApp(companion, pendingLink)
                        com.dparadox.hibiki.ui.DownloadStatusBar()
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Stats: in-app time + foreground/background playback split.
        StatsStore.init(this)
        StatsStore.setAppForeground(true)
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
        StatsStore.setAppForeground(false)
        // User left Hibiki (home / other app / screen off): the overlay
        // may now show over other apps while music keeps playing.
        FloatingVisualizer.setAppForeground(false)
        super.onStop()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HibikiApp(
    companion: CompanionCharacter,
    pendingLink: androidx.compose.runtime.MutableState<android.net.Uri?>
) {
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
    // Landing tab ("home"): Online when there is internet,
    // Library (device) when offline — the offline fallback shows
    // Downloads / Device first.
    //
    // CLOSE / BACK RULE (one rule per kind, everywhere):
    // closing an overlay (Settings, Downloads, Online login)
    // returns to the tab it opened from (returnTab, captured
    // below); closing the Equalizer, and pressing Back from any
    // tab, returns to the home tab. There is no per-door
    // destination (the old code sent Settings back to ONLINE, the
    // Equalizer back to LIBRARY, and Back to ONLINE — three
    // different answers to the same question).
    //
    // The home tab is re-evaluated when connectivity changes, but
    // only while the user has not picked a tab by hand: a user
    // who deliberately opened the Library while online must not
    // be yanked back to Online when the network flaps.
    var homeTab by remember {
        mutableStateOf(
            if (OnlineConnectivity.isOnline(context)) HibikiTab.ONLINE
            else HibikiTab.LIBRARY
        )
    }
    var tab by remember { mutableStateOf(homeTab) }
    var tabManuallyChosen by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val unregister = OnlineConnectivity.observe(context) { online ->
            scope.launch {
                val nextHome =
                    if (online) HibikiTab.ONLINE else HibikiTab.LIBRARY
                homeTab = nextHome
                if (!tabManuallyChosen) tab = nextHome
            }
        }
        onDispose { unregister() }
    }

    // Launched from the Device window's EQ button: open the
    // Equalizer tab in this (main) window. Collected from
    // MainActivity.openEqualizerRequests, which onNewIntent()
    // bumps on every reorder — the old LaunchedEffect(Unit) read
    // of the launch intent only ran once, so the EQ button was
    // dead whenever MainActivity was already alive (P0-2 fix).
    val eqRequest by MainActivity.openEqualizerRequests.collectAsState()
    LaunchedEffect(eqRequest) {
        if (eqRequest > 0L) tab = HibikiTab.EQUALIZER
    }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showDownloads by remember { mutableStateOf(false) }
    var showOnlineLogin by remember { mutableStateOf(false) }
    // Online tab's internal back stack (0.5.41): the Online screen
    // publishes its sub-view back handler here; MainActivity's
    // BackHandler asks it first while the Online tab is showing.
    val onlineBackStack = remember { OnlineBackStack() }
    var showEqUnsavedDialog by remember { mutableStateOf(false) }
    // Tab to return to when an overlay (Settings / Downloads /
    // Online login) closes: the tab that was showing when it
    // opened. Tab-level destinations (Back from a tab, closing
    // the Equalizer) always go to homeTab instead — see the
    // rule documented at homeTab above.
    var returnTab by remember { mutableStateOf(homeTab) }
    LaunchedEffect(showSettings) { if (showSettings) returnTab = tab }
    LaunchedEffect(showDownloads) {
        if (showDownloads) returnTab = tab
    }
    LaunchedEffect(showOnlineLogin) { if (showOnlineLogin) returnTab = tab }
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
    val homeSortOrderState = remember {
        mutableStateOf(prefs.librarySortOrder())
    }
    val homeFilterState = remember { mutableStateOf(LibraryFilter.ALL) }
    val homeSourceFilterState = remember { mutableStateOf<String?>(null) }
    val homeSelectedPlaylistIdState =
        remember { mutableStateOf<Long?>(null) }
    val homeSelectedAlbumState = remember { mutableStateOf<String?>(null) }
    val homeSelectedFolderKeyState =
        remember { mutableStateOf(prefs.selectedFolderKey()) }
    var lastBackPressMs by remember { mutableStateOf(0L) }
    // Crash report from the previous run (0.5.41): loaded once on
    // launch, shown in the dialog after the BackHandler below.
    var crashReport by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        crashReport = withContext(Dispatchers.IO) {
            CrashReporter.loadPendingReport(context)
        }
    }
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
    // When each queued Online track's stream URL was resolved
    // (epoch ms); 0 = downloaded file, never expires. Used by
    // the re-resolve LaunchedEffect below.
    val onlineStreamAges = remember { mutableStateMapOf<Long, Long>() }
    // Resolving client (URL c=) per queued Online track, so a
    // session-blacklisted client's queued URL is re-resolved
    // before it starts instead of 403-ing (0.5.71).
    val onlineStreamClients = remember { mutableStateMapOf<Long, String>() }
    // Guards the playOnlineTrack race: tapping two Online tracks
    // in quick succession starts two resolving coroutines; only
    // the newest generation may touch the queue, the older one
    // stops as soon as it notices it was superseded.
    var onlinePlayGeneration by remember { mutableIntStateOf(0) }
    // The Online track currently being resolved (0.5.38): a tap
    // used to show NOTHING until the stream URL came back, so a
    // 30-second resolve looked like a dead tap — no popup, no
    // error, no play. While this is set, the bottom bar shows
    // "Loading <title>…" with a spinner; it clears the moment
    // the tapped track starts or fails (with its real reason
    // toasted on failure).
    var onlineResolvingTitle by remember { mutableStateOf<String?>(null) }
    val currentSong = remember(
        songs, playerState.currentSongId, playerState.title,
        playerState.artist, playerState.album, playerState.currentUri,
        playerState.durationMs, playerState.artworkUri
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
                    uri = uri,
                    // Online songs: without the URL every screen
                    // falls back to the character face.
                    thumbnailUrl = playerState.artworkUri?.toString()
                        ?.takeIf { it.startsWith("http") }
                )
            }
    }
    // Marks the playing song in the lists.
    LaunchedEffect(playerState.currentSongId, playerState.isPlaying) {
        com.dparadox.hibiki.ui.NowPlayingMark.songId = playerState.currentSongId
        com.dparadox.hibiki.ui.NowPlayingMark.playing = playerState.isPlaying
    }
    LaunchedEffect(playerState.currentSongId) {
        recents = prefs.recents()
    }
    // Lyrics prefetch (0.5.62, §42): as soon as an online song
    // starts playing, fetch its lyrics in the background (saved
    // store), so tapping Lyrics shows them instantly with no
    // fetch tap. Fresh per song, once per song per process;
    // the sheet only ever reads the current song's lyrics.
    val lyricsPrefetched = remember { mutableSetOf<Long>() }
    LaunchedEffect(
        playerState.currentSongId, playerState.isPlaying, currentSong?.id
    ) {
        val song = currentSong ?: return@LaunchedEffect
        if (!playerState.isPlaying) return@LaunchedEffect
        if (song.id != playerState.currentSongId) return@LaunchedEffect
        if (com.dparadox.hibiki.data.LyricsRepository.videoIdFor(song) == null) {
            return@LaunchedEffect
        }
        if (!lyricsPrefetched.add(song.id)) return@LaunchedEffect
        // 0.5.70: let the song's first media fetch win the
        // network first; lyrics are still ready long before
        // anyone taps the Lyrics tab.
        delay(3_000)
        if (song.id != playerState.currentSongId) {
            lyricsPrefetched.remove(song.id)
            return@LaunchedEffect
        }
        try {
            // Synced lyrics already saved: nothing to prefetch.
            val local = com.dparadox.hibiki.data.LyricsRepository
                .loadLocal(context, song)
            if (local?.isSynced != true) {
                val result = com.dparadox.hibiki.data.LyricsRepository
                    .fetchFromSource(context, song)
                // Failure (e.g. offline at song start) must not
                // block a retry on the next play of this song.
                if (result.isFailure) lyricsPrefetched.remove(song.id)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            lyricsPrefetched.remove(song.id)
            throw e
        } catch (e: Exception) {
            lyricsPrefetched.remove(song.id)
        }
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

    /** Open the Library's current section on top of this task
     * (same Recents entry; back returns here). */
    fun openDeviceWindow() {
        LibraryWindowActivity.launch(
            context,
            filter = when (homeFilterState.value) {
                LibraryFilter.FAVORITES -> "FAVORITES"
                LibraryFilter.RECENT -> "RECENT"
                else -> "ALL"
            },
            playlistId = homeSelectedPlaylistIdState.value ?: -1L,
            album = homeSelectedAlbumState.value ?: "",
            folderKey = homeSelectedFolderKeyState.value ?: "",
            // The window used to open with the section only — the
            // sort order and search query were lost. Pass them
            // through so the window shows the same list the user
            // was looking at.
            sortOrder = homeSortOrderState.value.name,
            query = homeQueryState.value
        )
    }

    /**
     * Play an Online track. 0.5.31 rewrite — the old code
     * resolved the WHOLE shelf up front (tapped track + every
     * Up Next item) and then toasted "N tracks couldn't play
     * and were skipped" when most of them were ciphered-only.
     * The user tapped ONE song and was told 31 tracks failed.
     *
     * New rule: resolve ONLY the tapped track first and start
     * it. The rest of the queue resolves lazily in the
     * background, one at a time, silently appended — a failed
     * Up Next item simply never joins the queue, and is never
     * counted in a toast. If the tapped track itself fails,
     * its REAL reason is toasted immediately (ciphered-only,
     * sign-in needed, no stream, …).
     *
     * Stream expiry: resolved URLs are stamped; when playback
     * moves to a queued Online track whose URL is older than
     * [ONLINE_STREAM_MAX_AGE_MS], it is re-resolved and swapped
     * in before it starts (see the LaunchedEffect on
     * playerState.currentIndex below).
     */
    fun playOnlineTrack(track: OnlineTrack, queue: List<OnlineTrack> = listOf(track)) {
        // Removed songs cannot play, so they stay out of the queue.
        @Suppress("NAME_SHADOWING")
        val queue = queue.filterNot { it.unavailable }
        OnlineTrackRegistry.register(context, track)
        val generation = ++onlinePlayGeneration
        // The song playing before this tap: the stay-guard
        // below only re-issues the queue when the player is
        // STILL on this song 2.5 s after the tap — if the user
        // skipped elsewhere in the meantime, or the error-skip
        // already moved on, it leaves playback alone.
        val previousSongId = controller.currentSongIdNow()
        onlineResolvingTitle = track.title
        scope.launch {
            // 0.5.41: this launch had NO catch-all — any throw
            // (a MediaController call on a dropped session, a
            // resolve throwing outside streamUrlDetailed) escaped
            // the composition scope uncaught and killed the app
            // on the next tap. Now it toasts and clears the
            // loading state instead. Cancellation still rethrows.
            try {
            val auth = OnlineAuthStore.current()
            // 0.5.38 — the signatureTimestamp is OFF the
            // critical path. The old code AWAITED
            // signatureTimestamp() before the first player call:
            // when the cache was empty or older than 24 h that
            // downloaded the home page AND the ~2.8 MB base.js
            // first — up to 30–40 s on a slow connection, with
            // no loading state, so the tap looked dead. Only
            // the last-resort WEB_REMIX attempt needs an sts at
            // all (VISIONOS and ANDROID do not), and it takes
            // the cached-or-fallback value with no network.
            // The fresh sts is still fetched — in the
            // background, for the next track.
            var sts = OnlineStsStore.currentOrFallback()
            scope.launch { OnlineStsStore.signatureTimestamp(context) }

            // Resolve one candidate, with one sts refresh + retry
            // when YouTube says NOT_PLAYABLE ("The page needs to
            // be reloaded" usually means the cached sts is from
            // a superseded base.js). Returns the song to play,
            // or null + the real failure reason.
            suspend fun resolveOne(candidate: OnlineTrack): Pair<Song?, String?> {
                val downloaded = DownloadsStore.find(candidate.videoId)
                if (downloaded != null) {
                    val song = downloaded.toSong(context)
                    onlineStreamAges[song.id] = 0L // file: never expires
                    return song to null
                }
                var result =
                    InnertubeClient.streamUrlDetailed(candidate.videoId, auth, sts)
                if (result.stream == null &&
                    result.problem == StreamProblem.NOT_PLAYABLE
                ) {
                    // One sts refresh + retry — but capped: the
                    // old code awaited the full base.js fetch
                    // here too, which could add another ~25 s.
                    // A refresh that does not finish in 12 s
                    // keeps the old sts and the retry runs with
                    // it (the stream cache also makes this retry
                    // rare — a cached URL skips the chain).
                    sts = withTimeoutOrNull(12_000) {
                        OnlineStsStore.refresh(context)
                    } ?: sts
                    result =
                        InnertubeClient.streamUrlDetailed(candidate.videoId, auth, sts)
                }
                val stream = result.stream ?: return null to result.detail
                val song = candidate.toSong(stream.url)
                onlineStreamAges[song.id] = System.currentTimeMillis()
                android.net.Uri.parse(stream.url)
                    .getQueryParameter("c")
                    ?.let { onlineStreamClients[song.id] = it }
                return song to null
            }

            // 1) The tapped track, and only it, decides whether
            //    anything plays. Its failure is reported with its
            //    own reason — never buried in a count.
            // 0.5.40: re-check the generation AFTER the resolve
            // returns — the old code only checked before it, so
            // a slow tap A could finish after a fast tap B had
            // already started playing and steal playback back
            // to A (the "tap doesn't play, goes back to the
            // previous song" bug).
            if (generation != onlinePlayGeneration) return@launch
            val (resolvedSong, firstFailure) = resolveOne(track)
            if (generation != onlinePlayGeneration) return@launch
            var firstSong = resolvedSong
            // 0.5.74 JioSaavn last resort: YouTube could not
            // fetch the tapped song at all (every client
            // failed). Play the same song from JioSaavn
            // instead of only toasting the failure. The
            // loading title stays up during the search.
            if (firstSong == null &&
                prefs.jioSaavnFallbackEnabled()
            ) {
                AppLog.info(
                    "JioSaavn",
                    "YouTube fetch failed, trying JioSaavn " +
                        "fallback for ${track.title}"
                )
                val match = withTimeoutOrNull(20_000) {
                    JioSaavnFallback.find(
                        track.title, track.artist,
                        track.durationMs
                    )
                }
                if (generation != onlinePlayGeneration) {
                    return@launch
                }
                if (match != null) {
                    val song = track.toSong(match.url)
                    onlineStreamAges[song.id] =
                        System.currentTimeMillis()
                    firstSong = song
                    AppLog.success(
                        "JioSaavn",
                        "Playing from JioSaavn: ${match.title} " +
                            "by ${match.artist} " +
                            "(match ${match.score})"
                    )
                    val popup = Toast.makeText(
                        context,
                        "This song couldn't be fetched from " +
                            "YouTube, so we are playing it " +
                            "from JioSaavn",
                        Toast.LENGTH_LONG
                    )
                    popup.setGravity(
                        android.view.Gravity.BOTTOM or
                            android.view.Gravity.CENTER_HORIZONTAL,
                        0, 180
                    )
                    popup.show()
                } else {
                    AppLog.error(
                        "JioSaavn",
                        "No confident match for ${track.title}"
                    )
                }
            }
            // The tapped track has an answer now — good or bad —
            // so the loading state clears either way. A
            // superseded generation clears it too: the newer tap
            // set its own title already.
            if (generation == onlinePlayGeneration) onlineResolvingTitle = null
            if (firstSong == null) {
                // (A superseded generation returns silently
                // above; only the newest one reports.)
                if (generation == onlinePlayGeneration) {
                    toast(firstFailure ?: "Couldn't play this track.")
                }
                return@launch
            }
            val songToPlay = firstSong
            controller.playQueue(listOf(songToPlay), 0)
            showNowPlaying = true
            // STAY GUARD (0.5.39, bug 2): the tapped song must
            // actually BECOME the current song. If the queue
            // replace was lost (stale controller, a pending
            // action swallowed on reconnect) the old song keeps
            // playing and the tapped song sits behind it as
            // "next" — exactly the live bug ("tap doesn't play,
            // goes back to the previous song, Next then plays
            // it"). 2.5 s after the tap, if the player is still
            // on the previous song and this tap is still the
            // newest, re-issue the queue once. Anything else
            // (user skipped, error-skip moved on) is left alone.
            scope.launch {
                delay(2_500)
                if (generation != onlinePlayGeneration) return@launch
                val nowId = controller.currentSongIdNow()
                if (nowId != songToPlay.id && nowId == previousSongId) {
                    controller.playQueue(listOf(songToPlay), 0)
                }
            }

            // 2) The rest of the queue (Up Next) resolves lazily
            //    in the background and is appended silently. A
            //    ciphered-only Up Next item simply never joins —
            //    the user never asked to play it yet, so it is
            //    not a failure to count or toast about.
            // Only what follows the tapped song, in list order.
            val start = queue.indexOfFirst { it.videoId == track.videoId }
            val rest = (if (start >= 0) queue.drop(start + 1) else emptyList())
                .distinctBy { it.videoId }
                .filterNot { it.videoId == track.videoId }
            for ((index, candidate) in rest.withIndex()) {
                // The next song is prepared at once; the others wait
                // so they do not compete with the song now loading.
                // 0.5.66: pace the queue resolves (was 300 ms).
                // Resolving the whole shelf back-to-back hammered
                // YouTube while the tapped song was still loading
                // its first bytes — the same burst pattern that
                // earns bot checks and throttled first fetches.
                // 0.5.70: even the next song waits 1.5 s so its
                // resolve never competes with the tapped song's
                // first media fetch.
                if (index == 0) delay(1_500)
                else if (index == 1) delay(5_000)
                else delay(1_500)
                // 0.5.74 debounce fix: while the user is
                // actively typing/searching, hold preload
                // resolves so they do not stack on search
                // traffic. Resumes automatically after.
                while (InnertubeClient.searchRecentlyActive()) {
                    if (generation != onlinePlayGeneration) return@launch
                    delay(500)
                }
                if (generation != onlinePlayGeneration) return@launch
                val (song, _) = resolveOne(candidate)
                if (song != null) controller.addToQueue(song)
            }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == onlinePlayGeneration) {
                    onlineResolvingTitle = null
                    toast("Couldn't play this track.")
                }
            }
        }
    }

    fun openLink(uri: android.net.Uri) = scope.launch {
        var link = uri
        // Share wrappers carry the real address in "link".
        link.getQueryParameter("link")?.let { link = android.net.Uri.parse(it) }
        val auth = com.dparadox.hibiki.data.OnlineAuthStore.state.value
        val segments = link.pathSegments
        val videoId = link.getQueryParameter("v")
        val list = link.getQueryParameter("list")
        val browse = segments.getOrNull(1)?.takeIf { segments[0] == "browse" }
        val channel = segments.getOrNull(1)?.takeIf { segments[0] == "channel" }
        if (videoId != null) {
            val track = com.dparadox.hibiki.data.InnertubeClient.trackInfo(videoId, auth)
            if (track != null) playOnlineTrack(track)
            else toast("Couldn't open that song")
            return@launch
        }
        val playlistId = list ?: browse?.takeIf { !it.startsWith("UC") }
        val artistId = channel ?: browse?.takeIf { it.startsWith("UC") }
        if (playlistId == null && artistId == null) return@launch
        onlineBackStack.showYourLibrary.value = false
        onlineBackStack.openYtPlaylist.value = playlistId?.let {
            com.dparadox.hibiki.data.OnlinePlaylist(
                id = it, title = "Shared link", trackCount = 0, thumbnailUrl = null
            )
        }
        onlineBackStack.openBrowseTile.value = artistId?.let {
            com.dparadox.hibiki.data.OnlineBrowseTile(
                browseId = it, params = null, title = "Artist", subtitle = "",
                thumbnailUrl = null,
                kind = com.dparadox.hibiki.data.BrowseTileKind.ARTIST
            )
        }
        showNowPlaying = false
        showSettings = false
        showDownloads = false
        showOnlineLogin = false
        tabManuallyChosen = true
        tab = HibikiTab.ONLINE
    }

    // The link is opened in its own job: clearing pendingLink restarts
    // this effect, which must not cancel the load.
    LaunchedEffect(pendingLink.value) {
        val link = pendingLink.value ?: return@LaunchedEffect
        pendingLink.value = null
        openLink(link)
    }

    /** "Play next" / "Add to queue" from an Online song's menu. */
    fun enqueueOnline(track: OnlineTrack, next: Boolean) {
        OnlineTrackRegistry.register(context, track)
        scope.launch {
            try {
                val downloaded = DownloadsStore.find(track.videoId)
                val song = if (downloaded != null) {
                    downloaded.toSong(context).also { onlineStreamAges[it.id] = 0L }
                } else {
                    val result = InnertubeClient.streamUrlDetailed(
                        track.videoId, OnlineAuthStore.current(),
                        OnlineStsStore.currentOrFallback()
                    )
                    val stream = result.stream
                    if (stream == null) {
                        toast(result.detail)
                        return@launch
                    }
                    track.toSong(stream.url).also {
                        onlineStreamAges[it.id] = System.currentTimeMillis()
                        android.net.Uri.parse(stream.url)
                            .getQueryParameter("c")
                            ?.let { c -> onlineStreamClients[it.id] = c }
                    }
                }
                if (next) controller.playNext(song) else controller.addToQueue(song)
                toast(if (next) "Playing next" else "Added to queue")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Couldn't add this track.")
            }
        }
    }

    /**
     * When playback moves, the NEXT queued Online track's stream
     * URL may have expired (YouTube URLs live ~6 hours).
     * Re-resolve it and swap it in BEFORE it starts playing, so
     * the queue does not stall on a dead URL. The current track
     * is never replaced (that would restart it from 0); only the
     * next one is. File-backed (downloaded) tracks are stamped 0
     * and never re-resolved.
     */
    LaunchedEffect(playerState.currentIndex, playerState.queue.size) {
        // Poll while this next item is next: its client can be
        // blacklisted mid-song (403 on the current track), and
        // the already-resolved queued URL must then be swapped
        // before it starts, not left to 403 (0.5.71).
        while (true) {
            val nextIndex = playerState.currentIndex + 1
            if (nextIndex !in playerState.queue.indices) return@LaunchedEffect
            val nextId = playerState.queue[nextIndex].songId
                ?: return@LaunchedEffect
            if (!OnlineId.isOnlineId(nextId)) return@LaunchedEffect
            val resolvedAt = onlineStreamAges[nextId]
                ?: return@LaunchedEffect
            if (resolvedAt == 0L) return@LaunchedEffect // downloaded
            val blacklisted = InnertubeClient.isBlacklistedClient(
                onlineStreamClients[nextId]
            )
            val expired = System.currentTimeMillis() - resolvedAt >=
                ONLINE_STREAM_MAX_AGE_MS
            if (!blacklisted && !expired) {
                delay(5_000)
                continue
            }
            val track = OnlineTrackRegistry.trackForId(nextId)
                ?: return@LaunchedEffect
            if (DownloadsStore.find(track.videoId) != null) {
                return@LaunchedEffect
            }
            val stream = try {
                InnertubeClient.streamUrl(
                    track.videoId, OnlineAuthStore.current(),
                    OnlineStsStore.currentOrFallback()
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (stream == null) {
                // Retry later; the in-place re-resolve in the
                // service is the backstop if it still fails.
                delay(15_000)
                continue
            }
            onlineStreamAges[nextId] = System.currentTimeMillis()
            android.net.Uri.parse(stream.url).getQueryParameter("c")
                ?.let { onlineStreamClients[nextId] = it }
                ?: onlineStreamClients.remove(nextId)
            controller.replaceQueueItem(nextIndex, track.toSong(stream.url))
            return@LaunchedEffect
        }
    }
    // Play request from the Device window: an online favourite /
    // recent tapped there. The track metadata comes from the
    // registry (persisted), so it survives even if the main
    // window was recreated; the request is cleared after handling
    // so it never replays on recomposition. (Placed here, after
    // playOnlineTrack, because a LaunchedEffect may only call
    // local functions declared above it.)
    val playOnlineRequest by MainActivity.playOnlineRequests.collectAsState()
    LaunchedEffect(playOnlineRequest) {
        val videoId = playOnlineRequest ?: return@LaunchedEffect
        MainActivity.playOnlineRequests.value = null
        val track = OnlineTrackRegistry.trackFor(videoId)
        if (track != null) {
            playOnlineTrack(track)
        } else {
            toast("Couldn't play this track — its info isn't saved here yet")
        }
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
    val onlineVideoId = currentSong?.let {
        com.dparadox.hibiki.data.LyricsRepository.videoIdFor(it)
    }
    if (showAddCurrentToPlaylist && onlineVideoId != null) {
        com.dparadox.hibiki.ui.PlayerPlaylistDialog(onlineVideoId, currentSong?.title.orEmpty()) {
            showAddCurrentToPlaylist = false
        }
    } else if (showAddCurrentToPlaylist && currentSong != null) {
        AddToPlaylistDialog(
            song = currentSong,
            onDismiss = { showAddCurrentToPlaylist = false },
            onPicked = { message -> toast(message) }
        )
    }

    // Double-press-to-exit (0.5.41), shared by the home-tab branch
    // and the back-opened Downloads branch below.
    fun doublePressExit() {
        val now = System.currentTimeMillis()
        if (now - lastBackPressMs < 2000L) {
            (context as? android.app.Activity)?.finish()
        } else {
            lastBackPressMs = now
            toast("Press back once more to exit")
        }
    }

    // Back behavior (0.5.41 — the Library / Online rule):
    // Now Playing / Online login close first (returning to the tab
    // they opened from). Downloads and Settings close first too,
    // EXCEPT while the Library tab is underneath: from anywhere in
    // Library (the library itself, Downloads, Settings) back goes
    // to the Online section when there is data, or to the device
    // Downloads section when offline — and a further back from
    // Downloads opened that way exits (double-press confirm),
    // never loops back to Library. Inside the Online tab, back
    // walks its own sub-views first (browse tile, playlist, Your
    // Library, search) before the tab rule runs. Back from any
    // other tab returns to the home tab; on the home tab, first
    // back hints, second within 2s exits.
    BackHandler {
        when {
            !termsAccepted || !onboardingDone ->
                (context as? android.app.Activity)?.finish()
            showNowPlaying -> showNowPlaying = false
            showOnlineLogin -> {
                showOnlineLogin = false
                tab = returnTab
            }
            showDownloads -> {
                // Same as the arrow at the top of Downloads.
                showDownloads = false
                tab = returnTab
            }
            showSettings -> {
                if (tab == HibikiTab.LIBRARY) {
                    // Back from Settings while in Library follows
                    // the Library rule, not a return to Library.
                    showSettings = false
                    if (OnlineConnectivity.isOnline(context)) {
                        tab = HibikiTab.ONLINE
                    } else {
                        showDownloads = true
                    }
                } else {
                    showSettings = false
                    tab = returnTab
                }
            }
            tab == HibikiTab.ONLINE &&
                onlineBackStack.onBack?.invoke() == true -> Unit
            tab == HibikiTab.LIBRARY -> {
                // Library back rule: Online when there is data,
                // device Downloads when offline.
                if (OnlineConnectivity.isOnline(context)) {
                    tab = HibikiTab.ONLINE
                } else {
                    showDownloads = true
                }
            }
            tab != homeTab -> tab = homeTab
            else -> doublePressExit()
        }
    }

    // Crash report popup (0.5.41): the previous run died on an
    // uncaught exception — show the exact reason + logs at once,
    // with one-tap Copy. Placed before the terms / onboarding
    // early-returns so it shows immediately on launch. Dismiss /
    // Clear delete the saved report so it shows once; Copy keeps
    // the dialog open.
    if (crashReport != null) {
        val report = crashReport!!
        AlertDialog(
            onDismissRequest = {
                CrashReporter.clear(context)
                crashReport = null
            },
            title = { Text("Hibiki crashed last time") },
            text = {
                Column {
                    Text(
                        "Hibiki closed unexpectedly. Here is the crash " +
                            "report — copy it and send it to the developer " +
                            "if you want this fixed."
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = report,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (CrashReporter.copyToClipboard(context, report)) {
                        toast("Crash report copied")
                    } else {
                        toast("Couldn't copy the crash report")
                    }
                }) { Text("Copy") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        CrashReporter.clear(context)
                        crashReport = null
                    }) { Text("Clear") }
                    TextButton(onClick = {
                        CrashReporter.clear(context)
                        crashReport = null
                    }) { Text("Dismiss") }
                }
            }
        )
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

    if (showOnlineLogin) {
        OnlineLoginScreen(
            onSignedIn = {
                showOnlineLogin = false
                // VERIFY BEFORE CLAIMING IT (Metrolist's
                // AuthManager.validateAndSaveCredentials →
                // getAccountInfo, ported in 0.5.39): cookies
                // captured in the WebView do NOT prove YouTube
                // accepts the session. verifySession asks the
                // account menu first — a header there proves
                // the session belongs to a real account — and
                // only then falls back to the home browse's
                // logged_in flag. The old home-only check
                // rejected real sign-ins (wrong authUser, wrong
                // SAPISID choice) with no account check ever
                // run. On success the app RESTARTS, exactly
                // like Metrolist's finalizeLogin (launch
                // intent, CLEAR_TASK): a restart clears every
                // stale in-memory session — the guest home
                // cache, the stream cache, the Online screen's
                // guest auth snapshot — so the signed-in feed
                // cannot be shadowed by guest state left over
                // from before the sign-in.
                scope.launch {
                    val auth = OnlineAuthStore.current()
                    val verification = InnertubeClient.verifySession(auth)
                    when (verification.status) {
                        InnertubeClient.SessionVerification.VERIFIED -> {
                            verification.account?.let { info ->
                                OnlineAuthStore.saveAccountInfo(
                                    context, info.name, info.email
                                )
                            }
                            OnlineAuthStore.markVerified(context)
                            val verifiedAuth = OnlineAuthStore.current()
                            val homeResult =
                                InnertubeClient.homeDetailed(verifiedAuth)
                            if (homeResult.visitorData.isNotBlank()) {
                                OnlineAuthStore.updateVisitorData(
                                    context, homeResult.visitorData
                                )
                            }
                            if (homeResult.shelves.isNotEmpty()) {
                                OnlineHomeCache.store(
                                    OnlineAuthStore.current(),
                                    homeResult, emptyList()
                                )
                            }
                            toast(
                                "Signed in to YouTube Music" +
                                    verification.account?.name
                                        ?.takeIf { it.isNotBlank() }
                                        ?.let { " as $it" }.orEmpty()
                            )
                            delay(300)
                            context.packageManager
                                .getLaunchIntentForPackage(context.packageName)
                                ?.apply {
                                    addFlags(
                                        Intent.FLAG_ACTIVITY_NEW_TASK or
                                            Intent.FLAG_ACTIVITY_CLEAR_TASK
                                    )
                                }?.let { context.startActivity(it) }
                        }
                        InnertubeClient.SessionVerification.REJECTED -> {
                            OnlineAuthStore.markSessionRejected(context)
                            toast(
                                "YouTube rejected this sign-in — " +
                                    "the session expired or was refused. " +
                                    "Try signing in again."
                            )
                        }
                        InnertubeClient.SessionVerification.UNKNOWN -> {
                            toast("Signed in — YouTube hasn't confirmed the session yet")
                        }
                    }
                }
            },
            onDismiss = { showOnlineLogin = false }
        )
        return
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            if (!showNowPlaying && !showSettings && !showDownloads) {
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
                                                .shape.CircleShape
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
            if (!showNowPlaying && !showSettings && !showDownloads) {
                Column {
                    // Resolving indicator (0.5.38): while the
                    // tapped Online track's stream URL is being
                    // resolved, the user sees this instead of a
                    // dead screen — "Loading <title>…" with a
                    // spinner. It never replaces the mini-player;
                    // it sits above it and clears on play/fail.
                    if (onlineResolvingTitle != null) {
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
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(
                                    horizontal = 16.dp, vertical = 10.dp
                                )
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = "Loading ${onlineResolvingTitle}…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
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
                            selected = tab == HibikiTab.ONLINE,
                            onClick = {
                                tabManuallyChosen = true
                                guardEqExit { tab = HibikiTab.ONLINE }
                            },
                            icon = {
                                Icon(Icons.Filled.Cloud, contentDescription = "Online")
                            },
                            label = { Text("Online") }
                        )
                        NavigationBarItem(
                            selected = tab == HibikiTab.LIBRARY,
                            onClick = {
                                tabManuallyChosen = true
                                guardEqExit { tab = HibikiTab.LIBRARY }
                            },
                            icon = {
                                Icon(Icons.Filled.LibraryMusic, contentDescription = "Library")
                            },
                            label = { Text("Library") }
                        )
                        NavigationBarItem(
                            selected = tab == HibikiTab.EQUALIZER,
                            onClick = {
                                tabManuallyChosen = true
                                tab = HibikiTab.EQUALIZER
                            },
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
                        else tab = homeTab
                    }) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        EqualizerManager.discardUnsavedCustom()
                        showEqUnsavedDialog = false
                        val destination = pendingEqExit
                        pendingEqExit = null
                        if (destination != null) destination()
                        else tab = homeTab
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
                        tab = returnTab
                    }
                )
            } else if (showDownloads && !showNowPlaying) {
                DownloadsScreen(
                    onPlaySongs = { queue, index ->
                        controller.playQueue(queue, index)
                        showNowPlaying = true
                    },
                    onOpenEqualizer = { tab = HibikiTab.EQUALIZER },
                    onClose = {
                        showDownloads = false
                        tab = returnTab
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
                            showDownloads = false
                            tab = HibikiTab.EQUALIZER
                        },
                        onClose = { showNowPlaying = false },
                        onSeekBy = { controller.seekBy(it) },
                        onSetSpeed = { controller.setSpeed(it) },
                        onSetPitch = { controller.setPitchSemitones(it) },
                        onToggleReverse = { controller.toggleReverse() },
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
                            HibikiTab.ONLINE -> OnlineScreen(
                                onPlayTrack = { track, queue ->
                                    playOnlineTrack(track, queue)
                                },
                                onEnqueue = { track, next -> enqueueOnline(track, next) },
                                onOpenEqualizer = { tab = HibikiTab.EQUALIZER },
                                onOpenLogin = { showOnlineLogin = true },
                                onOpenDownloads = { showDownloads = true },
                                onOpenDeviceWindow = { openDeviceWindow() },
                                backStack = onlineBackStack
                            )
                            HibikiTab.LIBRARY -> HomeScreen(
                                songs = songs,
                                favorites = favorites,
                                recents = recents,
                                playerState = playerState,
                                currentSong = currentSong,
                                onSongClick = { queue, index ->
                                    val clicked = queue.getOrNull(index)
                                    // Online display songs (source
                                    // "YouTube Music") carry the watch
                                    // page as uri, not a playable
                                    // stream: re-resolve and play
                                    // them through the Online path
                                    // instead of handing the watch
                                    // URL to ExoPlayer. Downloaded
                                    // copies (source "Downloads")
                                    // play from their file as usual.
                                    if (clicked != null &&
                                        clicked.source == "YouTube Music"
                                    ) {
                                        val track =
                                            OnlineTrackRegistry.trackForId(clicked.id)
                                        if (track != null) {
                                            val onlineQueue = queue.mapNotNull {
                                                OnlineTrackRegistry.trackForId(it.id)
                                            }
                                            playOnlineTrack(track, onlineQueue)
                                        } else {
                                            toast("Couldn't play this track — its stream expired")
                                        }
                                    } else {
                                        controller.playQueue(queue, index)
                                        showNowPlaying = true
                                    }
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
                                sortOrderState = homeSortOrderState,
                                filterState = homeFilterState,
                                sourceFilterState = homeSourceFilterState,
                                selectedPlaylistIdState =
                                    homeSelectedPlaylistIdState,
                                selectedAlbumState = homeSelectedAlbumState,
                                selectedFolderKeyState =
                                    homeSelectedFolderKeyState,
                                onOpenDeviceWindow = { openDeviceWindow() },
                                onOpenDownloads = { showDownloads = true }
                            )
                            HibikiTab.EQUALIZER -> EqualizerScreen(
                                onClose = { tab = homeTab }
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
                "offline library. Nothing leaves your phone — Hibiki uses " +
                "the internet only for lyrics you ask it to fetch, update " +
                "checks, and the optional Online (YouTube Music) section.",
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
