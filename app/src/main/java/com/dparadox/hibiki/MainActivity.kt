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
import androidx.compose.material3.NavigationBarDefaults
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
import com.dparadox.hibiki.data.ThemeSettingsStore
import com.dparadox.hibiki.data.VisualizerSettingsStore
import com.dparadox.hibiki.player.FloatingVisualizer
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
import com.dparadox.hibiki.ui.CompanionCharacter
import com.dparadox.hibiki.ui.CompanionExpression
import com.dparadox.hibiki.ui.CompanionFace
import com.dparadox.hibiki.ui.LocalWaifuTheme
import com.dparadox.hibiki.ui.logoResFor
import com.dparadox.hibiki.ui.rememberCurrentCompanion
import com.dparadox.hibiki.ui.liquidGlass
import kotlinx.coroutines.launch

private enum class HibikiTab { LIBRARY, EQUALIZER }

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
        FloatingVisualizer.init(this)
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

    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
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
        remember { mutableStateOf<String?>(null) }
    var lastBackPressMs by remember { mutableStateOf(0L) }
    var termsAccepted by remember {
        mutableStateOf(prefs.acceptedTermsVersion() >= HIBIKI_TERMS_VERSION)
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

    fun reloadLibrary() {
        scope.launch {
            songs = MusicRepository.loadSongs(context, librarySettings)
            favorites = prefs.favorites()
            recents = prefs.recents()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasAudioPermission = result[audioPermission] == true ||
            ContextCompat.checkSelfPermission(context, audioPermission) ==
            PackageManager.PERMISSION_GRANTED
        if (hasAudioPermission) reloadLibrary()
    }

    LaunchedEffect(termsAccepted) {
        controller.connect()
        if (!termsAccepted) return@LaunchedEffect
        if (hasAudioPermission) {
            reloadLibrary()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS)
                )
            }
        } else {
            val wanted = mutableListOf(audioPermission)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                wanted.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            permissionLauncher.launch(wanted.toTypedArray())
        }
    }
    DisposableEffect(Unit) {
        onDispose { controller.release() }
    }

    val playerState by controller.state.collectAsState()
    val currentSong = remember(songs, playerState.currentSongId) {
        songs.firstOrNull { it.id == playerState.currentSongId }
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
            }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }

    LaunchedEffect(librarySettings) {
        if (hasAudioPermission) reloadLibrary()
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
            !termsAccepted ->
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

    if (!hasAudioPermission) {
        PermissionScreen(
            onGrant = {
                val wanted = mutableListOf(audioPermission)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    wanted.add(Manifest.permission.POST_NOTIFICATIONS)
                }
                permissionLauncher.launch(wanted.toTypedArray())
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
            // Bottom visualizer on EVERY screen while playing
            // (library, equalizer, settings, now playing).
            val visSettings by VisualizerSettingsStore.settings.collectAsState()
            if (visSettings.enabled && playerState.isPlaying) {
                BottomWaveVisualizer(
                    isPlaying = true,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height((64f * visSettings.sizeScale).dp)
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
private fun PermissionScreen(onGrant: () -> Unit) {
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
                "no internet permission at all.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onGrant) {
            Text("Allow music access")
        }
    }
}
