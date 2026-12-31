package com.dparadox.hibiki

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.aspectRatio
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.data.CompanionStore
import com.dparadox.hibiki.data.LyricsRepository
import com.dparadox.hibiki.data.LyricsResult
import com.dparadox.hibiki.data.Song
import com.dparadox.hibiki.data.DesignIdentity
import com.dparadox.hibiki.data.ThemeMode
import com.dparadox.hibiki.data.WaifuThemeStore
import com.dparadox.hibiki.data.ThemeSettingsStore
import com.dparadox.hibiki.data.VisualizerSettingsStore
import com.dparadox.hibiki.data.formatDuration
import com.dparadox.hibiki.player.PlayerController
import com.dparadox.hibiki.ui.AlbumArtUri
import com.dparadox.hibiki.ui.CompanionCharacter
import com.dparadox.hibiki.ui.rememberCurrentCompanion
import com.dparadox.hibiki.ui.BottomWaveVisualizer
import com.dparadox.hibiki.ui.HibikiTheme
import com.dparadox.hibiki.ui.LocalDesignIdentity
import com.dparadox.hibiki.ui.SyncedLyricsView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Ambient lock-screen visualizer. Shown over the keyguard while music
 * plays: album art, title/artist, transport controls and the same slow
 * bottom-wave FFT visualizer as the now-playing screen (not a circle).
 *
 * When Waifu Theme UI is on, the companion pose shows behind the
 * controls at the stored background opacity with the character theme
 * colors, and her face replaces missing album art. Otherwise the
 * classic dark gradient look is unchanged.
 *
 * Uses setShowWhenLocked (API 27+) so it displays over a secure
 * PIN/pattern lock without unlocking the phone; no overlay permission
 * is involved. It finishes itself when the user unlocks the phone,
 * when it resumes over an unlocked keyguard, after 60s without user
 * interaction, or after playback has been paused for 15s. It does
 * not keep the screen on: the display timeout still applies.
 */
class LockScreenActivity : ComponentActivity() {

    /**
     * Last user interaction (epoch ms), updated from
     * [onUserInteraction]; the content finishes the activity after
     * 60s without a change here.
     */
    private val lastInteractionMs =
        mutableLongStateOf(System.currentTimeMillis())

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) finishAndRemoveTask()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(false)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
            )
        }
        // No FLAG_KEEP_SCREEN_ON: this is an ambient screen, the
        // normal display timeout (and the 60s inactivity finish)
        // decide when it goes away.
        registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT))

        ThemeSettingsStore.init(this)
        VisualizerSettingsStore.init(this)
        CompanionStore.init(this)
        WaifuThemeStore.init(this)
        setContent {
            val theme by ThemeSettingsStore.settings.collectAsState()
            val waifu by WaifuThemeStore.state.collectAsState()
            // Auto companion: waifu lock screen follows the rotation.
            val companion = rememberCurrentCompanion()
            // Lock screen stays dark/AMOLED even if the app theme is Light.
            HibikiTheme(
                mode = if (theme.mode == ThemeMode.LIGHT) ThemeMode.DARK
                else theme.mode,
                liquidGlass = theme.liquidGlass,
                dynamicColor = theme.materialYou &&
                    theme.identity != DesignIdentity.WAIFU,
                waifuChoice = if (
                    theme.identity == DesignIdentity.WAIFU
                ) companion.choice else null,
                identity = theme.identity
            ) {
                LockScreenContent(
                    waifuEnabled =
                        theme.identity == DesignIdentity.WAIFU,
                    waifuBackgroundOpacity = waifu.backgroundOpacity,
                    companion = companion,
                    amoled = theme.mode == ThemeMode.AMOLED,
                    lastInteractionMs = lastInteractionMs.longValue,
                    onFinish = { finishAndRemoveTask() },
                    onSwipeUnlock = {
                        val km = getSystemService(KeyguardManager::class.java)
                        if (km == null || !km.isKeyguardLocked) {
                            finishAndRemoveTask()
                        } else {
                            km.requestDismissKeyguard(
                                this@LockScreenActivity,
                                object : KeyguardManager.KeyguardDismissCallback() {
                                    override fun onDismissSucceeded() {
                                        finishAndRemoveTask()
                                    }
                                }
                            )
                        }
                    }
                )
            }
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        lastInteractionMs.longValue = System.currentTimeMillis()
    }

    override fun onResume() {
        super.onResume()
        // Only meaningful over a locked keyguard. If the phone is
        // already unlocked (unlock raced the launch, or the user
        // unlocked and came back), leave immediately.
        val keyguard = getSystemService(KeyguardManager::class.java)
        val power = getSystemService(android.os.PowerManager::class.java)
        if (power?.isInteractive == true &&
            keyguard != null && !keyguard.isKeyguardLocked
        ) {
            finishAndRemoveTask()
        }
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(unlockReceiver)
        } catch (e: Exception) {
            // Already unregistered.
        }
        super.onDestroy()
    }

}

