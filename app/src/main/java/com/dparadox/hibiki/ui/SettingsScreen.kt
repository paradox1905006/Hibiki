package com.dparadox.hibiki.ui

import android.app.NotificationManager
import android.content.ComponentName
import android.os.Build
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.dparadox.hibiki.data.CompanionChoice
import com.dparadox.hibiki.data.CompanionStore
import com.dparadox.hibiki.data.WaifuThemeStore
import com.dparadox.hibiki.data.HibikiPrefs
import com.dparadox.hibiki.data.LibraryMode
import com.dparadox.hibiki.data.LibrarySettingsStore
import com.dparadox.hibiki.data.libraryFolderDisplayPath
import com.dparadox.hibiki.data.ThemeMode
import com.dparadox.hibiki.data.ThemeSettingsStore
import com.dparadox.hibiki.data.UpdateChecker
import com.dparadox.hibiki.data.VisualizerColorMode
import com.dparadox.hibiki.data.VisualizerSettingsStore
import com.dparadox.hibiki.data.VisualizerStyle
import com.dparadox.hibiki.player.FloatingVisualizer
import com.dparadox.hibiki.player.HibikiWidgets
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dedicated Settings screen (gear icon, top corner). ALL app settings
 * live here: theme, visualizer, floating overlay permission and the
 * lock-screen visualizer. The Equalizer screen stays EQ-only.
 */
/**
 * The 8 Settings categories (2026-12-26 redesign): the long single
 * scroll is now a short menu, each row opening its own compact page.
 * Launcher icon lives inside Companion (it's per-character), so the
 * page count matches the categories asked for: Companion,
 * Stats, Appearance, Visualizer, Lock, Widgets, Library,
 * Updates, About.
 */
private enum class SettingsPage {
    ROOT, COMPANION, STATS, APPEARANCE, VISUALIZER, LOCK, WIDGETS, LIBRARY, UPDATES, LOGS, ABOUT
}

