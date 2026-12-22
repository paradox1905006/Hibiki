package com.dparadox.hibiki.ui

import androidx.compose.animation.animateColorAsState
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.audio.EqualizerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val eqState by EqualizerManager.state.collectAsState()
    val eqContext = androidx.compose.ui.platform.LocalContext.current
    val eqScope = rememberCoroutineScope()
    var showSavePreset by remember { mutableStateOf(false) }
    var showDeletePreset by remember { mutableStateOf(false) }
    val selectedUserPreset = eqState.userPresets
        .firstOrNull { it.name == eqState.presetName }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            eqScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        eqContext.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(EqualizerManager.exportJson().toByteArray())
                        }
                        true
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
                val ok = withContext(Dispatchers.IO) {
                    try {
                        val text = eqContext.contentResolver
                            .openInputStream(uri)?.bufferedReader()?.readText()
                        text != null && EqualizerManager.importJson(text)
                    } catch (e: Exception) { false }
                }
                Toast.makeText(
                    eqContext,
                    if (ok) "EQ preset imported" else "Could not import that file",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    if (showSavePreset) {
        var presetName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSavePreset = false },
            title = { Text("Save preset") },
            text = {
                Column {
                    Text(
                        "Save the current bands, bass, virtualizer and " +
                            "loudness as your own preset.",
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
                            else "That name is already used by a built-in preset",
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
            IconButton(onClick = onClose) {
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
                    onClick = { EqualizerManager.applyPreset(name) },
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

        Spacer(Modifier.height(20.dp))

        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(vertical = 18.dp, horizontal = 8.dp)) {
                // Fixed 10 DSP bands, always visible and always live.
                // Each band gets an equal weight so the row fits any
                // screen width.
                Row(modifier = Modifier.fillMaxWidth()) {
                    eqState.bandFractions.forEachIndexed { band, fraction ->
                        BandSlider(
                            fraction = fraction,
                            freqHz = eqState.centerFreqsHz.getOrElse(band) { 0 },
                            maxDb = eqState.maxLevelMb / 100f,
                            onChange = { EqualizerManager.setBandFraction(band, it) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = "Effects",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(10.dp))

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
            subtitle = "Wider, surround-like space (system effect)",
            value = eqState.virtualizerStrength,
            onChange = { EqualizerManager.setVirtualizerStrength(it) }
        )
        EffectSlider(
            icon = Icons.Filled.VolumeUp,
            title = "Loudness",
            subtitle = "Overall gain with soft limiting, up to +6 dB",
            value = eqState.loudnessGain,
            onChange = { EqualizerManager.setLoudnessGain(it) }
        )

        Spacer(Modifier.height(24.dp))
        Text(
            text = "Tip: every preset also tunes bass, virtualizer and " +
                "loudness for you. Moving any band or effect switches to " +
                "Custom and saves your tuning automatically.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun BandSlider(
    fraction: Float,
    freqHz: Int,
    maxDb: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val db = (fraction * maxDb).roundToInt()
    val labelColor by animateColorAsState(
        targetValue = if (db == 0) MaterialTheme.colorScheme.onSurfaceVariant
        else MaterialTheme.colorScheme.primary,
        label = "bandLabelColor"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Text(
            text = if (db > 0) "+$db" else "$db",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = labelColor,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),
            contentAlignment = Alignment.Center
        ) {
            Slider(
                value = fraction,
                onValueChange = onChange,
                valueRange = -1f..1f,
                modifier = Modifier
                    .width(170.dp)
                    .rotate(-90f)
            )
        }
        Text(
            text = formatFreq(freqHz),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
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

private fun formatFreq(hz: Int): String = when {
    hz <= 0 -> "-"
    hz >= 1000 -> {
        val khz = hz / 1000f
        if (khz % 1f == 0f) "${khz.toInt()}k" else "%.1fk".format(khz)
    }
    else -> "$hz"
}
