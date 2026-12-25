// Hibiki — GPL-3.0. Shared EQ + visualizer quick bar.
//
// This is the ONE equalizer/visualizer surface every screen
// reuses (Online, Library, Downloads, Device window, Now Playing
// already links to the same screen). It does NOT create a second
// equalizer: the preset name comes from EqualizerManager.state,
// the toggle writes VisualizerSettingsStore, and the button opens
// the existing EqualizerScreen. The bottom-wave visualizer itself
// is still drawn once, globally, by MainActivity.
package com.dparadox.hibiki.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.audio.EqualizerManager
import com.dparadox.hibiki.data.VisualizerSettingsStore

/**
 * One row: current EQ preset (tap opens the Equalizer) + the
 * visualizer on/off switch. Same state, same controls, on every
 * screen that shows it.
 */
@Composable
fun EqQuickBar(
    onOpenEqualizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val eqState by EqualizerManager.state.collectAsState()
    val visSettings by VisualizerSettingsStore.settings.collectAsState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AssistChip(
            onClick = onOpenEqualizer,
            label = { Text("EQ: ${eqState.presetName}") },
            leadingIcon = {
                Icon(Icons.Filled.GraphicEq, contentDescription = null)
            }
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Visualizer",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(6.dp))
            Switch(
                checked = visSettings.enabled,
                onCheckedChange = { enabled ->
                    VisualizerSettingsStore.update(
                        context,
                        visSettings.copy(enabled = enabled)
                    )
                }
            )
        }
    }
}
