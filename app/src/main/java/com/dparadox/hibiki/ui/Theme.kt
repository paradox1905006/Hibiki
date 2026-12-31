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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import com.dparadox.hibiki.data.CompanionChoice
import com.dparadox.hibiki.data.DesignIdentity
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
    onSurfaceVariant = Color(0xFFCBC2D8),
    surfaceDim = Color(0xFF14101F),
    surfaceBright = Color(0xFF332A45),
    surfaceContainerLowest = Color(0xFF0E0B16),
    surfaceContainerLow = Color(0xFF1A1526),
    surfaceContainer = Color(0xFF1C1729),
    surfaceContainerHigh = Color(0xFF26203A),
    surfaceContainerHighest = Color(0xFF2A2338),
    outline = Color(0xFF8D819E),
    outlineVariant = Color(0xFF453B57)
)

/** True-black AMOLED: pure black background/surface, accents kept. */
private val HibikiAmoled = HibikiDark.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF111111),
    primaryContainer = Color(0xFF3A1E2C),
    secondaryContainer = Color(0xFF241D38),
    // Containers stay dim on AMOLED: barely lifted from true black.
    surfaceDim = Color.Black,
    surfaceBright = Color(0xFF16121F),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0810),
    surfaceContainer = Color(0xFF0E0B16),
    surfaceContainerHigh = Color(0xFF14101F),
    surfaceContainerHighest = Color(0xFF1A1526)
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
    onSurfaceVariant = Color(0xFF4E4356),
    surfaceDim = Color(0xFFE9DCE6),
    surfaceBright = Color(0xFFFFF8FB),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF1F7),
    surfaceContainer = Color(0xFFF6EAF2),
    surfaceContainerHigh = Color(0xFFF0E4EC),
    surfaceContainerHighest = Color(0xFFE9DCE6),
    outline = Color(0xFF7D7186),
    outlineVariant = Color(0xFFD5C6D4)
)


/** Waifu Theme palette for one character (seed colors). */
private data class WaifuPalette(
    val primary: Long, val container: Long, val onContainer: Long,
    val secondary: Long, val secondaryContainer: Long, val tertiary: Long,
    val background: Long, val surface: Long, val surfaceVariant: Long
)

private fun waifuPalette(choice: CompanionChoice): WaifuPalette? = when (choice) {
    CompanionChoice.NEZUKO -> WaifuPalette(0xFFF2A7BB,0xFF5C2E3E,0xFFFFD9E2,0xFFA8C3A0,0xFF33452E,0xFF8FBF7F,0xFF1A1216,0xFF241A20,0xFF33262E)
    CompanionChoice.MITSURI -> WaifuPalette(0xFFFFB7C5,0xFF63303E,0xFFFFDCE3,0xFFB5D99C,0xFF3A4A2C,0xFF9ED07A,0xFF1C1216,0xFF271B21,0xFF372931)
    CompanionChoice.SHINOBU -> WaifuPalette(0xFFD0A2F7,0xFF4A2E63,0xFFEBD9FF,0xFFB39DDB,0xFF3D3358,0xFFCE93D8,0xFF150F1F,0xFF1E1729,0xFF2C2338)
    CompanionChoice.HINATA -> WaifuPalette(0xFFC5B3E6,0xFF453A63,0xFFE6DEFA,0xFFA8B8E8,0xFF333D5C,0xFFB8A9D9,0xFF12141F,0xFF1A1D29,0xFF282C3A)
    CompanionChoice.MARIN -> WaifuPalette(0xFFFF9EBB,0xFF63303F,0xFFFFD9E4,0xFFFFC48F,0xFF5C3D26,0xFFFF8FA3,0xFF1C1116,0xFF271A20,0xFF38262F)
    CompanionChoice.ROXY -> WaifuPalette(0xFF9EC5F5,0xFF2E4A63,0xFFD9EAFF,0xFFA8D8EA,0xFF2C4452,0xFF7FB3E0,0xFF0F1620,0xFF17202B,0xFF243140)
    CompanionChoice.REM -> WaifuPalette(0xFFA5D8F5,0xFF2C4E63,0xFFD9F0FF,0xFFB8E2F2,0xFF2E4A56,0xFF8FCDE8,0xFF0F1820,0xFF17232B,0xFF24333F)
    CompanionChoice.RAM -> WaifuPalette(0xFFF5A5B8,0xFF632E3A,0xFFFFD9E0,0xFFF2C4CE,0xFF56333E,0xFFE88FA5,0xFF1C1114,0xFF271A1E,0xFF38262C)
    CompanionChoice.MIKU -> WaifuPalette(0xFF7FE3D4,0xFF1E4A45,0xFFCFF7EF,0xFFF2A7C3,0xFF4A2E3E,0xFF39C5BB,0xFF0E1A1A,0xFF162625,0xFF243836)
    CompanionChoice.TETO -> WaifuPalette(0xFFFF9E9E,0xFF5C2323,0xFFFFD9D9,0xFFF2C4A0,0xFF4A3520,0xFFE05252,0xFF1C1010,0xFF281818,0xFF382626)
    CompanionChoice.NERU -> WaifuPalette(0xFFFFD94D,0xFF54450F,0xFFFFF0B8,0xFFF2C4CE,0xFF4A2E38,0xFFF5B921,0xFF1A170C,0xFF262114,0xFF36301E)
    CompanionChoice.AUTO -> null
}

