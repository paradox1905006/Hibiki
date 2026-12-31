package com.dparadox.hibiki.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.audio.EqualizerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(
    onClose: () -> Unit,
    // Pitch / Reverse moved here from Now Playing (0.5.99),
    // in every identity. Same PlayerController state and
    // callbacks as the old player controls: pitch is
    // persisted by the controller, reverse acts on the
    // current song only. Defaults keep the screen usable
    // with no song / no wiring (pitch shown, reverse off).
    pitchSemitones: Int = 0,
    reverse: Boolean = false,
    reversePreparing: Boolean = false,
    hasCurrentSong: Boolean = false,
    onSetPitch: (Int) -> Unit = {},
    onToggleReverse: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val eqState by EqualizerManager.state.collectAsState()
    val eqContext = LocalContext.current
    val eqScope = rememberCoroutineScope()
    var showSavePreset by remember { mutableStateOf(false) }
    var showDeletePreset by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    // What to do after the Save/Discard dialog resolves: apply a
    // tapped preset, apply a picked import file, or (both null)
    // close the screen. Dismissing the dialog cancels the pending
    // action and keeps editing, so unsaved edits are never thrown
    // away silently by a chip tap or an import.
    var pendingPresetName by remember { mutableStateOf<String?>(null) }
    var pendingImportText by remember { mutableStateOf<String?>(null) }
    val selectedUserPreset = eqState.userPresets
        .firstOrNull { it.name == eqState.presetName }

    // Leaving with unsaved Custom edits asks Save or Discard first.
    // The system back button is intercepted here only while unsaved
    // (this handler is composed after MainActivity's, so it wins);
    // otherwise MainActivity's back handling runs as before.
    BackHandler(enabled = eqState.hasUnsavedCustom) {
        pendingPresetName = null
        pendingImportText = null
        showUnsavedDialog = true
    }
    fun requestClose() {
        if (eqState.hasUnsavedCustom) {
            pendingPresetName = null
            pendingImportText = null
            showUnsavedDialog = true
        } else onClose()
    }
    fun performImport(text: String) {
        eqScope.launch {
            val ok = withContext(Dispatchers.IO) {
                EqualizerManager.importJson(text)
            }
            Toast.makeText(
                eqContext,
                if (ok) "EQ preset imported" else "Could not import that file",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            eqScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        val stream = eqContext.contentResolver
                            .openOutputStream(uri)
                        if (stream == null) {
                            false
                        } else {
                            stream.use { out ->
                                out.write(
                                    EqualizerManager.exportJson()
                                        .toByteArray()
                                )
                            }
                            true
                        }
                    } catch (e: Exception) { false }
                }
                Toast.makeText(
                    eqContext,
                    if (ok) "EQ preset exported" else "Export failed",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            eqScope.launch {
                val text = withContext(Dispatchers.IO) {
                    try {
                        eqContext.contentResolver.openInputStream(uri)
                            ?.use { stream ->
                                val bytes = ByteArray(1_000_001)
                                var total = 0
                                while (total < bytes.size) {
                                    val read = stream.read(
                                        bytes, total, bytes.size - total
                                    )
                                    if (read < 0) break
                                    total += read
                                }
                                if (total > 1_000_000) null
                                else String(bytes, 0, total, Charsets.UTF_8)
                            }
                    } catch (e: Exception) { null }
                }
                when {
                    text == null ||
                        !EqualizerManager.canImportJson(text) ->
                        Toast.makeText(
                            eqContext,
                            "Could not import that file",
                            Toast.LENGTH_SHORT
                        ).show()
                    // A successful import replaces the current
                    // sound, so with unsaved edits it must ask
                    // Save/Discard first instead of discarding
                    // them silently.
                    EqualizerManager.state.value.hasUnsavedCustom -> {
                        pendingPresetName = null
                        pendingImportText = text
                        showUnsavedDialog = true
                    }
                    else -> performImport(text)
                }
            }
        }
    }

    if (showUnsavedDialog) {
        // Resolve the pending action (preset tap / import / close)
        // only after the user chooses Save or Discard.
        fun resolvePending(save: Boolean) {
            val preset = pendingPresetName
            val importText = pendingImportText
            pendingPresetName = null
            pendingImportText = null
            showUnsavedDialog = false
            if (save) EqualizerManager.saveUnsavedCustom()
            else EqualizerManager.discardUnsavedCustom()
            when {
                preset != null -> EqualizerManager.applyPreset(preset)
                importText != null -> performImport(importText)
                else -> onClose()
            }
        }
        AlertDialog(
            // Tapping outside / system back keeps editing and
            // cancels the pending preset/import/close.
            onDismissRequest = {
                pendingPresetName = null
                pendingImportText = null
                showUnsavedDialog = false
            },
            title = { Text("Save Custom preset?") },
            text = {
                Text(
                    "You changed the equalizer. Save these bands and " +
                        "effects as your Custom preset, or discard them " +
                        "and go back to the previous preset?"
                )
            },
            confirmButton = {
                TextButton(onClick = { resolvePending(save = true) }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { resolvePending(save = false) }) {
                    Text("Discard")
                }
            }
        )
    }
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset Custom preset?") },
            text = {
                Text(
                    "All bands go back to flat, bass, virtualizer " +
                        "and loudness turn off, and preamp returns to 0 dB. This replaces your " +
                        "saved Custom preset" +
                        if (eqState.hasUnsavedCustom) {
                            " and throws away the unsaved edits."
                        } else {
                            "."
                        }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    EqualizerManager.resetCustom()
                    showResetConfirm = false
                    Toast.makeText(
                        eqContext, "Custom reset to flat",
                        Toast.LENGTH_SHORT
                    ).show()
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
    if (showSavePreset) {
        var presetName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSavePreset = false },
            title = { Text("Save preset") },
            text = {
                Column {
                    Text(
                        "Save the current bands, preamp, bass, virtualizer " +
                            "and loudness as your own preset.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { presetName = it },
                        label = { Text("Preset name") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val ok = EqualizerManager.saveUserPreset(presetName)
                        showSavePreset = false
                        Toast.makeText(
                            eqContext,
                            if (ok) "Preset saved"
                            else "That name is reserved or already used by a built-in preset",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    enabled = presetName.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePreset = false }) {
                    Text("Cancel")
                }
            }
        )
    }
    if (showDeletePreset && selectedUserPreset != null) {
        AlertDialog(
            onDismissRequest = { showDeletePreset = false },
            title = { Text("Delete preset?") },
            text = {
                Text(
                    "\"${selectedUserPreset.name}\" will be deleted. " +
                        "The current sound stays as Custom."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    EqualizerManager.deleteUserPreset(selectedUserPreset.name)
                    showDeletePreset = false
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeletePreset = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { requestClose() }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Equalizer",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    // Built-in DSP EQ: always on, no session/device
                    // effect needed, audible the moment a band moves.
                    text = "${eqState.bandCount}-band DSP · ${eqState.minLevelMb / 100} to " +
                        "+${eqState.maxLevelMb / 100} dB · always active",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.Filled.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
        }

        Spacer(Modifier.height(18.dp))

        PitchReverseCard(
            pitchSemitones = pitchSemitones,
            reverse = reverse,
            reversePreparing = reversePreparing,
            hasCurrentSong = hasCurrentSong,
            onSetPitch = onSetPitch,
            onToggleReverse = onToggleReverse
        )

        Spacer(Modifier.height(20.dp))

        Text(
            text = "Presets",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            val names = EqualizerManager.BUILT_IN_PRESETS.map { it.name } +
                eqState.userPresets.map { it.name } +
                EqualizerManager.CUSTOM
            names.forEach { name ->
                FilterChip(
                    selected = eqState.presetName == name,
                    onClick = {
                        // While edits are unsaved, ANY chip tap
                        // (including Custom itself) asks
                        // Save/Discard first; the tapped preset is
                        // applied only after that choice.
                        if (eqState.hasUnsavedCustom) {
                            pendingPresetName = name
                            pendingImportText = null
                            showUnsavedDialog = true
                        } else {
                            EqualizerManager.applyPreset(name)
                        }
                    },
                    label = { Text(name, maxLines = 1, softWrap = false) }
                )
            }
        }
        if (eqState.presetDescription.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = eqState.presetDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { exportLauncher.launch("hibiki-eq-preset.json") }) {
                Icon(Icons.Filled.Upload, contentDescription = null,
                    modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export preset")
            }
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("*/*")) }
            ) {
                Icon(Icons.Filled.Download, contentDescription = null,
                    modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import preset")
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { showSavePreset = true }) {
                Icon(Icons.Filled.Add, contentDescription = null,
                    modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save my preset")
            }
            if (selectedUserPreset != null) {
                OutlinedButton(onClick = { showDeletePreset = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = null,
                        modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete preset")
                }
            }
        }
        if (eqState.hasUnsavedCustom) {
            // Unsaved edits: Save, Discard and Reset side by side,
            // so every way out is visible without leaving the screen.
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        EqualizerManager.saveUnsavedCustom()
                        Toast.makeText(
                            eqContext, "Custom preset saved",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null,
                        modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = {
                        EqualizerManager.discardUnsavedCustom()
                        Toast.makeText(
                            eqContext, "Changes discarded",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null,
                        modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Discard", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null,
                        modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset", maxLines = 1, softWrap = false)
                }
            }
        } else if (eqState.presetName == EqualizerManager.CUSTOM) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { showResetConfirm = true }) {
                Icon(Icons.Filled.Refresh, contentDescription = null,
                    modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Reset Custom")
            }
        }

        Spacer(Modifier.height(20.dp))

        EqCurveCard(
            fractions = eqState.bandFractions,
            centerFreqsHz = eqState.centerFreqsHz,
            maxDb = eqState.maxLevelMb / 100f,
            presetName = eqState.presetName,
            hasUnsavedCustom = eqState.hasUnsavedCustom,
            onBandChange = { band, fraction ->
                EqualizerManager.setBandFraction(band, fraction)
            }
        )

        Spacer(Modifier.height(20.dp))
        Text(
            text = "Effects",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(10.dp))

        PreampSlider(
            valueDb = eqState.preAmpDb,
            onChange = { EqualizerManager.setPreAmpDb(it) }
        )
        EffectSlider(
            icon = Icons.Filled.Speaker,
            title = "Bass boost",
            subtitle = "Extra low-end weight, up to +8 dB",
            value = eqState.bassStrength,
            onChange = { EqualizerManager.setBassStrength(it) }
        )
        EffectSlider(
            icon = Icons.Filled.SurroundSound,
            title = "Virtualizer",
            subtitle = "Wider stereo space (built-in DSP)",
            value = eqState.virtualizerStrength,
            onChange = { EqualizerManager.setVirtualizerStrength(it) }
        )
        EffectSlider(
            icon = Icons.Filled.VolumeUp,
            title = "Loudness",
            subtitle = "Overall gain with brickwall limiting, up to +10 dB",
            value = eqState.loudnessGain,
            onChange = { EqualizerManager.setLoudnessGain(it) }
        )

        Spacer(Modifier.height(24.dp))
        Text(
            text = "Tip: every preset also tunes preamp, bass, virtualizer and " +
                "loudness for you. Drag a dot on the curve, or move any " +
                "effect, and it becomes Custom without saving - leaving " +
                "the equalizer asks whether to save or discard it.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(40.dp))
    }
}

/**
 * Pitch +/- and Reverse (0.5.99), moved from Now Playing so
 * the player row stays clean in every identity (Waifu Theme,
 * Hibiki Main, Blazify). This is UI relocation only: the
 * exact same callbacks drive PlayerController, so pitch
 * keeps its -12..+12 semitone clamp, its persisted
 * "pitch_semitones" value and its PlaybackParameters effect,
 * and Reverse keeps its current-song-only prepare/restore
 * behaviour (including the video-mode and 12-minute guards
 * and their toasts). Pitch stays adjustable with no song
 * playing, as in the old player menu/pills, because the
 * saved value applies to the next song; Reverse needs a
 * current song and is disabled while preparing, exactly as
 * before. The card grows with font scale and the screen
 * scrolls, so nothing clips on small screens.
 */
@Composable
private fun PitchReverseCard(
    pitchSemitones: Int,
    reverse: Boolean,
    reversePreparing: Boolean,
    hasCurrentSong: Boolean,
    onSetPitch: (Int) -> Unit,
    onToggleReverse: () -> Unit
) {
    Text(
        text = "Pitch & Reverse",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
    Spacer(Modifier.height(10.dp))
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pitch",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Shift pitch by semitones, -12 to +12. " +
                            "Saved automatically.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = if (pitchSemitones > 0) {
                        "+$pitchSemitones"
                    } else {
                        "$pitchSemitones"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { onSetPitch(pitchSemitones - 1) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Pitch -")
                }
                FilledTonalButton(
                    onClick = { onSetPitch(pitchSemitones + 1) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Pitch +")
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Replay10,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Reverse",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (hasCurrentSong) {
                            "Play the current song backwards."
                        } else {
                            "Play a song to use Reverse."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            FilledTonalButton(
                onClick = onToggleReverse,
                enabled = hasCurrentSong && !reversePreparing,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    when {
                        reversePreparing -> "Reversing..."
                        reverse -> "Reverse ON"
                        else -> "Reverse"
                    }
                )
            }
        }
    }
}

/**
 * Compact allEQ-style curve card (~220 dp): preset pill and dB
 * range on top, per-band value labels, a smooth filled curve with
 * one draggable dot per band, and Hz labels at the bottom.
 * A drag is locked to the band column where it started: only the
 * touch height matters, so sliding sideways across other columns
 * never paints those bands. detectDragGestures waits for touch
 * slop first, so a plain touch (or the start of a page scroll)
 * never jumps a band.
 */
@Composable
private fun EqCurveCard(
    fractions: List<Float>,
    centerFreqsHz: List<Int>,
    maxDb: Float,
    presetName: String,
    hasUnsavedCustom: Boolean,
    onBandChange: (Int, Float) -> Unit
) {
    var activeBand by remember { mutableStateOf<Int?>(null) }
    val primary = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant
    val dotRingColor = MaterialTheme.colorScheme.surface

    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = if (hasUnsavedCustom) {
                            "$presetName · Unsaved"
                        } else {
                            presetName
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(
                            horizontal = 12.dp, vertical = 5.dp
                        )
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "+${maxDb.roundToInt()} to -${maxDb.roundToInt()} dB",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                fractions.forEachIndexed { band, fraction ->
                    val db = (fraction * maxDb).roundToInt()
                    Text(
                        text = if (db > 0) "+$db" else "$db",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (db != 0 || activeBand == band) {
                            FontWeight.Bold
                        } else {
                            FontWeight.Normal
                        },
                        color = if (db != 0 || activeBand == band) {
                            primary
                        } else {
                            gridColor
                        },
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics {
                            contentDescription =
                                "Equalizer curve. Drag a band dot up or " +
                                    "down to change its level."
                        }
                        .pointerInput(fractions.size) {
                            // Band locked in at drag start; the rest
                            // of the drag only reads touch height.
                            var lockedBand: Int? = null
                            fun applyTouch(band: Int, y: Float) {
                                activeBand = band
                                onBandChange(
                                    band,
                                    fractionForGraphY(
                                        y,
                                        size.height.toFloat(),
                                        GRAPH_VERTICAL_PADDING.dp.toPx()
                                    )
                                )
                            }
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val band = bandIndexForX(
                                        offset.x,
                                        size.width.toFloat(),
                                        fractions.size
                                    )
                                    lockedBand = band
                                    applyTouch(band, offset.y)
                                },
                                onDragEnd = {
                                    lockedBand = null
                                    activeBand = null
                                },
                                onDragCancel = {
                                    lockedBand = null
                                    activeBand = null
                                }
                            ) { change, _ ->
                                change.consume()
                                // Column lock: crossed bands are
                                // never painted, however far the
                                // finger slides sideways.
                                val band = lockedBand ?: bandIndexForX(
                                    change.position.x,
                                    size.width.toFloat(),
                                    fractions.size
                                ).also { lockedBand = it }
                                applyTouch(band, change.position.y)
                            }
                        }
                ) {
                    val padPx = GRAPH_VERTICAL_PADDING.dp.toPx()
                    val count = fractions.size
                    fun xFor(band: Int): Float =
                        size.width * (band + 0.5f) / count
                    fun yFor(fraction: Float): Float =
                        padPx + (1f - fraction.coerceIn(-1f, 1f)) / 2f *
                            (size.height - 2f * padPx)
                    val points = fractions.mapIndexed { band, fraction ->
                        Offset(xFor(band), yFor(fraction))
                    }
                    // Horizontal grid: +max, +half, 0, -half, -max.
                    listOf(1f, 0.5f, 0f, -0.5f, -1f).forEach { level ->
                        drawLine(
                            color = gridColor.copy(
                                alpha = if (level == 0f) 0.45f else 0.15f
                            ),
                            start = Offset(0f, yFor(level)),
                            end = Offset(size.width, yFor(level)),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    // Faint vertical guides under each dot.
                    points.forEach { point ->
                        drawLine(
                            color = gridColor.copy(alpha = 0.08f),
                            start = Offset(point.x, padPx),
                            end = Offset(point.x, size.height - padPx),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    if (points.isNotEmpty()) {
                        // Smooth curve: Catmull-Rom splines converted
                        // to cubic Beziers through every dot.
                        val curve = Path().apply {
                            moveTo(points.first().x, points.first().y)
                            for (i in 0 until points.lastIndex) {
                                val p0 = points[maxOf(i - 1, 0)]
                                val p1 = points[i]
                                val p2 = points[i + 1]
                                val p3 = points[
                                    minOf(i + 2, points.lastIndex)
                                ]
                                val c1 = p1 + (p2 - p0) / 6f
                                val c2 = p2 - (p3 - p1) / 6f
                                cubicTo(
                                    c1.x, c1.y, c2.x, c2.y, p2.x, p2.y
                                )
                            }
                        }
                        val zeroY = yFor(0f)
                        val fill = Path().apply {
                            addPath(curve)
                            lineTo(points.last().x, zeroY)
                            lineTo(points.first().x, zeroY)
                            close()
                        }
                        drawPath(fill, color = primary.copy(alpha = 0.16f))
                        drawPath(
                            curve,
                            color = primary,
                            style = Stroke(
                                width = 3.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        points.forEachIndexed { band, point ->
                            if (activeBand == band) {
                                drawCircle(
                                    color = primary.copy(alpha = 0.25f),
                                    radius = 12.dp.toPx(),
                                    center = point
                                )
                            }
                            drawCircle(
                                color = dotRingColor,
                                radius = 8.dp.toPx(),
                                center = point
                            )
                            drawCircle(
                                color = primary,
                                radius = 6.dp.toPx(),
                                center = point
                            )
                        }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                fractions.indices.forEach { band ->
                    Text(
                        text = formatFreq(
                            centerFreqsHz.getOrElse(band) { 0 }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = gridColor,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

private const val GRAPH_VERTICAL_PADDING = 12f

private fun bandIndexForX(x: Float, width: Float, bandCount: Int): Int {
    if (width <= 0f || bandCount <= 0) return 0
    return (x / width * bandCount).toInt().coerceIn(0, bandCount - 1)
}

/** Touch height -> band fraction (-1f..1f), snapping near flat. */
private fun fractionForGraphY(
    y: Float,
    height: Float,
    padPx: Float
): Float {
    val usable = height - 2f * padPx
    if (usable <= 0f) return 0f
    val fraction = (1f - 2f * (y - padPx) / usable).coerceIn(-1f, 1f)
    return if (fraction in -0.02f..0.02f) 0f else fraction
}

@Composable
private fun EffectSlider(
    icon: ImageVector,
    title: String,
    subtitle: String,
    value: Float,
    onChange: (Float) -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${(value * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(value = value, onValueChange = onChange, valueRange = 0f..1f)
        }
    }
}

/**
 * Manual preamp fader like allEQ's: -12..+12 dB input gain in
 * 0.5 dB steps (preset preamps are 0.5 dB multiples, so the
 * slider can land exactly back on a preset's value). Negative
 * values are headroom for boosted bands; positive values push
 * into the brickwall limiter. Editing it is an unsaved Custom
 * edit, same as the other effects.
 */
@Composable
private fun PreampSlider(
    valueDb: Float,
    onChange: (Float) -> Unit
) {
    val minDb = EqualizerManager.PREAMP_MIN_DB
    val maxDb = EqualizerManager.PREAMP_MAX_DB
    val shownDb = valueDb.coerceIn(minDb, maxDb)
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Preamp",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Input gain before the EQ, -12 to +12 dB. " +
                            "Negative gives boosted bands headroom.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatDb(shownDb),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = shownDb,
                onValueChange = onChange,
                valueRange = minDb..maxDb,
                // 24 dB range in 0.5 dB steps = 47 inner stops,
                // same range/step as allEQ's preamp fader.
                steps = 47,
                modifier = Modifier.semantics {
                    contentDescription = "Preamp ${formatDb(shownDb)}"
                }
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "-12 dB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "0 dB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "+12 dB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** "+2.0 dB" / "-3.0 dB" / "0.0 dB", allEQ-style. */
private fun formatDb(db: Float): String {
    val sign = if (db > 0f) "+" else ""
    return sign + String.format(Locale.US, "%.1f", db) + " dB"
}

private fun formatFreq(hz: Int): String = when {
    hz <= 0 -> "-"
    hz >= 1000 -> {
        val khz = hz / 1000f
        if (khz % 1f == 0f) "${khz.toInt()}k"
        else String.format(Locale.US, "%.1fk", khz)
    }
    else -> "$hz"
}