private data class SettingsCategory(
    val page: SettingsPage,
    val title: String,
    val subtitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

private val settingsCategories = listOf(
    SettingsCategory(
        SettingsPage.COMPANION, "Companion",
        "Character, waifu theme, launcher icon", Icons.Filled.Face
    ),
    SettingsCategory(
        SettingsPage.STATS, "Stats",
        "Listening time and most played song", Icons.Filled.BarChart
    ),
    SettingsCategory(
        SettingsPage.APPEARANCE, "Appearance",
        "Light/Dark/AMOLED, Liquid Glass", Icons.Filled.Palette
    ),
    SettingsCategory(
        SettingsPage.VISUALIZER, "Visualizer",
        "Style, colour and sensitivity", Icons.Filled.GraphicEq
    ),
    SettingsCategory(
        SettingsPage.LOCK, "Lock screen",
        "Lock-screen visualizer", Icons.Filled.Lock
    ),
    SettingsCategory(
        SettingsPage.WIDGETS, "Widgets",
        "Home screen widgets", Icons.Filled.Widgets
    ),
    SettingsCategory(
        SettingsPage.LIBRARY, "Library",
        "Folders and library source", Icons.Filled.LibraryMusic
    ),
    SettingsCategory(
        SettingsPage.UPDATES, "Updates",
        "Check for updates", Icons.Filled.SystemUpdate
    ),
    SettingsCategory(
        SettingsPage.LOGS, "Logs",
        "App events, errors and retries", Icons.Filled.List
    ),
    SettingsCategory(
        SettingsPage.ABOUT, "About",
        "Version, terms and links", Icons.Filled.Info
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        ThemeSettingsStore.init(context)
        VisualizerSettingsStore.init(context)
        CompanionStore.init(context)
    }
    var page by remember { mutableStateOf(SettingsPage.ROOT) }
    // Back goes to the category menu first, then out of Settings,
    // same two-step feel as a normal Settings app.
    BackHandler(enabled = page != SettingsPage.ROOT) { page = SettingsPage.ROOT }

    Box(modifier = modifier.fillMaxSize()) {
        if (page == SettingsPage.ROOT) {
            SettingsRootMenu(onClose = onClose, onOpen = { page = it })
        } else {
            SettingsSubPage(page = page, onBack = { page = SettingsPage.ROOT })
        }
    }
}

@Composable
private fun SettingsRootMenu(
    onClose: () -> Unit,
    onOpen: (SettingsPage) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
            }
            Column {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Companion, theme, visualizer and display options",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        settingsCategories.forEach { category ->
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = glassCardColor(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .liquidGlass(RoundedCornerShape(20.dp))
                    .clickable { onOpen(category.page) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    Icon(
                        category.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = category.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = category.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun SettingsSubPage(
    page: SettingsPage,
    onBack: () -> Unit
) {
    val category = settingsCategories.firstOrNull { it.page == page }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back to Settings")
            }
            Column {
                Text(
                    text = category?.title ?: "Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                if (category != null) {
                    Text(
                        text = category.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        when (page) {
            SettingsPage.COMPANION -> {
                CompanionSettingsSection()
                Spacer(Modifier.height(22.dp))
                SettingsHeader("Launcher icon")
                LauncherIconSection()
            }
            SettingsPage.STATS -> StatsSettingsSection()
            SettingsPage.APPEARANCE -> AppearanceSettingsSection()
            SettingsPage.VISUALIZER -> VisualizerSettingsSection()
            SettingsPage.LOCK -> LockScreenToggle()
            SettingsPage.WIDGETS -> WidgetSettingsSection()
            SettingsPage.LIBRARY -> LibrarySettingsSection()
            SettingsPage.UPDATES -> UpdateSettingsSection()
            SettingsPage.LOGS -> LogsSettingsSection()
            SettingsPage.ABOUT -> AboutSettingsSection()
            SettingsPage.ROOT -> {}
        }
        Spacer(Modifier.height(48.dp))
    }
}

@Composable
private fun AppearanceSettingsSection() {
    val context = LocalContext.current
    val theme by ThemeSettingsStore.settings.collectAsState()
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
        ),
        modifier = Modifier.fillMaxWidth()
            .liquidGlass(RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = "Theme",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = theme.mode == ThemeMode.LIGHT,
                    onClick = {
                        ThemeSettingsStore.update(
                            context, theme.copy(mode = ThemeMode.LIGHT)
                        )
                    },
                    label = { Text("Light", maxLines = 1, softWrap = false) }
                )
                FilterChip(
                    selected = theme.mode == ThemeMode.DARK,
                    onClick = {
                        ThemeSettingsStore.update(
                            context, theme.copy(mode = ThemeMode.DARK)
                        )
                    },
                    label = { Text("Dark", maxLines = 1, softWrap = false) }
                )
                FilterChip(
                    selected = theme.mode == ThemeMode.AMOLED,
                    onClick = {
                        ThemeSettingsStore.update(
                            context, theme.copy(mode = ThemeMode.AMOLED)
                        )
                    },
                    label = { Text("AMOLED", maxLines = 1, softWrap = false) }
                )
            }
            Text(
                text = "AMOLED is true black for OLED screens.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Liquid Glass",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Translucent glassy cards with a soft " +
                            "animated sheen. Works with Dark and AMOLED.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = theme.liquidGlass,
                    onCheckedChange = {
                        ThemeSettingsStore.update(
                            context, theme.copy(liquidGlass = it)
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun AboutSettingsSection() {
    val context = LocalContext.current
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
        ),
        modifier = Modifier.fillMaxWidth()
            .liquidGlass(RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            // Version always from the installed app info,
            // never hardcoded (0.5.68: About showed 0.5.59
            // while 0.5.67 was installed).
            val appVersion = remember {
                try {
                    context.packageManager
                        .getPackageInfo(context.packageName, 0)
                        .versionName ?: ""
                } catch (e: Exception) {
                    ""
                }
            }
            Text(
                text = if (appVersion.isBlank()) "Hibiki"
                else "Hibiki $appVersion",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Music player. Your device library plays " +
                    "without internet; internet is used only to fetch " +
                    "lyrics when you ask, to check GitHub for " +
                    "updates, and for the optional Online " +
                    "(YouTube Music) section, which can sign in " +
                    "with your Google account in-app.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            var showTerms by remember { mutableStateOf(false) }
            if (showTerms) {
                TermsDialog(onDismiss = { showTerms = false })
            }
            TextButton(onClick = { showTerms = true }) {
                Text("Terms & Conditions")
            }
            TextButton(onClick = {
                try {
                    context.startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(
                                "https://github.com/paradox1905006/Hibiki"
                            )
                        )
                    )
                } catch (e: Exception) { }
            }) { Text("GitHub repository") }
            TextButton(onClick = {
                try {
                    context.startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(
                                "https://t.me/Parad0x1905006"
                            )
                        )
                    )
                } catch (e: Exception) { }
            }) { Text("Telegram") }
        }
    }
}


/**
 * GitHub update check: manual "Check for updates" plus an automatic
 * check every 3 hours (toggle). A newer release shows Update now
 * (opens the GitHub release page in the browser) / Remind later.
 */
@Composable
private fun UpdateSettingsSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var autoCheck by remember {
        mutableStateOf(UpdateChecker.autoCheckEnabled(context))
    }
    var checking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var available by remember {
        mutableStateOf<UpdateChecker.UpdateInfo?>(null)
    }
    val lastCheck = UpdateChecker.lastCheckMs(context)

    available?.let { info ->
        AlertDialog(
            onDismissRequest = { available = null },
            title = { Text("New version available") },
            text = {
                Text(
                    "Hibiki ${info.tag} is available on GitHub. " +
                        "You are on ${UpdateChecker.currentVersion(context)}."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    available = null
                    UpdateChecker.openReleases(context, info.url)
                }) { Text("Update now") }
            },
            dismissButton = {
                TextButton(onClick = {
                    available = null
                    UpdateChecker.remindLater(context)
                    status = "Okay, will remind you later."
                }) { Text("Remind later") }
            }
        )
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
        ),
        modifier = Modifier.fillMaxWidth()
            .liquidGlass(RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Automatic update check",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Check GitHub every 3 hours and notify " +
                            "when a new version is available.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoCheck,
                    onCheckedChange = {
                        autoCheck = it
                        UpdateChecker.setAutoCheckEnabled(context, it)
                    }
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Current version: " +
                    UpdateChecker.currentVersion(context) +
                    if (lastCheck > 0L) {
                        " · Last checked " + SimpleDateFormat(
                            "d MMM, h:mm a", Locale.getDefault()
                        ).format(Date(lastCheck))
                    } else {
                        ""
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            status?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(10.dp))
            Button(
                enabled = !checking,
                onClick = {
                    checking = true
                    status = null
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            UpdateChecker.check(context)
                        }
                        checking = false
                        when (result) {
                            is UpdateChecker.Result.Available ->
                                available = result.info
                            is UpdateChecker.Result.UpToDate ->
                                status = "You are on the latest version."
                            is UpdateChecker.Result.Failed ->
                                status = "Could not check for updates. " +
                                    "Check your internet and try again."
                        }
                    }
                }
            ) {
                Text(if (checking) "Checking..." else "Check for updates")
            }
        }
    }
}