/**
 * Recolors the WHOLE scheme from the character palette, not just
 * the accents: every on-color, outline and surface container is
 * derived from the palette (lerps toward black/white), so dynamic
 * wallpaper colors never leak into a waifu theme and text keeps
 * contrast on every surface. Light mode tints the background with
 * the character's own hue (not a fixed pink) and darkens the
 * pastel tertiary enough to read on light surfaces. AMOLED keeps
 * true black with dim, barely-lifted containers.
 */
private fun ColorScheme.waifu(
    choice: CompanionChoice,
    light: Boolean,
    amoled: Boolean = false
): ColorScheme {
    val w = waifuPalette(choice) ?: return this
    val primary = Color(w.primary)
    val container = Color(w.container)
    val onContainer = Color(w.onContainer)
    val secondary = Color(w.secondary)
    val secondaryContainer = Color(w.secondaryContainer)
    val tertiary = Color(w.tertiary)
    val background = Color(w.background)
    val surface = Color(w.surface)
    val surfaceVariant = Color(w.surfaceVariant)
    return if (light) copy(
        primary = lerp(container, Color.Black, 0.08f),
        onPrimary = Color.White,
        primaryContainer = onContainer,
        onPrimaryContainer = lerp(container, Color.Black, 0.45f),
        secondary = lerp(secondaryContainer, Color.Black, 0.05f),
        onSecondary = Color.White,
        secondaryContainer = lerp(secondary, Color.White, 0.45f),
        onSecondaryContainer = lerp(secondaryContainer, Color.Black, 0.45f),
        // Pastel tertiary is unreadable on light surfaces: darken it.
        tertiary = lerp(tertiary, Color.Black, 0.48f),
        onTertiary = Color.White,
        tertiaryContainer = lerp(tertiary, Color.White, 0.55f),
        onTertiaryContainer = lerp(tertiary, Color.Black, 0.62f),
        error = Color(0xFFBA1A1A),
        onError = Color.White,
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        // Background/surface tinted with this character's hue.
        background = lerp(onContainer, Color.White, 0.72f),
        onBackground = lerp(container, Color.Black, 0.55f),
        surface = lerp(onContainer, Color.White, 0.82f),
        onSurface = lerp(container, Color.Black, 0.55f),
        surfaceVariant = lerp(onContainer, Color.White, 0.45f),
        onSurfaceVariant = lerp(container, Color.Black, 0.25f),
        outline = lerp(container, Color.White, 0.35f),
        outlineVariant = lerp(onContainer, container, 0.18f),
        surfaceDim = lerp(onContainer, Color.White, 0.35f),
        surfaceBright = lerp(onContainer, Color.White, 0.82f),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = lerp(onContainer, Color.White, 0.62f),
        surfaceContainer = lerp(onContainer, Color.White, 0.50f),
        surfaceContainerHigh = lerp(onContainer, Color.White, 0.38f),
        surfaceContainerHighest = lerp(onContainer, Color.White, 0.26f),
        inverseSurface = lerp(container, Color.Black, 0.35f),
        inverseOnSurface = lerp(onContainer, Color.White, 0.55f),
        inversePrimary = primary,
        scrim = Color.Black
    ) else copy(
        primary = primary,
        onPrimary = lerp(container, Color.Black, 0.35f),
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = secondary,
        onSecondary = lerp(secondaryContainer, Color.Black, 0.30f),
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = lerp(secondary, Color.White, 0.55f),
        tertiary = tertiary,
        onTertiary = lerp(tertiary, Color.Black, 0.68f),
        tertiaryContainer = lerp(tertiary, background, 0.68f),
        onTertiaryContainer = lerp(tertiary, Color.White, 0.60f),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        // AMOLED stays true black even in waifu mode.
        background = if (amoled) Color.Black else background,
        onBackground = lerp(onContainer, Color.White, 0.35f),
        surface = if (amoled) Color.Black else surface,
        onSurface = lerp(onContainer, Color.White, 0.35f),
        surfaceVariant = if (amoled) {
            lerp(surfaceVariant, Color.Black, 0.55f)
        } else {
            surfaceVariant
        },
        onSurfaceVariant = lerp(onContainer, surface, 0.25f),
        outline = lerp(primary, background, 0.45f),
        outlineVariant = lerp(surfaceVariant, primary, 0.25f),
        surfaceDim = if (amoled) Color.Black else background,
        surfaceBright = if (amoled) {
            lerp(surfaceVariant, Color.Black, 0.45f)
        } else {
            lerp(surfaceVariant, Color.White, 0.08f)
        },
        // AMOLED containers are dimmed hard toward black so cards
        // and the drawer barely lift off the true-black background.
        surfaceContainerLowest = if (amoled) Color.Black
            else lerp(background, Color.Black, 0.35f),
        surfaceContainerLow = if (amoled) lerp(surface, Color.Black, 0.82f)
            else lerp(surface, background, 0.50f),
        surfaceContainer = if (amoled) lerp(surface, Color.Black, 0.72f)
            else surface,
        surfaceContainerHigh = if (amoled) {
            lerp(surfaceVariant, Color.Black, 0.65f)
        } else {
            lerp(surfaceVariant, surface, 0.40f)
        },
        surfaceContainerHighest = if (amoled) {
            lerp(surfaceVariant, Color.Black, 0.50f)
        } else {
            surfaceVariant
        },
        inverseSurface = lerp(onContainer, Color.White, 0.20f),
        inverseOnSurface = lerp(container, Color.Black, 0.40f),
        inversePrimary = container,
        scrim = Color.Black
    )
}

