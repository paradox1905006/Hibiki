package com.dparadox.hibiki.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dparadox.hibiki.data.AppLog

/**
 * Settings > Logs (0.5.65): the in-app event log, newest
 * last like logcat. Copy all puts the whole log on the
 * clipboard (for sending to the developer); Delete clears
 * it. Secrets are redacted before anything is stored.
 */
@Composable
fun LogsSettingsSection() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { AppLog.init(context) }
    val entries by AppLog.entries.collectAsState()

    Row(modifier = Modifier.fillMaxWidth()) {
        Button(
            onClick = {
                val clipboard = context.getSystemService(
                    Context.CLIPBOARD_SERVICE
                ) as ClipboardManager
                clipboard.setPrimaryClip(
                    ClipData.newPlainText("Hibiki logs", AppLog.copyText())
                )
                Toast.makeText(context, "Logs copied", Toast.LENGTH_SHORT)
                    .show()
            },
            modifier = Modifier.weight(1f)
        ) {
            Text("Copy all")
        }
        Spacer(Modifier.width(12.dp))
        OutlinedButton(
            onClick = {
                AppLog.clear()
                Toast.makeText(context, "Logs deleted", Toast.LENGTH_SHORT)
                    .show()
            },
            modifier = Modifier.weight(1f)
        ) {
            Text("Delete")
        }
    }
    Spacer(Modifier.height(14.dp))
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
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            if (entries.isEmpty()) {
                Text(
                    text = "No logs yet. Play a song, search, or " +
                        "download something and events will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "${entries.size} entries, newest last",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                for (entry in entries) {
                    Text(
                        text = entry.format(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = when (entry.level) {
                            AppLog.Level.ERROR ->
                                MaterialTheme.colorScheme.error
                            AppLog.Level.SUCCESS ->
                                MaterialTheme.colorScheme.primary
                            AppLog.Level.INFO ->
                                MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(vertical = 1.dp)
                    )
                }
            }
        }
    }
}
