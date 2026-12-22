package com.dparadox.hibiki.ui

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.data.ThemeMode

// Hibiki fallback palette: deep indigo + soft pink, matching the logo.
private val HibikiDark = darkColorScheme(
    primary = Color(0xFFF2B8CF),
    onPrimary = Color(0xFF4A1F33),
    primaryContainer = Color(0xFF63324A),
    onPrimaryContainer = Color(0xFFFFD9E6),
    secondary = Color(0xFFCDBFE8),
    onSecondary = Color(0xFF332A4A),
    secondaryContainer = Color(0xFF4A3F66),
    onSecondaryContainer = Color(0xFFE7DEFA),
    tertiary = Color(0xFFA8D8EA),
    background = Color(0xFF14101F),
    onBackground = Color(0xFFE9E2F2),
    surface = Color(0xFF1C1729),
    onSurface = Color(0xFFE9E2F2),
    surfaceVariant = Color(0xFF2A2338),
    onSurfaceVariant = Color(0xFFCBC2D8)
)

/** True-black AMOLED: pure black background/surface, accents kept. */
private val HibikiAmoled = HibikiDark.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF111111),
    primaryContainer = Color(0xFF3A1E2C),
    secondaryContainer = Color(0xFF241D38)
)

private val HibikiLight = lightColorScheme(
    primary = Color(0xFF9C4668),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9E6),
    onPrimaryContainer = Color(0xFF3D1224),
    secondary = Color(0xFF5E5480),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE7DEFA),
    onSecondaryContainer = Color(0xFF1E1733),
    tertiary = Color(0xFF38677C),
    background = Color(0xFFFFF8FB),
    onBackground = Color(0xFF211A2E),
    surface = Color(0xFFFFF8FB),
    onSurface = Color(0xFF211A2E),
    surfaceVariant = Color(0xFFF0E4EC),
    onSurfaceVariant = Color(0xFF4E4356)
)

/** True when Liquid Glass style is on; cards read this to go translucent. */
val LocalLiquidGlass = compositionLocalOf { false }

@Composable
fun HibikiTheme(
    mode: ThemeMode = if (isSystemInDarkTheme()) ThemeMode.DARK else ThemeMode.LIGHT,
    liquidGlass: Boolean = false,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when (mode) {
        // AMOLED deliberately skips dynamic color: it must stay true black.
        ThemeMode.AMOLED -> HibikiAmoled
        ThemeMode.DARK ->
            if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicDarkColorScheme(context)
            } else HibikiDark
        ThemeMode.LIGHT ->
            if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicLightColorScheme(context)
            } else HibikiLight
    }
    CompositionLocalProvider(LocalLiquidGlass provides liquidGlass) {
        MaterialTheme(colorScheme = colorScheme, content = content)
    }
}

/** Back-compat overload (lock screen forces dark). */
@Composable
fun HibikiTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    HibikiTheme(
        mode = if (darkTheme) ThemeMode.DARK else ThemeMode.LIGHT,
        content = content
    )
}

/** Card container color: translucent when Liquid Glass is on. */
@Composable
fun glassCardColor(base: Color): Color =
    if (LocalLiquidGlass.current) base.copy(alpha = 0.45f) else base

/**
 * Liquid Glass finish: a soft translucent border plus a slow animated
 * sheen sweeping across the surface. No-op when Liquid Glass is off.
 */
fun Modifier.liquidGlass(shape: Shape): Modifier = composed {
    if (!LocalLiquidGlass.current) {
        this
    } else {
        val transition = rememberInfiniteTransition(label = "liquidSheen")
        val shift by transition.animateFloat(
            initialValue = -1f,
            targetValue = 2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "liquidSheenShift"
        )
        this
            .clip(shape)
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .drawWithContent {
                drawContent()
                val w = size.width
                val x = shift * w
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        start = Offset(x - w * 0.5f, 0f),
                        end = Offset(x + w * 0.5f, size.height)
                    )
                )
            }
    }
}