/**
 * Fixed visualizer color for a waifu character (ARGB), for surfaces
 * outside Compose (floating overlay). Matches the scheme primary:
 * pastel primary in dark/AMOLED, deep container tone in light.
 */
fun waifuVisualizerColorArgb(choice: CompanionChoice, light: Boolean): Long? {
    val w = waifuPalette(choice) ?: return null
    return if (light) w.container else w.primary
}

/**
 * Blazify identity surfaces (0.5.87), design inspiration:
 * Blazify (github.com/rajendra7169/blazify) - implemented
 * Hibiki's own way, no Blazify source was copied. The look is
 * a warm near-black (pure black in AMOLED) or warm off-white
 * canvas with an ember accent: the seed scheme (Material You
 * wallpaper colour when enabled, otherwise the Hibiki palette)
 * is warmed toward ember so the accent still follows the
 * wallpaper, while every background/surface/container becomes
 * a warm neutral step and artwork colour carries the player
 * and mini player. Every on-colour is paired with its
 * container so text keeps contrast in Light, Dark and AMOLED.
 * Liquid Glass may still be turned on in this identity; with
 * it off, surfaces are solid like the reference design.
 */
private fun ColorScheme.blazify(
    light: Boolean,
    amoled: Boolean = false
): ColorScheme {
    // Ember accent: warm the seed primary toward flame orange.
    // In light mode the target is a deep ember so the accent
    // itself stays readable on warm off-white surfaces; in
    // dark mode it is a bright ember for the near-black canvas.
    val accent = if (light) {
        lerp(primary, Color(0xFFC2410C), 0.45f)
    } else {
        lerp(primary, Color(0xFFFF7A45), 0.45f)
    }
    return if (light) copy(
        primary = accent,
        onPrimary = Color.White,
        primaryContainer = lerp(accent, Color.White, 0.80f),
        onPrimaryContainer = lerp(accent, Color.Black, 0.55f),
        secondary = lerp(secondary, Color(0xFF8A5A44), 0.35f),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFF3E4DA),
        onSecondaryContainer = Color(0xFF33231B),
        tertiary = lerp(tertiary, Color(0xFFB45309), 0.35f),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFF7E8D2),
        onTertiaryContainer = Color(0xFF38260E),
        background = Color(0xFFFFF9F4),
        onBackground = Color(0xFF201713),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF201713),
        surfaceVariant = Color(0xFFF1E6DE),
        onSurfaceVariant = Color(0xFF5F4F45),
        surfaceDim = Color(0xFFE9DCD2),
        surfaceBright = Color(0xFFFFFFFF),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFBF2EA),
        surfaceContainer = Color(0xFFF6EAE0),
        surfaceContainerHigh = Color(0xFFF0E1D4),
        surfaceContainerHighest = Color(0xFFE9D8C8),
        outline = Color(0xFF9A8578),
        outlineVariant = Color(0xFFE2D2C4),
        inverseSurface = Color(0xFF372A22),
        inverseOnSurface = Color(0xFFFBEEE4),
        inversePrimary = lerp(accent, Color.White, 0.45f)
    ) else copy(
        primary = accent,
        // Bright ember/pastel accent takes dark text, never white.
        onPrimary = lerp(accent, Color.Black, 0.72f),
        primaryContainer = lerp(accent, Color.Black, 0.60f),
        onPrimaryContainer = lerp(accent, Color.White, 0.58f),
        secondary = lerp(secondary, Color(0xFFD8B49A), 0.35f),
        onSecondary = Color(0xFF33231B),
        // AMOLED: containers dim hard toward true black, like
        // the Waifu/Main AMOLED schemes, so cards barely lift
        // off the pure-black background.
        secondaryContainer = if (amoled) Color(0xFF171210)
            else Color(0xFF2B211B),
        onSecondaryContainer = Color(0xFFF0E2D6),
        tertiary = lerp(tertiary, Color(0xFFF2B25C), 0.35f),
        onTertiary = Color(0xFF38260E),
        tertiaryContainer = if (amoled) Color(0xFF171208)
            else Color(0xFF2E2414),
        onTertiaryContainer = Color(0xFFF7E8D2),
        background = if (amoled) Color.Black else Color(0xFF0D0A09),
        onBackground = Color(0xFFF5EDE8),
        surface = if (amoled) Color.Black else Color(0xFF171210),
        onSurface = Color(0xFFF5EDE8),
        surfaceVariant = if (amoled) Color(0xFF14100E)
            else Color(0xFF261D18),
        onSurfaceVariant = Color(0xFFC4B2A6),
        surfaceDim = if (amoled) Color.Black else Color(0xFF0D0A09),
        surfaceBright = if (amoled) Color(0xFF1B1512)
            else Color(0xFF31251E),
        surfaceContainerLowest = if (amoled) Color.Black
            else Color(0xFF090706),
        surfaceContainerLow = if (amoled) Color(0xFF0B0908)
            else Color(0xFF14100E),
        surfaceContainer = if (amoled) Color(0xFF100D0B)
            else Color(0xFF1B1512),
        surfaceContainerHigh = if (amoled) Color(0xFF14100E)
            else Color(0xFF241B16),
        surfaceContainerHighest = if (amoled) Color(0xFF1B1512)
            else Color(0xFF2E231C),
        outline = Color(0xFF9A8578),
        outlineVariant = if (amoled) Color(0xFF2A211C)
            else Color(0xFF3D2F27),
        inverseSurface = Color(0xFFF5EDE8),
        inverseOnSurface = Color(0xFF372A22),
        inversePrimary = lerp(accent, Color.Black, 0.25f)
    )
}