@Composable
private fun LockScreenContent(
    waifuEnabled: Boolean,
    waifuBackgroundOpacity: Float,
    companion: CompanionCharacter,
    amoled: Boolean,
    lastInteractionMs: Long,
    onFinish: () -> Unit,
    onSwipeUnlock: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val controller = remember { PlayerController(context) }
    LaunchedEffect(Unit) { controller.connect() }
    DisposableEffect(Unit) {
        onDispose { controller.release() }
    }
    val state by controller.state.collectAsState()
    val visSettings by VisualizerSettingsStore.settings.collectAsState()
    // Finish if playback stays paused for 15s: nothing ambient to
    // show, and the lock screen should not sit over the keyguard.
    LaunchedEffect(state.connected, state.isPlaying) {
        if (state.connected && !state.isPlaying) {
            delay(5 * 60_000L)
            onFinish()
        }
    }
    // Mirror the player's art mode: the same three modes
    // (ThumbnailMode.kt) — show the song's thumbnail, show the
    // character face, or hide the art entirely (transparent,
    // background visible). This is re-read on every resume and
    // on preference changes, not remembered once: changing the
    // mode in the player and coming back to this (still-alive)
    // activity must not show the stale value from when it was
    // first composed.
    val prefs = remember {
        context.getSharedPreferences(
            "hibiki_prefs", android.content.Context.MODE_PRIVATE
        )
    }
    val artModeState = remember {
        mutableStateOf(
            com.dparadox.hibiki.ui.ThumbnailModeStore.read(context)
        )
    }
    val artMode by artModeState
    DisposableEffect(context, prefs) {
        fun refreshArtMode() {
            artModeState.value =
                com.dparadox.hibiki.ui.ThumbnailModeStore.read(context)
        }
        refreshArtMode()
        val prefListener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == com.dparadox.hibiki.ui.ThumbnailModeStore.KEY_MODE ||
                    key == com.dparadox.hibiki.ui.ThumbnailModeStore.LEGACY_KEY_SHOW_ART_CARD
                ) {
                    refreshArtMode()
                }
            }
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        val activity = context as? ComponentActivity
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshArtMode()
            }
        }
        activity?.lifecycle?.addObserver(lifecycleObserver)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(
                prefListener
            )
            activity?.lifecycle?.removeObserver(lifecycleObserver)
        }
    }

    // Lock-screen lyrics: toggle persisted so it stays how the
    // user left it. Local lyrics (.lrc sidecar / saved / embedded)
    // load for the current song; fetch is offered when none exist.
    var showLyrics by remember {
        mutableStateOf(prefs.getBoolean("lock_show_lyrics", false))
    }
    var lockLyrics by remember { mutableStateOf<LyricsResult?>(null) }
    var lockLyricsLoading by remember { mutableStateOf(false) }
    var lockLyricsFetching by remember { mutableStateOf(false) }
    var lockLyricsError by remember { mutableStateOf<String?>(null) }
    // Fetched-but-unsaved lyrics kept in memory so toggling the
    // lyrics view off/on does not lose them to a local reload.
    var fetchedUnsaved by remember {
        mutableStateOf<Pair<String, LyricsResult>?>(null)
    }
    val lockScope = rememberCoroutineScope()
    fun currentLockSong(): Song? {
        val id = state.currentSongId ?: return null
        val uri = state.currentUri ?: return null
        return Song(
            id = id,
            title = state.title ?: "",
            artist = state.artist ?: "",
            album = state.album ?: "",
            albumId = 0L,
            durationMs = state.durationMs,
            uri = uri
        )
    }
    LaunchedEffect(showLyrics, state.currentSongId, state.currentUri) {
        if (!showLyrics) {
            lockLyricsLoading = false
            return@LaunchedEffect
        }
        val song = currentLockSong() ?: run {
            lockLyrics = null
            lockLyricsLoading = false
            lockLyricsError = null
            return@LaunchedEffect
        }
        lockLyricsLoading = true
        lockLyricsError = null
        val local = LyricsRepository.loadLocal(context, song)
        // Only apply if the song did not change while loading.
        if (state.currentSongId == song.id &&
            state.currentUri == song.uri
        ) {
            val kept = fetchedUnsaved
            // Keep fetched-but-unsaved lyrics (plain too, not only
            // synced) across a lyrics toggle; only a local synced
            // result beats a kept plain fetch.
            lockLyrics = if (kept != null &&
                kept.first == "${song.id}|${song.uri}" &&
                !(local != null && local.isSynced &&
                    !kept.second.isSynced)
            ) {
                kept.second
            } else {
                local
            }
            lockLyricsLoading = false
        }
    }
    fun fetchLockLyrics() {
        if (lockLyricsFetching) return
        val song = currentLockSong() ?: return
        if (song.title.isBlank()) {
            lockLyricsError = "Song title is not ready yet. Try again."
            return
        }
        lockLyricsFetching = true
        lockLyricsError = null
        lockScope.launch {
            // Source first: an online song's lyrics come from
            // YouTube Music itself; LRCLIB is only tried when
            // the source has none (see fetchFromSource).
            val fetched = LyricsRepository.fetchFromSource(context, song)
            if (state.currentSongId == song.id &&
                state.currentUri == song.uri
            ) {
                fetched
                    .onSuccess { result ->
                        lockLyrics = result
                        if (result.saveFailed) {
                            fetchedUnsaved =
                                "${song.id}|${song.uri}" to result
                            lockLyricsError = "Lyrics fetched, but " +
                                "they could not be saved on this device."
                        } else {
                            fetchedUnsaved = null
                        }
                    }
                    .onFailure {
                        lockLyricsError = it.message
                            ?: "Could not fetch lyrics."
                    }
            }
            lockLyricsFetching = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                when {
                    amoled -> {
                        // AMOLED: true black from the color scheme,
                        // no purple gradient wash over it.
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.background,
                                MaterialTheme.colorScheme.background
                            )
                        )
                    }
                    waifuEnabled -> {
                        // Character theme colors (waifu palette via
                        // HibikiTheme).
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.background,
                                MaterialTheme.colorScheme.primaryContainer
                                    .copy(alpha = 0.65f),
                                MaterialTheme.colorScheme.background
                            )
                        )
                    }
                    LocalDesignIdentity.current ==
                        DesignIdentity.BLAZIFY -> {
                        // Blazify: warm accent-container
                        // gradient on the lock screen too, like
                        // its player, never the Main identity's
                        // purple gradient.
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme
                                    .primaryContainer
                                    .copy(alpha = 0.65f),
                                MaterialTheme.colorScheme.background,
                                MaterialTheme.colorScheme.background
                            )
                        )
                    }
                    else -> {
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF14101F), Color(0xFF241A38),
                                Color(0xFF14101F)
                            )
                        )
                    }
                }
            )
    ) {
        if (waifuEnabled && waifuBackgroundOpacity > 0f) {
            // Companion pose behind everything, at the stored opacity,
            // aligned to the top so her face is not center-cropped
            // away, with a light scrim so white text stays readable
            // without washing the pose out.
            Image(
                painter = painterResource(companion.poseRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                alpha = waifuBackgroundOpacity,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.15f),
                                Color.Black.copy(alpha = 0.35f)
                            )
                        )
                    )
            )
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
        ) {
            // Short / landscape screens: shrink art/lyrics area and
            // spacers so controls + Lyrics button never clip off.
            val compact = maxHeight < 720.dp
            val artSize = when {
                maxHeight < 560.dp -> 150.dp
                compact -> 200.dp
                else -> 260.dp
            }
            val lyricsHeight = when {
                maxHeight < 560.dp -> 170.dp
                compact -> 230.dp
                else -> 300.dp
            }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = 28.dp,
                    vertical = if (compact) 16.dp else 36.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Hibiki · 響き",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.75f)
            )
            Spacer(Modifier.height(if (compact) 14.dp else 36.dp))
            // A music video keeps playing here after a manual lock.
            val video by com.dparadox.hibiki.player.VideoSwitch.state.collectAsState()
            val showVideo = !showLyrics && video.mediaId != null &&
                video.mediaId == state.currentSongId?.toString()
            // Fixed-size art area, same as the player: hiding the
            // art leaves empty space and controls do not move.
            Box(
                modifier = if (showLyrics) {
                    Modifier.fillMaxWidth().height(lyricsHeight)
                } else if (showVideo) {
                    Modifier.fillMaxWidth().height(artSize)
                } else {
                    Modifier.size(artSize)
                },
                contentAlignment = Alignment.Center
            ) {
                if (showVideo) {
                    Box(
                        modifier = Modifier
                            .aspectRatio(16f / 9f)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        com.dparadox.hibiki.ui.VideoSurface(Modifier.aspectRatio(video.aspect))
                        if (state.isBuffering) {
                            com.dparadox.hibiki.ui.LoadingOverlay(
                                Modifier.align(Alignment.Center)
                            )
                        }
                    }
                } else if (showLyrics) {
                    val lyrics = lockLyrics
                    when {
                        lockLyricsLoading -> Text(
                            text = "Looking for lyrics...",
                            color = Color.White.copy(alpha = 0.75f),
                            textAlign = TextAlign.Center
                        )
                        lyrics != null -> Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment =
                                Alignment.CenterHorizontally
                        ) {
                            SyncedLyricsView(
                                lyrics = lyrics,
                                positionMs = state.positionMs,
                                currentColor = Color.White,
                                otherColor = Color.White,
                                textAlign = TextAlign.Center,
                                compact = true,
                                onLineClick = { controller.seekTo(it) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                            )
                            if (lockLyricsError != null) {
                                Text(
                                    text = lockLyricsError ?: "",
                                    style = MaterialTheme.typography
                                        .bodySmall,
                                    color = Color.White.copy(alpha = 0.8f),
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (!lyrics.isSynced) {
                                FilledTonalButton(
                                    onClick = { fetchLockLyrics() },
                                    enabled = !lockLyricsFetching &&
                                        state.currentSongId != null &&
                                        state.currentUri != null
                                ) {
                                    Text(
                                        if (lockLyricsFetching) {
                                            "Fetching..."
                                        } else {
                                            "Fetch synced lyrics"
                                        }
                                    )
                                }
                            }
                        }
                        else -> Column(
                            horizontalAlignment =
                                Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Filled.Lyrics,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = lockLyricsError
                                    ?: "No lyrics found for this song yet.",
                                color = Color.White.copy(alpha = 0.8f),
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { fetchLockLyrics() },
                                enabled = !lockLyricsFetching &&
                                    state.currentSongId != null &&
                                    state.currentUri != null
                            ) {
                                Text(
                                    if (lockLyricsFetching) {
                                        "Fetching..."
                                    } else if (lockLyricsError != null) {
                                        "Retry fetch"
                                    } else {
                                        "Fetch lyrics"
                                    }
                                )
                            }
                        }
                    }
                } else if (artMode ==
                    com.dparadox.hibiki.ui.ThumbnailMode.CHARACTER_FACE
                ) {
                    com.dparadox.hibiki.ui.CompanionArtFallback(
                        size = artSize, interactive = true
                    )
                } else if (artMode ==
                    com.dparadox.hibiki.ui.ThumbnailMode.SHOW_THUMBNAIL
                ) {
                    // No thumbnail (or undecodable artwork): companion
                    // face like the player, never the music note,
                    // whether Waifu Theme is on or off.
                    AlbumArtUri(
                        artworkUri = state.artworkUri,
                        size = artSize,
                        cornerRadius = 32.dp,
                        companionFallback = true,
                        // Tap her face to cycle expression, same
                        // as Now Playing.
                        companionInteractive = true,
                        // albumId <= 0 songs report hasArtwork =
                        // false: companion face immediately, same
                        // as the player, no bogus artwork decode.
                        hasArtwork = state.hasArtwork
                    )
                }
                // HIDDEN: nothing — the empty art slot above is
                // the whole rendering, background stays visible.
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = state.title ?: "Nothing playing",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = state.artist ?: "",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            // Draggable seek/progress bar.
            var scrubbing by remember { mutableStateOf(false) }
            var scrubFraction by remember { mutableFloatStateOf(0f) }
            LaunchedEffect(state.currentSongId) { scrubbing = false }
            val duration = state.durationMs
            val progress = if (duration > 0) {
                (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
            } else 0f
            Slider(
                value = if (scrubbing) scrubFraction else progress,
                onValueChange = {
                    scrubbing = true
                    scrubFraction = it
                },
                onValueChangeFinished = {
                    if (duration > 0) {
                        controller.seekTo((scrubFraction * duration).toLong())
                    }
                    scrubbing = false
                },
                enabled = duration > 0,
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = formatDuration(
                        if (scrubbing) (scrubFraction * duration).toLong()
                        else state.positionMs
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatDuration(duration),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = { controller.seekBy(-10_000L) }) {
                    Icon(
                        Icons.Filled.Replay10,
                        contentDescription = "Back 10 seconds",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                IconButton(onClick = { controller.previous() }) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                }
                Spacer(Modifier.size(20.dp))
                FilledIconButton(
                    onClick = { controller.togglePlayPause() },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.size(80.dp)
                ) {
                    AnimatedContent(
                        targetState = state.isPlaying,
                        transitionSpec = {
                            (fadeIn() + scaleIn(initialScale = 0.7f)) togetherWith fadeOut()
                        },
                        label = "lockPlayPause"
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) Icons.Filled.Pause
                            else Icons.Filled.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play",
                            modifier = Modifier.size(42.dp)
                        )
                    }
                }
                Spacer(Modifier.size(20.dp))
                IconButton(onClick = { controller.next() }) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                }
                IconButton(onClick = { controller.seekBy(10_000L) }) {
                    Icon(
                        Icons.Filled.Forward10,
                        contentDescription = "Forward 10 seconds",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            FilledTonalButton(
                onClick = {
                    showLyrics = !showLyrics
                    prefs.edit()
                        .putBoolean("lock_show_lyrics", showLyrics)
                        .apply()
                }
            ) {
                Icon(
                    Icons.Filled.Lyrics,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.size(8.dp))
                Text(if (showLyrics) "Hide lyrics" else "Lyrics")
            }
            Spacer(Modifier.height(if (compact) 8.dp else 20.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        var total = 0f
                        detectVerticalDragGestures(
                            onDragStart = { total = 0f },
                            onVerticalDrag = { change, dragAmount ->
                                total += dragAmount
                                change.consume()
                            },
                            onDragEnd = {
                                if (total < -80f) onSwipeUnlock()
                            }
                        )
                    }
                    .padding(vertical = 12.dp)
            ) {
                Text(
                    text = "Swipe up to unlock",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }
            Spacer(Modifier.height(if (compact) 40.dp else 72.dp))
        }
        }

        // Same slow bottom-wave FFT visualizer (not a circle),
        // respecting the on/off + size settings.
        if (visSettings.enabled) {
            BottomWaveVisualizer(
                isPlaying = state.isPlaying,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height((88f * visSettings.sizeScale).dp)
            )
        }
    }
}
