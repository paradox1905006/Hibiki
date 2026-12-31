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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import com.dparadox.hibiki.data.DesignIdentity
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
import com.dparadox.hibiki.ui.LocalDesignIdentity
import com.dparadox.hibiki.ui.LocalWaifuTheme
import com.dparadox.hibiki.ui.logoResFor
import com.dparadox.hibiki.ui.rememberCurrentCompanion
import com.dparadox.hibiki.ui.liquidGlass
import com.dparadox.hibiki.ui.usesMainLayout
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
        com.dparadox.hibiki.data.LikeCountsStore.init(this)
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
                // Material You only when Waifu identity is off.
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
                        if (theme.identity == DesignIdentity.WAIFU &&
                            waifu.backgroundOpacity > 0f
                        ) {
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

    // Floating bottom nav (0.5.84): hides while scrolling
    // down through any tab's list, floats back on scroll up.
    // The mini player always stays; only the nav pill below
    // it collapses, so playback controls never disappear
    // and nothing overlaps. Direction changes reset the
    // accumulator, so small jitter never flickers the nav.
    val navVisibleState = remember { mutableStateOf(true) }
    // Blazify identity (0.5.87) has its own layout branches:
    // centred top bar, flat bottom nav and capsule mini player
    // below, plus home / library / player branches in their
    // screens.
    val blazifyIdentity =
        LocalDesignIdentity.current == DesignIdentity.BLAZIFY
    // Main layout (0.5.88 sakura structure; 0.5.90 Waifu Theme
    // uses the same structure with companion colours, pose
    // background, character logo and transparency over it).
    // Structure only - identity/art stay Waifu (see Theme.kt).
    val mainIdentity = usesMainLayout()
    val navScrollConnection = remember {
        object : NestedScrollConnection {
            private var accumulated = 0f
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val dy = available.y
                // Vertical-dominant gestures only: horizontal
                // carousels/shelves must not toggle the nav.
                if (kotlin.math.abs(dy) >
                    kotlin.math.abs(available.x)
                ) {
                    if ((dy < 0f && accumulated > 0f) ||
                        (dy > 0f && accumulated < 0f)
                    ) {
                        accumulated = 0f
                    }
                    accumulated += dy
                    when {
                        // Scrolling down: hide after a
                        // deliberate ~40dp of travel.
                        accumulated < -120f -> {
                            navVisibleState.value = false
                            accumulated = 0f
                        }
                        // Scrolling up: show sooner, the user
                        // is reaching for navigation.
                        accumulated > 64f -> {
                            navVisibleState.value = true
                            accumulated = 0f
                        }
                    }
                }
                // Observe only; never consume the scroll.
                return Offset.Zero
            }
        }
    }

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
    // Returning from an overlay (or switching tab) always
    // brings the nav back, even if it was hidden by scroll.
    LaunchedEffect(tab, showNowPlaying, showSettings, showDownloads) {
        navVisibleState.value = true
    }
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
    // Collected so a late registry/download landing (queue
    // registration, download rescan, backup restore) also
    // re-derives the current song instead of leaving the
    // player - and its like/dislike row - on a stale null
    // until the next manual song change (0.5.97).
    val registryTracks by OnlineTrackRegistry.tracks
        .collectAsState()
    val downloadTracks by DownloadsStore.downloads
        .collectAsState()
    val currentSong = remember(
        songs, playerState.currentSongId, playerState.title,
        playerState.artist, playerState.album, playerState.currentUri,
        playerState.durationMs, playerState.artworkUri,
        registryTracks, downloadTracks
    ) {
        songs.firstOrNull { it.id == playerState.currentSongId }
            // Refresh may have removed the playing song from the
            // list (deleted folder / source change): keep the
            // mini-player and controls alive from queue metadata
            // instead of vanishing mid-playback. If the file is
            // truly gone, playback itself will error/skip in the
            // service, which is a separate matter.
            ?: playerState.currentSongId?.let { id ->
                val uri = playerState.currentUri
                if (uri == null) {
                    // Song-change transition (0.5.97): the new
                    // media item's URI can lag its id by a
                    // refresh tick, which used to null the
                    // whole current song - player controls and
                    // like/dislike row vanished until the next
                    // tick/manual change. An Online song's
                    // display copy (registry, else its
                    // download) keeps the player and thumbs up
                    // through the transition; the playable
                    // queue item in the service is untouched.
                    return@let OnlineTrackRegistry.songFor(id)
                        ?: downloadTracks.firstOrNull {
                            OnlineId.idFor(it.videoId) == id
                        }?.toSong(context)
                }
                Song(
                    id = id,
                    title = playerState.title ?: "Unknown title",
                    artist = playerState.artist ?: "Unknown artist",
                    album = playerState.album ?: "",
                    albumId = 0L,
                    durationMs = playerState.durationMs,
                    uri = uri,
                    // Truthful source: an OnlineId song is a
                    // YouTube Music song even in this fallback
                    // copy, so online-only UI (like/dislike,
                    // lyrics source) treats it as one at once
                    // on song change instead of as a device
                    // song until some later recomposition.
                    source = if (OnlineId.isOnlineId(id)) {
                        "YouTube Music"
                    } else {
                        "Internal"
                    },
                    storage = if (OnlineId.isOnlineId(id)) {
                        "Online"
                    } else {
                        com.dparadox.hibiki.data.Song
                            .SOURCE_INTERNAL
                    },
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
                if (generation != onlinePlayGeneration) return@launch
                val (song, _) = resolveOne(candidate)
                if (song != null) {
                    // Register queued tracks too (0.5.97), not
                    // only the tapped one: the player resolves
                    // a song's videoId (like/dislike row,
                    // lyrics, re-resolve) through the registry,
                    // so a queue-advanced song that was never
                    // tapped had no videoId and its thumbs
                    // stayed hidden until the user manually
                    // picked a song again. Persisted, so it
                    // also survives the activity recreate an
                    // identity switch performs.
                    OnlineTrackRegistry.register(context, candidate)
                    controller.addToQueue(song)
                }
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
                // App header (0.5.94 centering fix). This is a
                // plain Box, not a Material TopAppBar: the
                // TopAppBar title slot is NOT the full screen
                // width (it starts after a title inset and ends
                // before the actions), so centering inside that
                // slot - even with a start padding meant to
                // balance the Settings gear - left the Blazify
                // logo/wordmark visibly off-centre against the
                // punch-hole camera. Here the Blazify group is
                // centred inside symmetric 56 dp side insets
                // (48 dp Settings touch target + 8 dp), so its
                // centre is the exact screen centre no matter
                // what sits on the right. Main/Waifu keep their
                // left-aligned slim header by design, with the
                // same end clearance so the wordmark/tagline
                // truncate instead of sliding under the gear at
                // large font scales. The status-bar inset is
                // applied explicitly (the TopAppBar used to do
                // it), so nothing overlaps the punch hole or
                // status icons, and the bar grows past 64 dp
                // instead of clipping at very large fonts.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .heightIn(min = 64.dp)
                        .padding(vertical = 4.dp)
                ) {
                    if (blazifyIdentity) {
                        // Blazify top bar (0.5.87): the logo
                        // and wordmark sit in the centre,
                        // settings on the right - the header
                        // arrangement of the reference design.
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .fillMaxWidth()
                                .padding(horizontal = 56.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {
                                Image(
                                    painter = painterResource(
                                        R.drawable.hibiki_logo
                                    ),
                                    contentDescription =
                                        "Hibiki logo",
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Hibiki",
                                    style = MaterialTheme
                                        .typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    // Cap the wordmark to the
                                    // space left between the
                                    // symmetric insets so a
                                    // huge font scale ellipsizes
                                    // it instead of pushing the
                                    // group off-centre or under
                                    // the Settings gear.
                                    modifier = Modifier.weight(
                                        1f, fill = false
                                    )
                                )
                            }
                        }
                    } else {
                        // Main-layout top bar (0.5.88):
                        // slim header - ringed logo,
                        // wordmark and tagline from the
                        // approved mockup. Settings sits
                        // in an outline circle on the
                        // right. Waifu Theme (0.5.90) keeps
                        // this structure but the ringed
                        // logo is the character logo and
                        // the tagline stays the waifu one,
                        // so the signature is not lost.
                        Row(
                            verticalAlignment =
                                Alignment.CenterVertically,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 64.dp)
                        ) {
                            Image(
                                painter = painterResource(
                                    if (LocalWaifuTheme.current) {
                                        logoResFor(companion)
                                    } else {
                                        R.drawable.hibiki_logo
                                    }
                                ),
                                contentDescription =
                                    "Hibiki logo",
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .border(
                                        1.5.dp,
                                        MaterialTheme
                                            .colorScheme
                                            .primary,
                                        CircleShape
                                    )
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Hibiki",
                                    style = MaterialTheme
                                        .typography
                                        .titleLarge,
                                    fontWeight =
                                        FontWeight.Bold,
                                    maxLines = 1,
                                    overflow =
                                        TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (
                                        LocalWaifuTheme.current
                                    ) {
                                        "響き · let it resonate"
                                    } else {
                                        "MUSIC, QUIETLY YOURS"
                                    },
                                    style = MaterialTheme
                                        .typography
                                        .labelSmall,
                                    color = MaterialTheme
                                        .colorScheme
                                        .onSurfaceVariant,
                                    maxLines = 1,
                                    overflow =
                                        TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = {
                            guardEqExit { showSettings = true }
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 4.dp)
                            .then(
                                if (mainIdentity) {
                                    Modifier
                                        .clip(CircleShape)
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme
                                                .outlineVariant,
                                            CircleShape
                                        )
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = "Settings"
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (!showNowPlaying && !showSettings && !showDownloads) {
                // Gesture-bar clearance (0.5.85): the whole
                // bottom stack sits above the system gesture
                // bar by its real inset plus a clear margin, so
                // nav labels are never cramped under the gesture
                // pill. The Scaffold measures this column, so
                // content bottom padding stays correct whether
                // the nav is shown or scroll-hidden.
                val navBarInset = WindowInsets.navigationBars
                    .asPaddingValues().calculateBottomPadding()
                Column(
                    modifier = Modifier.padding(
                        // Blazify's flat nav bar runs to the
                        // bottom edge (inset only); the floating
                        // pill keeps its clear margin.
                        bottom = navBarInset +
                            if (blazifyIdentity) 0.dp else 12.dp
                    )
                ) {
                    // Resolving indicator (0.5.38): while the
                    // tapped Online track's stream URL is being
                    // resolved, the user sees this instead of a
                    // dead screen. It never replaces the
                    // mini-player; it sits above it and clears
                    // on play/fail.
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
                                .padding(
                                    horizontal = if (blazifyIdentity) {
                                        8.dp
                                    } else {
                                        16.dp
                                    }
                                )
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
                        Spacer(Modifier.height(8.dp))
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
                                onNext = { controller.next() },
                                onPrevious = { controller.previous() },
                                isFavorite = song.id in favorites,
                                onToggleFavorite = {
                                    toggleFavorite(song)
                                },
                                shuffleEnabled =
                                    playerState.shuffleEnabled,
                                onToggleShuffle = {
                                    controller.toggleShuffle()
                                }
                            )
                        }
                    }
                    // Bottom navigation. Scroll-hide behaviour
                    // (0.5.84) is unchanged in every identity:
                    // hides on scroll down, floats back on
                    // scroll up, mini player always stays and
                    // slides down into the freed space.
                    //
                    // Waifu / Hibiki Main (0.5.85): comfortable
                    // floating pill - 68 dp tall, 16 dp side
                    // margins aligned with the mini player,
                    // 10 dp gap above it, icon + label with
                    // real padding, selected tab is a filled
                    // pill behind icon and label together.
                    //
                    // Blazify (0.5.87): a flat bar fixed to the
                    // bottom edge, not a floating pill - full
                    // width, 64 dp tall, solid surface with a
                    // hairline on top, the selected indicator
                    // is a pill behind the icon only with the
                    // label below it, and the tabs read Home /
                    // Library / Equalizer.
                    AnimatedVisibility(
                        visible = navVisibleState.value,
                        enter = slideInVertically(
                            animationSpec = tween(260),
                            initialOffsetY = { it }
                        ) + fadeIn(tween(260)) +
                            expandVertically(tween(260)),
                        exit = slideOutVertically(
                            animationSpec = tween(220),
                            targetOffsetY = { it }
                        ) + fadeOut(tween(220)) +
                            shrinkVertically(tween(220))
                    ) {
                    Column {
                    Spacer(
                        Modifier.height(
                            if (blazifyIdentity) 8.dp else 10.dp
                        )
                    )
                    if (blazifyIdentity) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(
                                    MaterialTheme.colorScheme
                                        .outlineVariant
                                )
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(
                                horizontal = if (blazifyIdentity) {
                                    0.dp
                                } else {
                                    16.dp
                                }
                            )
                            .fillMaxWidth()
                            .height(
                                if (blazifyIdentity) 64.dp else 68.dp
                            )
                            .clip(
                                RoundedCornerShape(
                                    if (blazifyIdentity) 0.dp
                                    else 34.dp
                                )
                            )
                            .background(
                                if (blazifyIdentity) {
                                    MaterialTheme.colorScheme.surface
                                } else {
                                    com.dparadox.hibiki.ui
                                        .glassCardColor(
                                            MaterialTheme.colorScheme
                                                .surfaceContainer
                                        )
                                }
                            )
                            .then(
                                if (blazifyIdentity) {
                                    Modifier
                                } else {
                                    Modifier.liquidGlass(
                                        RoundedCornerShape(34.dp)
                                    )
                                }
                            )
                            .then(
                                // Main-layout pill (0.5.88):
                                // hairline outline so the
                                // floating nav reads on the
                                // canvas / waifu background in
                                // Light, Dark and AMOLED.
                                if (mainIdentity) {
                                    Modifier.border(
                                        1.dp,
                                        MaterialTheme.colorScheme
                                            .outlineVariant,
                                        RoundedCornerShape(34.dp)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .padding(
                                horizontal = if (blazifyIdentity) {
                                    8.dp
                                } else {
                                    6.dp
                                },
                                vertical = 4.dp
                            )
                    ) {
                        val navTabs = listOf(
                            Triple(
                                HibikiTab.ONLINE,
                                if (blazifyIdentity) {
                                    Icons.Filled.Home
                                } else {
                                    Icons.Filled.Cloud
                                },
                                if (blazifyIdentity) "Home"
                                else "Online"
                            ),
                            Triple(
                                HibikiTab.LIBRARY,
                                Icons.Filled.LibraryMusic,
                                "Library"
                            ),
                            Triple(
                                HibikiTab.EQUALIZER,
                                Icons.Filled.GraphicEq,
                                "Equalizer"
                            )
                        )
                        navTabs.forEach { (navTab, navIcon, navLabel) ->
                            val navSelected = tab == navTab
                            if (blazifyIdentity) {
                                val navColor = if (navSelected) {
                                    MaterialTheme.colorScheme
                                        .onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme
                                        .onSurfaceVariant
                                }
                                Column(
                                    horizontalAlignment =
                                        Alignment.CenterHorizontally,
                                    verticalArrangement =
                                        Arrangement.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable {
                                            tabManuallyChosen = true
                                            if (navTab ==
                                                HibikiTab.EQUALIZER
                                            ) {
                                                tab = navTab
                                            } else {
                                                guardEqExit { tab = navTab }
                                            }
                                        }
                                ) {
                                    Box(
                                        contentAlignment =
                                            Alignment.Center,
                                        modifier = Modifier
                                            .width(58.dp)
                                            .height(32.dp)
                                            .clip(
                                                RoundedCornerShape(16.dp)
                                            )
                                            .background(
                                                if (navSelected) {
                                                    MaterialTheme
                                                        .colorScheme
                                                        .primaryContainer
                                                } else {
                                                    androidx.compose.ui
                                                        .graphics.Color
                                                        .Transparent
                                                }
                                            )
                                    ) {
                                        Icon(
                                            navIcon,
                                            contentDescription = navLabel,
                                            tint = navColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = navLabel,
                                        style = MaterialTheme.typography
                                            .labelMedium,
                                        color = if (navSelected) {
                                            MaterialTheme.colorScheme
                                                .onSurface
                                        } else {
                                            MaterialTheme.colorScheme
                                                .onSurfaceVariant
                                        },
                                        fontWeight = if (navSelected) {
                                            FontWeight.SemiBold
                                        } else {
                                            FontWeight.Normal
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                val navColor = if (navSelected) {
                                    // Main layout: filled pill
                                    // (sakura in Main, companion
                                    // primary in Waifu) takes the
                                    // paired onPrimary.
                                    MaterialTheme.colorScheme
                                        .onPrimary
                                } else {
                                    MaterialTheme.colorScheme
                                        .onSurfaceVariant
                                }
                                Column(
                                    horizontalAlignment =
                                        Alignment.CenterHorizontally,
                                    verticalArrangement =
                                        Arrangement.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(28.dp))
                                        .background(
                                            if (navSelected) {
                                                MaterialTheme
                                                    .colorScheme
                                                    .primary
                                            } else {
                                                androidx.compose.ui.graphics
                                                    .Color.Transparent
                                            }
                                        )
                                        .clickable {
                                            tabManuallyChosen = true
                                            if (navTab ==
                                                HibikiTab.EQUALIZER
                                            ) {
                                                tab = navTab
                                            } else {
                                                guardEqExit { tab = navTab }
                                            }
                                        }
                                        .padding(vertical = 6.dp)
                                ) {
                                    Icon(
                                        navIcon,
                                        contentDescription = navLabel,
                                        tint = navColor,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = navLabel,
                                        style = MaterialTheme.typography
                                            .labelMedium,
                                        color = navColor,
                                        fontWeight = if (navSelected) {
                                            FontWeight.SemiBold
                                        } else {
                                            FontWeight.Normal
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    }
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
                // Observe every tab list's scroll for the
                // floating nav hide/show (0.5.84).
                .nestedScroll(navScrollConnection)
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
            }
            // Bottom visualizer: inside Now Playing it is
            // drawn by NowPlayingScreen itself (0.5.92),
            // above every identity background (Blazify's
            // opaque artwork gradient used to cover the copy
            // drawn here behind the screen, so it never
            // played in that identity) and behind the
            // controls. Outside Now Playing the overlay below
            // still draws it. Not in Settings, which has its
            // own preview.
            val visSettings by VisualizerSettingsStore.settings.collectAsState()
            if (!showSettings && !(showDownloads && !showNowPlaying)) AnimatedContent(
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
                                onClose = { tab = homeTab },
                                // Pitch / Reverse live in the
                                // Equalizer screen (0.5.99),
                                // every identity; same
                                // controller state/callbacks
                                // the player controls used.
                                pitchSemitones =
                                    playerState.pitchSemitones,
                                reverse = playerState.reverse,
                                reversePreparing =
                                    playerState.reversePreparing,
                                hasCurrentSong =
                                    currentSong != null,
                                onSetPitch = {
                                    controller.setPitchSemitones(it)
                                },
                                onToggleReverse = {
                                    controller.toggleReverse()
                                }
                            )
                        }
                    }
                }
            }
            // Outside Now Playing the wave stays an overlay
            // as before (0.5.89).
            if (visSettings.enabled && currentSong != null &&
                !showSettings && !showNowPlaying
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
    onNext: () -> Unit,
    onPrevious: () -> Unit = {},
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    shuffleEnabled: Boolean = false,
    onToggleShuffle: () -> Unit = {}
) {
    // Blazify mini player (0.5.87) is a different arrangement:
    // a full-width capsule in the accent container colour,
    // circular artwork with a progress ring, outline-circle
    // previous / play-pause / next buttons and a thin progress
    // line along the bottom edge. Waifu / Main keep their
    // progress-ring mini player below.
    if (LocalDesignIdentity.current == DesignIdentity.BLAZIFY) {
        BlazifyMiniPlayer(
            song = song,
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            onOpen = onOpen,
            onTogglePlayPause = onTogglePlayPause,
            onNext = onNext,
            onPrevious = onPrevious
        )
        return
    }
    // Progress fraction, division guarded (0.5.79).
    val targetProgress = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    // Smooth interpolation between position updates: each new
    // position animates linearly to the next expected one, so
    // the ring fills continuously (Pixel loading style).
    // Song change or a seek (big jump) snaps instead.
    val ringProgress = remember { Animatable(targetProgress) }
    var lastSongId by remember { mutableStateOf(song.id) }
    LaunchedEffect(song.id, targetProgress, isPlaying) {
        val jumped = song.id != lastSongId ||
            kotlin.math.abs(targetProgress - ringProgress.value) > 0.08f
        lastSongId = song.id
        if (jumped || !isPlaying) {
            ringProgress.snapTo(targetProgress)
        } else {
            ringProgress.animateTo(
                targetValue = targetProgress,
                animationSpec = tween(
                    durationMillis = 1000,
                    easing = LinearEasing
                )
            )
        }
    }
    // Main-layout mini player (0.5.88); Waifu Theme (0.5.90)
    // uses the same structure - glassCardColor keeps it
    // see-through over the pose background there, and the
    // filled play circle takes the companion primary.
    // (Blazify returned above, so this is Main + Waifu only.)
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = com.dparadox.hibiki.ui.glassCardColor(
                MaterialTheme.colorScheme.surfaceContainerHigh
            )
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary
                .copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .liquidGlass(RoundedCornerShape(28.dp))
            .clickable { onOpen() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Circular thumbnail with a progress ring around
            // it (0.5.79), replacing the plain bottom line.
            Box(
                modifier = Modifier.size(52.dp),
                contentAlignment = Alignment.Center
            ) {
                val ringColor = MaterialTheme.colorScheme.primary
                val trackColor = MaterialTheme.colorScheme
                    .onSurfaceVariant.copy(alpha = 0.25f)
                val progress = ringProgress.value.coerceIn(0f, 1f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 3.5.dp.toPx()
                    val inset = stroke / 2f
                    val arcSize = androidx.compose.ui.geometry.Size(
                        size.width - stroke,
                        size.height - stroke
                    )
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = androidx.compose.ui.geometry
                            .Offset(inset, inset),
                        size = arcSize,
                        style = androidx.compose.ui.graphics
                            .drawscope.Stroke(
                                width = stroke,
                                cap = androidx.compose.ui.graphics
                                    .StrokeCap.Round
                            )
                    )
                    if (progress > 0f) {
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            topLeft = androidx.compose.ui.geometry
                                .Offset(inset, inset),
                            size = arcSize,
                            style = androidx.compose.ui.graphics
                                .drawscope.Stroke(
                                    width = stroke,
                                    cap = androidx.compose.ui.graphics
                                        .StrokeCap.Round
                                )
                        )
                    }
                }
                // Real album art when the song has it (waifu
                // mode included); companion face fallback.
                AlbumArt(
                    song = song, size = 44.dp, cornerRadius = 22.dp,
                    companionFallback = true
                )
            }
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
                    color = MaterialTheme.colorScheme
                        .onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                run {
                    // Slim progress line under the title,
                    // matching the mockup mini player; the
                    // ring around the thumbnail stays.
                    Spacer(Modifier.height(5.dp))
                    LinearProgressIndicator(
                        progress = ringProgress.value
                            .coerceIn(0f, 1f),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme
                            .onSurfaceVariant.copy(alpha = 0.25f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
            }
            run {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (shuffleEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme
                                .onSurfaceVariant
                        },
                        modifier = Modifier.size(22.dp)
                    )
                }
                // Filled play/pause circle (sakura in
                // Main, companion primary in Waifu).
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            MaterialTheme.colorScheme.primary
                        )
                        .clickable { onTogglePlayPause() }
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
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        modifier = Modifier.size(28.dp)
                    )
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) {
                            Icons.Filled.Favorite
                        } else {
                            Icons.Filled.FavoriteBorder
                        },
                        contentDescription = "Favorite",
                        tint = if (isFavorite) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme
                                .onSurfaceVariant
                        },
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

/**
 * Blazify identity mini player (0.5.87): a capsule bar in the
 * accent container colour - circular artwork with a progress
 * ring around it on the left, title/artist in the middle,
 * previous / play-pause / next as outline circles on the
 * right, and a thin progress line clipped to the capsule's
 * bottom edge. Same callbacks, same playback logic as the
 * Waifu/Main mini player.
 */
@Composable
private fun BlazifyMiniPlayer(
    song: Song,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onOpen: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    val progress = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val container = MaterialTheme.colorScheme.primaryContainer
    val onContainer = MaterialTheme.colorScheme.onPrimaryContainer
    Card(
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(
            containerColor = container,
            contentColor = onContainer
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clickable { onOpen() }
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(
                    start = 10.dp, end = 10.dp,
                    top = 8.dp, bottom = 8.dp
                )
            ) {
                // Circular artwork inside its progress ring.
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val ringColor = MaterialTheme.colorScheme.primary
                    val trackColor = onContainer.copy(alpha = 0.25f)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 3.dp.toPx()
                        val inset = stroke / 2f
                        val arcSize =
                            androidx.compose.ui.geometry.Size(
                                size.width - stroke,
                                size.height - stroke
                            )
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft =
                                androidx.compose.ui.geometry
                                    .Offset(inset, inset),
                            size = arcSize,
                            style = androidx.compose.ui.graphics
                                .drawscope.Stroke(
                                    width = stroke,
                                    cap = androidx.compose.ui.graphics
                                        .StrokeCap.Round
                                )
                        )
                        if (progress > 0f) {
                            drawArc(
                                color = ringColor,
                                startAngle = -90f,
                                sweepAngle = 360f * progress,
                                useCenter = false,
                                topLeft =
                                    androidx.compose.ui.geometry
                                        .Offset(inset, inset),
                                size = arcSize,
                                style = androidx.compose.ui.graphics
                                    .drawscope.Stroke(
                                        width = stroke,
                                        cap = androidx.compose.ui
                                            .graphics.StrokeCap.Round
                                    )
                            )
                        }
                    }
                    AlbumArt(
                        song = song, size = 40.dp,
                        cornerRadius = 20.dp,
                        companionFallback = true
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = onContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = onContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                // Outline-circle transport buttons.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .border(
                            1.dp,
                            onContainer.copy(alpha = 0.45f),
                            CircleShape
                        )
                        .clickable { onPrevious() }
                ) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        tint = onContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            MaterialTheme.colorScheme.primary
                        )
                        .clickable { onTogglePlayPause() }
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
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .border(
                            1.dp,
                            onContainer.copy(alpha = 0.45f),
                            CircleShape
                        )
                        .clickable { onNext() }
                ) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = onContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            LinearProgressIndicator(
                progress = progress,
                color = MaterialTheme.colorScheme.primary,
                trackColor = onContainer.copy(alpha = 0.20f),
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