/**
 * Hibiki Main sakura identity (0.5.88), from the approved
 * sakura-pink / plum mockup: Hibiki's own look, not the
 * Blazify ember canvas and not a waifu character palette.
 * The seed scheme (Material You wallpaper colour when the
 * user enables it, otherwise the Hibiki palette) is warmed
 * toward sakura pink so the accent still follows the
 * wallpaper, while backgrounds/surfaces become plum steps
 * (true black in AMOLED, blush off-white in Light). Every
 * on-colour is paired with its container for contrast in
 * Light, Dark and AMOLED. Waifu schemes never pass through
 * here, so character colours cannot leak in or out.
 */
private fun ColorScheme.sakura(
    light: Boolean,
    amoled: Boolean = false
): ColorScheme {
    val accent = if (light) {
        lerp(primary, Color(0xFFB03060), 0.55f)
    } else {
        lerp(primary, Color(0xFFF48FB1), 0.55f)
    }
    return if (light) copy(
        primary = accent,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFD9E6),
        onPrimaryContainer = Color(0xFF4A1228),
        secondary = lerp(secondary, Color(0xFF7A4A63), 0.40f),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFF6DFEA),
        onSecondaryContainer = Color(0xFF3D1F30),
        tertiary = lerp(tertiary, Color(0xFF9C4668), 0.40f),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFFE3EC),
        onTertiaryContainer = Color(0xFF4A1F33),
        background = Color(0xFFFFF7FA),
        onBackground = Color(0xFF2B1420),
        surface = Color(0xFFFFFBFC),
        onSurface = Color(0xFF2B1420),
        surfaceVariant = Color(0xFFF3E0E9),
        onSurfaceVariant = Color(0xFF5C4350),
        surfaceDim = Color(0xFFEBD6E0),
        surfaceBright = Color(0xFFFFFBFC),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFFF1F6),
        surfaceContainer = Color(0xFFFBE7EF),
        surfaceContainerHigh = Color(0xFFF6DCE7),
        surfaceContainerHighest = Color(0xFFF0D0DE),
        outline = Color(0xFF9A7384),
        outlineVariant = Color(0xFFE3C6D2),
        inverseSurface = Color(0xFF40222F),
        inverseOnSurface = Color(0xFFFFEDF3),
        inversePrimary = lerp(accent, Color.White, 0.45f)
    ) else copy(
        primary = accent,
        onPrimary = Color(0xFF3D1224),
        primaryContainer = Color(0xFF5C2E44),
        onPrimaryContainer = Color(0xFFFFD9E6),
        secondary = lerp(secondary, Color(0xFFE3B7CC), 0.40f),
        onSecondary = Color(0xFF3D2231),
        secondaryContainer = if (amoled) Color(0xFF1C1017)
            else Color(0xFF3A2432),
        onSecondaryContainer = Color(0xFFF6DFEA),
        tertiary = lerp(tertiary, Color(0xFFF2A7BB), 0.40f),
        onTertiary = Color(0xFF3D1224),
        tertiaryContainer = if (amoled) Color(0xFF1C1017)
            else Color(0xFF40222F),
        onTertiaryContainer = Color(0xFFFFE3EC),
        background = if (amoled) Color.Black
            else Color(0xFF1D0F18),
        onBackground = Color(0xFFF7E8EF),
        surface = if (amoled) Color.Black
            else Color(0xFF26141F),
        onSurface = Color(0xFFF7E8EF),
        surfaceVariant = if (amoled) Color(0xFF140B11)
            else Color(0xFF38202E),
        onSurfaceVariant = Color(0xFFD8BCC9),
        surfaceDim = if (amoled) Color.Black
            else Color(0xFF1D0F18),
        surfaceBright = if (amoled) Color(0xFF1C1017)
            else Color(0xFF452A3A),
        surfaceContainerLowest = if (amoled) Color.Black
            else Color(0xFF150A11),
        surfaceContainerLow = if (amoled) Color(0xFF0D060A)
            else Color(0xFF22121B),
        surfaceContainer = if (amoled) Color(0xFF12090F)
            else Color(0xFF2B1824),
        surfaceContainerHigh = if (amoled) Color(0xFF180D14)
            else Color(0xFF36202E),
        surfaceContainerHighest = if (amoled) Color(0xFF1F111A)
            else Color(0xFF422838),
        outline = Color(0xFFA87E90),
        outlineVariant = if (amoled) Color(0xFF2B1A23)
            else Color(0xFF4A3040),
        inverseSurface = Color(0xFFF7E8EF),
        inverseOnSurface = Color(0xFF40222F),
        inversePrimary = lerp(accent, Color.Black, 0.25f)
    )
}