/**
 * Companion character selector: profile-like card showing the
 * current face, name and series, with Auto (rotates every few
 * minutes) plus one tile per character. The chosen face greets
 * the user beside the hero greeting, in the drawer header and on
 * the terms welcome. Persisted via [CompanionStore].
 */
@Composable
private fun CompanionSettingsSection() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { CompanionStore.init(context) }
    val choice by CompanionStore.choice.collectAsState()
    val current = rememberCurrentCompanion()

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
        ),
        modifier = Modifier.fillMaxWidth()
            .liquidGlass(RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CompanionFace(character = current, size = 72.dp, animated = true)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (choice == CompanionChoice.AUTO) {
                            "Auto rotation"
                        } else {
                            current.name
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (choice == CompanionChoice.AUTO) {
                            "Now showing ${current.name} · ${current.series}"
                        } else {
                            current.series
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (choice == CompanionChoice.AUTO) {
                            "Your companion changes automatically every " +
                                "few minutes, Master."
                        } else {
                            "${current.shortName} will greet you every " +
                                "time, Master."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            // Auto + 8 characters in rows of three tiles.
            val options: List<Pair<CompanionChoice, CompanionCharacter>> =
                listOf(CompanionChoice.AUTO to current) +
                    COMPANION_CHARACTERS.map { it.choice to it }
            options.chunked(3).forEach { rowOptions ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    rowOptions.forEach { (optionChoice, character) ->
                        val selected = choice == optionChoice
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                            .copy(alpha = 0.45f)
                                    }
                                )
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .clickable {
                                    CompanionStore.update(context, optionChoice)
                                    // Widgets show the companion face /
                                    // pose / greeting: re-render them
                                    // with the new companion right away.
                                    HibikiWidgets.refreshAll(context)
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp)
                                .semantics {
                                    contentDescription = if (
                                        optionChoice == CompanionChoice.AUTO
                                    ) {
                                        "Auto rotation companion"
                                    } else {
                                        "Companion ${character.name}"
                                    }
                                }
                        ) {
                            CompanionFace(
                                character = character,
                                size = 52.dp,
                                ringWidth = if (selected) 2.dp else 1.dp
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (optionChoice == CompanionChoice.AUTO) {
                                    "Auto"
                                } else {
                                    character.shortName
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) {
                                    FontWeight.Bold
                                } else {
                                    FontWeight.Medium
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    // Keep tile widths even on a short last row.
                    repeat(3 - rowOptions.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(8.dp))
            WaifuThemeControls(currentName = current.shortName)
        }
    }
}

/**
 * "Use Waifu Theme UI" toggle + faint background opacity slider,
 * directly below the companion avatar grid. ON rethemes the whole
 * app to the selected companion (Auto follows the rotation).
 */
@Composable
private fun WaifuThemeControls(currentName: String) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { WaifuThemeStore.init(context) }
    val waifu by WaifuThemeStore.state.collectAsState()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Use Waifu Theme UI",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (waifu.enabled) {
                    "Whole app follows the $currentName theme, Master."
                } else {
                    "Turn on to theme the whole app after your companion."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = waifu.enabled,
            onCheckedChange = { WaifuThemeStore.setEnabled(context, it) }
        )
    }
    if (waifu.enabled) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Background opacity",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${(waifu.backgroundOpacity * 100).toInt()}%",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = waifu.backgroundOpacity,
            onValueChange = { WaifuThemeStore.setBackgroundOpacity(context, it) },
            valueRange = 0f..0.4f
        )
        Text(
            text = "How strongly $currentName shows behind the app.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Home-screen launcher icon picker (activity-alias). Exactly one
 * alias stays enabled. Changing it can make the home-screen
 * shortcut disappear and reappear, and some launchers drop the
 * pinned shortcut, so the user confirms with that warning first.
 */
@Composable
private fun LauncherIconSection() {
    val context = LocalContext.current
    val aliases: List<Pair<String, String>> = listOf(
        "Default" to "LauncherDefault"
    ) + COMPANION_CHARACTERS.map {
        it.shortName to "Launcher" + it.shortName
    }
    fun enabledAlias(): String {
        val pm = context.packageManager
        return aliases.firstOrNull { (_, alias) ->
            pm.getComponentEnabledSetting(
                ComponentName(context.packageName, context.packageName + "." + alias)
            ) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (alias == "LauncherDefault" &&
                    pm.getComponentEnabledSetting(
                        ComponentName(
                            context.packageName,
                            context.packageName + "." + alias
                        )
                    ) == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        }?.second ?: "LauncherDefault"
    }
    var current by remember { mutableStateOf(enabledAlias()) }
    var pending by remember { mutableStateOf<Pair<String, String>?>(null) }

    pending?.let { (label, alias) ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Change launcher icon?") },
            text = {
                Text(
                    "The home-screen icon will change to $label. " +
                        "The shortcut may disappear for a moment and " +
                        "some launchers remove the pinned shortcut, " +
                        "so you may need to add Hibiki to the home " +
                        "screen again."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val pm = context.packageManager
                    // Enable the new alias first so the app never
                    // has zero launcher entries, then disable rest.
                    pm.setComponentEnabledSetting(
                        ComponentName(
                            context.packageName,
                            context.packageName + "." + alias
                        ),
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP
                    )
                    aliases.forEach { (_, other) ->
                        if (other != alias) {
                            pm.setComponentEnabledSetting(
                                ComponentName(
                                    context.packageName,
                                    context.packageName + "." + other
                                ),
                                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                                PackageManager.DONT_KILL_APP
                            )
                        }
                    }
                    current = alias
                    pending = null
                    Toast.makeText(
                        context, "Launcher icon changed", Toast.LENGTH_SHORT
                    ).show()
                }) { Text("Change") }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("Cancel") }
            }
        )
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
        ),
        modifier = Modifier.fillMaxWidth()
            .liquidGlass(RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = "Pick the home-screen icon. Warning: changing " +
                    "it can reset the home-screen shortcut.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                aliases.forEach { (label, alias) ->
                    val character = COMPANION_CHARACTERS
                        .firstOrNull { it.shortName == label }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .border(
                                width = if (current == alias) 2.dp else 1.dp,
                                color = if (current == alias) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable {
                                if (current != alias) pending = label to alias
                            }
                            .padding(8.dp)
                    ) {
                        Image(
                            painter = painterResource(
                                if (character != null) {
                                    logoResFor(character)
                                } else {
                                    com.dparadox.hibiki.R.drawable.hibiki_logo
                                }
                            ),
                            contentDescription = "$label icon",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (current == alias) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
    Spacer(Modifier.height(10.dp))
}

/**
 * Home-screen widget background opacity slider. Persists to the same
 * SharedPreferences file HibikiPrefs uses ("hibiki_prefs", key
 * "widget_bg_opacity", default 0.85) and refreshes placed widgets when
 * the drag finishes. Applies to all four widgets in the same
 * direction: higher makes the panel more solid, and on the Waifu
 * widget it makes the pose itself stronger (the scrim over the pose
 * is fixed and light).
 */
@Composable
private fun WidgetSettingsSection() {
    val context = LocalContext.current
    var opacity by remember {
        mutableStateOf(HibikiWidgets.backgroundOpacity(context))
    }
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
        ),
        modifier = Modifier.fillMaxWidth()
            .liquidGlass(RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Widget background opacity",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${(opacity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = opacity,
                onValueChange = { value ->
                    opacity = value
                    context.getSharedPreferences(
                        HibikiWidgets.PREFS_NAME, Context.MODE_PRIVATE
                    ).edit()
                        .putFloat(HibikiWidgets.KEY_BG_OPACITY, value)
                        .apply()
                },
                onValueChangeFinished = {
                    HibikiWidgets.refreshAll(context)
                },
                valueRange = 0f..1f
            )
            Text(
                text = "How solid the background of the Hibiki home-screen " +
                    "widgets looks. Higher is more solid, and on the " +
                    "Waifu widget the pose shows more strongly. Lower is " +
                    "more transparent. Add widgets by long-pressing your " +
                    "home screen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Visualizer style (Beam/Box), color mode (Static/RGB) + live preview. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisualizerSettingsSection() {
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        VisualizerSettingsStore.init(context)
        WaifuThemeStore.init(context)
    }
    val settings by VisualizerSettingsStore.settings.collectAsState()
    val waifu by WaifuThemeStore.state.collectAsState()
    // Waifu Theme UI fixes the wave to the character theme color
    // (see BottomWaveVisualizer), so the Static / Auto RGB choice
    // has no effect while it is on. The controls below are dimmed
    // and disabled then, but the stored mode and static color are
    // left untouched and apply again when Waifu Theme is off.
    val waifuOn = waifu.enabled

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            // Live preview at TRUE size: the wave height is exactly the
            // floating/lock-screen height (88dp x size), anchored to the
            // bottom border, so dragging the Size slider visibly grows /
            // shrinks it 1:1. Container adds a fixed label strip on top.
            val previewWaveHeight by animateDpAsState(
                targetValue = (88f * settings.sizeScale).dp,
                label = "visualizerPreviewHeight"
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(previewWaveHeight + 30.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.65f))
            ) {
                Text(
                    text = "Preview - actual height " +
                        "${(88f * settings.sizeScale).roundToInt()} dp " +
                        "(${(settings.sizeScale * 100).roundToInt()}%)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
                BottomWaveVisualizer(
                    isPlaying = true,
                    preview = true,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(previewWaveHeight)
                        .padding(horizontal = 8.dp)
                )
                // Bottom border line: bars rise from this edge, exactly
                // like the floating wave on the screen's bottom border.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                        )
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "Style",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = settings.style == VisualizerStyle.BEAM,
                    onClick = {
                        VisualizerSettingsStore.update(
                            context, settings.copy(style = VisualizerStyle.BEAM)
                        )
                    },
                    label = { Text("Beam", maxLines = 1, softWrap = false) }
                )
                FilterChip(
                    selected = settings.style == VisualizerStyle.BOX,
                    onClick = {
                        VisualizerSettingsStore.update(
                            context, settings.copy(style = VisualizerStyle.BOX)
                        )
                    },
                    label = { Text("Box / Cube", maxLines = 1, softWrap = false) }
                )
            }
            Text(
                text = if (settings.style == VisualizerStyle.BOX) {
                    "Each band is stacked from small boxes, LED-style."
                } else {
                    "One long smooth beam per band."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))
            Text(
                text = "Color",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .alpha(if (waifuOn) 0.45f else 1f)
            ) {
                FilterChip(
                    selected = settings.colorMode == VisualizerColorMode.STATIC,
                    enabled = !waifuOn,
                    onClick = {
                        VisualizerSettingsStore.update(
                            context,
                            settings.copy(colorMode = VisualizerColorMode.STATIC)
                        )
                    },
                    label = { Text("Static color", maxLines = 1, softWrap = false) }
                )
                FilterChip(
                    selected = settings.colorMode == VisualizerColorMode.RGB,
                    enabled = !waifuOn,
                    onClick = {
                        VisualizerSettingsStore.update(
                            context,
                            settings.copy(colorMode = VisualizerColorMode.RGB)
                        )
                    },
                    label = { Text("Auto RGB", maxLines = 1, softWrap = false) }
                )
            }
            if (waifuOn) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Waifu Theme is on, so the visualizer uses " +
                        "the waifu theme color. Your saved Static / " +
                        "Auto RGB choice is kept and will apply again " +
                        "when Waifu Theme is off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (settings.colorMode == VisualizerColorMode.STATIC) {
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (waifuOn) 0.45f else 1f)
                ) {
                    VISUALIZER_SWATCHES.forEach { (name, argb) ->
                        val selected = settings.staticColorArgb == argb
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    },
                                    shape = CircleShape
                                )
                                .semantics { contentDescription = "$name visualizer color" }
                                .clickable(enabled = !waifuOn) {
                                    VisualizerSettingsStore.update(
                                        context,
                                        settings.copy(staticColorArgb = argb)
                                    )
                                }
                        )
                    }
                }
            } else if (!waifuOn) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Colors cycle smoothly through the RGB spectrum.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Visualizer on",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Master switch for every visualizer: " +
                            "the in-app bottom wave, the lock screen " +
                            "visualizer and the floating wave below " +
                            "all need this on. Turning it off hides " +
                            "all three, even if their own switches " +
                            "stay on.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = {
                        VisualizerSettingsStore.update(
                            context, settings.copy(enabled = it)
                        )
                    }
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "Size · ${(settings.sizeScale * 100).roundToInt()}% " +
                        "(${(88f * settings.sizeScale).roundToInt()} dp tall)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Slider(
                value = settings.sizeScale,
                onValueChange = {
                    VisualizerSettingsStore.update(
                        context, settings.copy(sizeScale = it)
                    )
                },
                valueRange = 0.5f..1.6f
            )
            Text(
                text = "Speed · ${(settings.speed * 100).roundToInt()}%",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Slider(
                value = settings.speed,
                onValueChange = {
                    VisualizerSettingsStore.update(
                        context, settings.copy(speed = it)
                    )
                },
                valueRange = 0.4f..2f
            )

            Spacer(Modifier.height(8.dp))
            var showOverlayExplain by remember { mutableStateOf(false) }
            var overlayGranted by remember {
                mutableStateOf(FloatingVisualizer.canDraw(context))
            }
            val overlaySettingsLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) {
                overlayGranted = FloatingVisualizer.canDraw(context)
                FloatingVisualizer.init(context)
                FloatingVisualizer.refresh()
            }
            if (showOverlayExplain) {
                AlertDialog(
                    onDismissRequest = { showOverlayExplain = false },
                    title = { Text("Show visualizer anywhere") },
                    text = {
                        Column {
                            Text(
                                "Hibiki needs Android's \"Display over other apps\" " +
                                    "permission to draw the floating wave over other " +
                                    "apps while music plays. It only draws the wave " +
                                    "flush at the bottom border. Touches pass through " +
                                    "it, so it never blocks anything. It hides " +
                                    "when music pauses."
                            )
                            if (settings.anywhere) {
                                TextButton(onClick = {
                                    showOverlayExplain = false
                                    VisualizerSettingsStore.update(
                                        context,
                                        settings.copy(anywhere = false)
                                    )
                                    FloatingVisualizer.init(context)
                                    FloatingVisualizer.refresh()
                                }) {
                                    Text("Turn off instead")
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            showOverlayExplain = false
                            VisualizerSettingsStore.update(
                                context, settings.copy(anywhere = true)
                            )
                            try {
                                overlaySettingsLauncher.launch(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:" + context.packageName)
                                    )
                                )
                            } catch (e: Exception) {
                                Toast.makeText(
                                    context,
                                    "Open system Settings > Apps > Hibiki > " +
                                        "Display over other apps",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }) { Text("Open settings") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showOverlayExplain = false }) {
                            Text("Not now")
                        }
                    }
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Show visualizer anywhere",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when {
                            settings.anywhere && !overlayGranted ->
                                "Permission not granted yet - tap the " +
                                    "switch for the permission help " +
                                    "(it will not turn off by accident)."
                            !settings.enabled ->
                                "Floating wave locked to the bottom " +
                                    "over other apps while playing. " +
                                    "Needs the Visualizer on master " +
                                    "switch above."
                            else ->
                                "Floating wave locked to the bottom " +
                                    "over other apps while playing. " +
                                    "Touches pass through it."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.anywhere,
                    onCheckedChange = { want ->
                        if (!FloatingVisualizer.canDraw(context) &&
                            (want || settings.anywhere)
                        ) {
                            // Permission missing: tapping the (on)
                            // switch used to turn it off instead of
                            // opening the permission help the text
                            // promised. Show help; turning off is
                            // an explicit choice inside the dialog.
                            showOverlayExplain = true
                        } else {
                            VisualizerSettingsStore.update(
                                context, settings.copy(anywhere = want)
                            )
                            FloatingVisualizer.init(context)
                            FloatingVisualizer.refresh()
                        }
                    }
                )
            }
        }
    }
}

