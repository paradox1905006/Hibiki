package com.dparadox.hibiki.ui

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.dparadox.hibiki.R

/**
 * First-install music-source choice, shown once after the terms.
 * The user picks where Hibiki's songs come from, so nobody has to
 * hunt through settings to find it later: one chosen folder, all
 * audio on the phone, or skip and decide later. The same choice
 * stays changeable anytime at the top of the side menu.
 */
@Composable
fun OnboardingScreen(
    onChooseFolder: () -> Unit,
    onAllowAllAudio: () -> Unit,
    onSkip: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(R.drawable.hibiki_logo),
            contentDescription = "Hibiki logo",
            modifier = Modifier
                .size(88.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Choose your music",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Where should Hibiki get its songs from? " +
                "You can change this anytime from the side menu.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        OnboardingOption(
            icon = Icons.Filled.CreateNewFolder,
            title = "Choose a folder",
            body = "Only the songs inside the folder you pick " +
                "will appear in Hibiki."
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onChooseFolder,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text("Choose a folder")
        }
        Spacer(Modifier.height(18.dp))
        OnboardingOption(
            icon = Icons.Filled.LibraryMusic,
            title = "Allow all audio",
            body = "Hibiki finds every song on your phone and " +
                "SD card automatically."
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onAllowAllAudio,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text("Allow all audio")
        }
        Spacer(Modifier.height(14.dp))
        TextButton(onClick = onSkip) {
            Text("Skip for now")
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun OnboardingOption(
    icon: ImageVector,
    title: String,
    body: String
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
        ),
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(20.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