/** Selected design identity; screens read this, never mix looks. */
val LocalDesignIdentity = compositionLocalOf { DesignIdentity.MAIN }

/**
 * Layout structure (0.5.90): Waifu Theme now uses the Hibiki
 * Main layout/structure as its base - slim top bar, slim
 * Online hero, shortcut chips, compact search pill, Quick
 * picks swipe cards, shelf/grid cards, Made for you rows,
 * floating pill nav, ring mini player and the Main player
 * (centred title, like/dislike row, single Queue /
 * Equalizer / Sleep timer / Lyrics bottom bar - Queue is
 * the one queue entry since 0.5.96). The identity itself stays
 * WAIFU: companion colours, pose background, player wallpaper,
 * character logos, face greetings and see-through surfaces are
 * layered over that structure, and Material You still never
 * applies. Blazify keeps its own structure. Screens ask this
 * for STRUCTURE only; colours/art/greetings keep reading the
 * identity / LocalWaifuTheme, so the signature cannot leak
 * into Main or Blazify.
 */
@Composable
fun usesMainLayout(): Boolean =
    LocalDesignIdentity.current == DesignIdentity.MAIN ||
        LocalDesignIdentity.current == DesignIdentity.WAIFU

/** True when Waifu Theme UI is on; hero/mini-player read this. */
val LocalWaifuTheme = compositionLocalOf { false }