/** Lock-screen visualizer toggle (shared by Equalizer + Settings tabs). */
@Composable
fun LockScreenToggle() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { HibikiPrefs(context) }
    var lockVisualizer by remember { mutableStateOf(prefs.lockVisualizerEnabled()) }
    val visSettings by VisualizerSettingsStore.settings.collectAsState()
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
        ),
        modifier = Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(22.dp))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Lock screen player",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Show the player with artwork, controls and " +
                        "seek bar over the lock screen while music plays.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = lockVisualizer,
                onCheckedChange = {
                    lockVisualizer = it
                    prefs.setLockVisualizerEnabled(it)
                }
            )
        }
        // Android 14+: full-screen intent needs a user grant or
        // the lock visualizer may never appear. Offer the system
        // grant screen right here instead of failing silently.
        if (lockVisualizer &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        ) {
            val manager = remember {
                context.getSystemService(NotificationManager::class.java)
            }
            if (manager?.canUseFullScreenIntent() != true) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = 16.dp, vertical = 8.dp
                    )
                ) {
                    Text(
                        text = "Android needs one extra permission " +
                            "to show Hibiki over the lock screen.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme
                            .onSurfaceVariant
                    )
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings
                                        .ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                    Uri.parse(
                                        "package:" + context.packageName
                                    )
                                )
                            )
                        }
                    }) {
                        Text("Allow full-screen display")
                    }
                }
            }
        }
    }
}

