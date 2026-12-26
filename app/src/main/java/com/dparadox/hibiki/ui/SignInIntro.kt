package com.dparadox.hibiki.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Welcome page shown before the sign-in web page. Looks only. */
@Composable
fun SignInIntro(onSignIn: () -> Unit, onDismiss: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFB92B34), Color(0xFF4A0E4E), Color(0xFF1C0638))
                )
            )
            .background(
                Brush.linearGradient(listOf(Color.Transparent, Color(0x55C86A20), Color.Transparent))
            )
            .safeDrawingPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Top
    ) {
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.background(
                Color.White.copy(alpha = 0.18f), androidx.compose.foundation.shape.CircleShape
            )
        ) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = Color.White) }
        Spacer(Modifier.height(24.dp))
        Text(
            "Connect your YouTube account",
            color = Color.White, fontSize = 36.sp, lineHeight = 42.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Bring your library, playlists and mixes with you, and start a " +
                "Listen Together party with friends.",
            color = Color.White.copy(alpha = 0.8f), fontSize = 16.sp
        )
        Spacer(Modifier.weight(1f))
        Button(
            onClick = onSignIn,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White, contentColor = Color.Black
            ),
            modifier = Modifier.fillMaxWidth().height(54.dp)
        ) {
            Text("G", color = Color(0xFF4285F4), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Text("Sign in with Google", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onDismiss,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White.copy(alpha = 0.16f), contentColor = Color.White
            ),
            modifier = Modifier.fillMaxWidth().height(54.dp)
        ) { Text("Skip sign in", fontWeight = FontWeight.Bold) }
    }
}