/** True when Liquid Glass style is on; cards read this to go translucent. */
val LocalLiquidGlass = compositionLocalOf { false }

@Composable
fun HibikiTheme(
    mode: ThemeMode = if (isSystemInDarkTheme()) ThemeMode.DARK else ThemeMode.LIGHT,
    liquidGlass: Boolean = false,
    dynamicColor: Boolean = true,
    waifuChoice: CompanionChoice? = null,
    identity: DesignIdentity = DesignIdentity.MAIN,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    // Material You dynamic colour applies ONLY when the Waifu
    // identity is off (0.5.77, kept in 0.5.81): a waifu scheme
    // is built from the fixed Hibiki base, so wallpaper colours
    // can never leak into it. In the Blazify identity the
    // wallpaper colour seeds the ember accent; the surfaces
    // are warmed by blazify() below.
    val useDynamic = dynamicColor &&
        identity != DesignIdentity.WAIFU && waifuChoice == null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when (mode) {
        // AMOLED deliberately skips dynamic color: it must stay true black.
        ThemeMode.AMOLED -> HibikiAmoled
        ThemeMode.DARK ->
            if (useDynamic) dynamicDarkColorScheme(context) else HibikiDark
        ThemeMode.LIGHT ->
            if (useDynamic) dynamicLightColorScheme(context) else HibikiLight
    }
    val themed = when (identity) {
        DesignIdentity.WAIFU -> if (waifuChoice != null) {
            colorScheme.waifu(
                waifuChoice,
                light = mode == ThemeMode.LIGHT,
                amoled = mode == ThemeMode.AMOLED
            )
        } else colorScheme
        DesignIdentity.BLAZIFY -> colorScheme.blazify(
            light = mode == ThemeMode.LIGHT,
            amoled = mode == ThemeMode.AMOLED
        )
        DesignIdentity.MAIN -> colorScheme.sakura(
            light = mode == ThemeMode.LIGHT,
            amoled = mode == ThemeMode.AMOLED
        )
    }
    // Blazify uses a rounder, more expressive radius scale
    // (pill search, capsule mini player, big rounded cards).
    // Hibiki Main (0.5.88) uses its own softer sakura scale
    // (slightly tighter than Blazify, so the two identities
    // do not read as one). Waifu Theme (0.5.90) sits on the
    // Main layout, so it takes the same Main radius scale;
    // only its colours/art/transparency differ.
    val shapes = when (identity) {
        DesignIdentity.BLAZIFY -> Shapes(
            extraSmall = RoundedCornerShape(10.dp),
            small = RoundedCornerShape(16.dp),
            medium = RoundedCornerShape(22.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(36.dp)
        )
        DesignIdentity.MAIN, DesignIdentity.WAIFU -> Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(26.dp),
            extraLarge = RoundedCornerShape(32.dp)
        )
    }
    CompositionLocalProvider(
        LocalLiquidGlass provides liquidGlass,
        LocalWaifuTheme provides
            (identity == DesignIdentity.WAIFU && waifuChoice != null),
        LocalDesignIdentity provides identity
    ) {
        MaterialTheme(
            colorScheme = themed, shapes = shapes, content = content
        )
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

/**
 * Card container color. Translucent whenever Liquid Glass is on, and
 * also translucent in Waifu Theme even with Liquid Glass off: per the
 * premium redesign's transparency rule, cards must stay a light, see
 * -through tint so the waifu background/artwork reads behind every
 * surface instead of a heavy opaque block. Outside Waifu Theme (plain
 * Material You, Liquid Glass off) the color is unchanged.
 */
@Composable
fun glassCardColor(base: Color): Color = when {
    LocalLiquidGlass.current -> base.copy(alpha = 0.45f)
    // 0.5.77: lighter still, so the waifu background reads
    // clearly behind cards, rows and search bars.
    LocalWaifuTheme.current -> base.copy(alpha = 0.50f)
    else -> base
}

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