/** Static visualizer color palette (name to ARGB), Material 3 tonal. */
private val VISUALIZER_SWATCHES: List<Pair<String, Long>> = listOf(
    "Pink" to 0xFFF48FB1,
    "Violet" to 0xFFB39DDB,
    "Cyan" to 0xFF4DD0E1,
    "Green" to 0xFF81C784,
    "Amber" to 0xFFFFD54F,
    "Red" to 0xFFE57373,
    "White" to 0xFFECEFF1
)

/**
 * Library source selection: All / Internal / SD card / chosen folders.
 * Folder access uses SAF OpenDocumentTree with a persisted read
 * permission, so chosen folders survive restarts without broad
 * storage access.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibrarySettingsSection() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { LibrarySettingsStore.init(context) }
    val library by LibrarySettingsStore.settings.collectAsState()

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

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
        ),
        modifier = Modifier.fillMaxWidth()
            .liquidGlass(RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = "Library folders",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Choose which folders Hibiki shows songs from. " +
                    "Turn on selected folders only to hide every song " +
                    "outside the folders you pick below.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = library.mode == LibraryMode.ALL,
                    onClick = {
                        LibrarySettingsStore.update(
                            context, library.copy(mode = LibraryMode.ALL)
                        )
                    },
                    label = { Text("All", maxLines = 1, softWrap = false) }
                )
                FilterChip(
                    selected = library.mode == LibraryMode.INTERNAL,
                    onClick = {
                        LibrarySettingsStore.update(
                            context, library.copy(mode = LibraryMode.INTERNAL)
                        )
                    },
                    label = { Text("Internal", maxLines = 1, softWrap = false) }
                )
                FilterChip(
                    selected = library.mode == LibraryMode.SD_CARD,
                    onClick = {
                        LibrarySettingsStore.update(
                            context, library.copy(mode = LibraryMode.SD_CARD)
                        )
                    },
                    label = { Text("SD card", maxLines = 1, softWrap = false) }
                )
                FilterChip(
                    selected = library.mode == LibraryMode.FOLDERS,
                    onClick = {
                        LibrarySettingsStore.update(
                            context, library.copy(mode = LibraryMode.FOLDERS)
                        )
                    },
                    label = { Text("Folders", maxLines = 1, softWrap = false) }
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Selected folders only",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (library.mode == LibraryMode.FOLDERS) {
                            "Only songs inside the chosen folders are shown."
                        } else {
                            "Off: songs from everywhere are shown."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = library.mode == LibraryMode.FOLDERS,
                    onCheckedChange = { selectedOnly ->
                        LibrarySettingsStore.update(
                            context,
                            library.copy(
                                mode = if (selectedOnly) {
                                    LibraryMode.FOLDERS
                                } else {
                                    LibraryMode.ALL
                                }
                            )
                        )
                    }
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Chosen folders",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (library.folderUris.isEmpty()) {
                Text(
                    text = "No folders chosen yet. Add one to scan it " +
                        "(and its subfolders) for audio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                library.folderUris.forEach { uriString ->
                    val name = remember(uriString) {
                        try {
                            DocumentFile.fromTreeUri(
                                context, Uri.parse(uriString)
                            )?.name ?: uriString
                        } catch (e: Exception) {
                            uriString
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = libraryFolderDisplayPath(uriString),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant
                            )
                        }
                        IconButton(onClick = {
                            try {
                                context.contentResolver
                                    .releasePersistableUriPermission(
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
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { folderPicker.launch(null) }) {
                    Icon(
                        Icons.Filled.CreateNewFolder,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Add folder")
                }
                if (library.folderUris.isNotEmpty()) {
                    TextButton(onClick = {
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
                    }) {
                        Text("Clear selection")
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    // JioSaavn last-resort fallback (0.5.74).
    var jioSaavnFallback by remember {
        mutableStateOf(
            HibikiPrefs(context).jioSaavnFallbackEnabled()
        )
    }
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(
                MaterialTheme.colorScheme.surfaceVariant
                    .copy(alpha = 0.55f)
            )
        ),
        modifier = Modifier.fillMaxWidth()
            .liquidGlass(RoundedCornerShape(22.dp))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                horizontal = 16.dp, vertical = 14.dp
            )
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "JioSaavn fallback",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "If a song cannot be fetched from " +
                        "YouTube Music, play the same song " +
                        "from JioSaavn instead of skipping it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme
                        .onSurfaceVariant
                )
            }
            Switch(
                checked = jioSaavnFallback,
                onCheckedChange = {
                    jioSaavnFallback = it
                    HibikiPrefs(context)
                        .setJioSaavnFallbackEnabled(it)
                }
            )
        }
    }
}
