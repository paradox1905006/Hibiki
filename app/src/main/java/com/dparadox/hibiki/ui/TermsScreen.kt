package com.dparadox.hibiki.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.data.DesignIdentity
import com.dparadox.hibiki.R

/**
 * Bump this when the terms text changes meaningfully; users who
 * accepted an older version will see the terms screen once again.
 */
const val HIBIKI_TERMS_VERSION = 5

private data class TermsSection(
    val icon: ImageVector,
    val title: String,
    val body: String
)

private val TERMS_SECTIONS: List<TermsSection> = listOf(
    TermsSection(
        Icons.Filled.CloudOff,
        "Your library, online or offline",
        "Your own music lives on your phone — Hibiki reads the " +
            "audio files already on your phone and plays them " +
            "without internet. Hibiki also has an optional Online " +
            "(YouTube Music) section: it needs internet, and " +
            "browsing works without signing in (a temporary guest " +
            "session). Besides that, Hibiki connects to the " +
            "internet only when you ask it to fetch lyrics for a " +
            "song or check for updates. No ads, no tracking. " +
            "Signing in to YouTube Music is optional — and it may " +
            "violate YouTube's Terms of Service, so it is your " +
            "choice and your risk."
    ),
    TermsSection(
        Icons.Filled.Lock,
        "Your music stays yours",
        "Hibiki only reads the audio files already on your phone so " +
            "it can build your library and play them. Your songs, " +
            "playlists, favorites and settings never leave this device."
    ),
    TermsSection(
        Icons.Filled.MusicNote,
        "Permissions, explained simply",
        "Music access lets Hibiki find your songs. Notifications " +
            "show playback controls. The optional \"Display over " +
            "other apps\" permission only draws the little floating " +
            "visualizer wave at the bottom of your screen while music " +
            "plays - nothing else, and only if you turn it on."
    ),
    TermsSection(
        Icons.Filled.GraphicEq,
        "Equalizer & visualizer",
        "The equalizer and visualizer work inside Hibiki's own " +
            "audio pipeline on your device. Loud volume and extreme " +
            "bass boosts can hurt your ears or your speaker, so " +
            "please listen responsibly, Master."
    ),
    TermsSection(
        Icons.Filled.Info,
        "Use at your own responsibility",
        "Hibiki is provided \"as is\", without warranty of any kind. " +
            "You are responsible for the music files you play and " +
            "for how you use the app. The developer is not liable " +
            "for any damage or data loss from using it."
    ),
    TermsSection(
        Icons.Filled.Favorite,
        "Free & open source",
        "Hibiki is free and open source under the GPL-3.0 license. " +
            "You may use, study, share and modify it under that " +
            "license. Made with love so your music can resonate."
    )
)

@Composable
private fun TermsSections() {
    TERMS_SECTIONS.forEach { section ->
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = glassCardColor(
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp)
                .liquidGlass(RoundedCornerShape(20.dp))
        ) {
            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Icon(
                    section.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = section.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = section.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * First-launch Terms & Conditions. Shown once (until the terms
 * version changes); tapping Accept remembers the acceptance.
 */
@Composable
fun TermsScreen(onAccept: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.hibiki_logo),
                contentDescription = "Hibiki logo",
                modifier = Modifier
                    .size(88.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
            )
            // Per-character headphone logo next to the default
            // logo. Blazify carries no waifu art, so a terms
            // re-show in that identity shows the default logo
            // alone.
            if (LocalDesignIdentity.current !=
                DesignIdentity.BLAZIFY
            ) {
                Spacer(Modifier.width(16.dp))
                Image(
                    painter = painterResource(
                        logoResFor(rememberCurrentCompanion())
                    ),
                    contentDescription = "Companion logo",
                    modifier = Modifier
                        .size(88.dp)
                        .clip(
                            androidx.compose.foundation.shape
                                .CircleShape
                        )
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Welcome to Hibiki",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "響き · let it resonate\nBefore the music starts, " +
                "a few simple terms, Master~",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        TermsSections()
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onAccept,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text("I accept, let's listen")
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "You can read these terms again anytime in " +
                "Settings > About.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
    }
}

/** Read-only terms viewer for Settings > About. */
@Composable
fun TermsDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Terms & Conditions") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                TermsSections()
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
