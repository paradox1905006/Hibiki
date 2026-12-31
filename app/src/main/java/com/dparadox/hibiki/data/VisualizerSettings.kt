package com.dparadox.hibiki.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** How each visualizer band is drawn. */
enum class VisualizerStyle {
    /** One long smooth rounded beam/bar per band. */
    BEAM,

    /** Each band segmented into small stacked boxes (LED-style cubes). */
    BOX
}

/** Where the visualizer color comes from. */
enum class VisualizerColorMode {
    /** One user-picked static color. */
    STATIC,

    /** Automatic smooth RGB hue cycling. */
    RGB
}

data class VisualizerSettings(
    val style: VisualizerStyle = VisualizerStyle.BEAM,
    val colorMode: VisualizerColorMode = VisualizerColorMode.STATIC,
    /** ARGB color value for [VisualizerColorMode.STATIC]. */
    val staticColorArgb: Long = DEFAULT_COLOR_ARGB,
    /** Master on/off for the in-app + lock-screen visualizer. */
    val enabled: Boolean = true,
    /** Height scale 0.5f..1.6f. */
    val sizeScale: Float = 1f,
    /** Bounce/smoothing speed multiplier 0.4f..2f. */
    val speed: Float = 1f,
    /** Floating visualizer over other apps (needs overlay permission). */
    val anywhere: Boolean = false,
    /** Bar opacity 0.1f..1f (0.5.77). Position/style unchanged. */
    val opacity: Float = 1f,
    /** Bar thickness scale 0.4f..1.8f (0.5.77). */
    val thickness: Float = 1f
) {
    companion object {
        /** Soft pink matching the launcher icon. */
        const val DEFAULT_COLOR_ARGB: Long = 0xFFF48FB1
    }
}

/**
 * Process-wide visualizer settings, backed by [HibikiPrefs]. A StateFlow
 * so the now-playing screen, lock screen and settings preview all update
 * live when the user changes style or color.
 */
object VisualizerSettingsStore {

    private val _settings = MutableStateFlow(VisualizerSettings())
    val settings: StateFlow<VisualizerSettings> = _settings

    @Volatile
    private var loaded = false

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = HibikiPrefs(context.applicationContext)
            _settings.value = VisualizerSettings(
                style = prefs.visualizerStyle(),
                colorMode = prefs.visualizerColorMode(),
                staticColorArgb = prefs.visualizerStaticColorArgb(),
                enabled = prefs.visualizerEnabled(),
                sizeScale = prefs.visualizerSize().coerceIn(0.5f, 1.6f),
                speed = prefs.visualizerSpeed().coerceIn(0.4f, 2f),
                anywhere = prefs.visualizerAnywhere(),
                opacity = prefs.visualizerOpacity(),
                thickness = prefs.visualizerThickness()
            )
            loaded = true
        }
    }

    /** Re-read from prefs after a backup restore (0.5.77). */
    fun reload(context: Context) {
        synchronized(this) { loaded = false }
        init(context)
    }

    fun update(context: Context, settings: VisualizerSettings) {
        init(context)
        _settings.value = settings
        val prefs = HibikiPrefs(context.applicationContext)
        prefs.setVisualizerStyle(settings.style)
        prefs.setVisualizerColorMode(settings.colorMode)
        prefs.setVisualizerStaticColorArgb(settings.staticColorArgb)
        prefs.setVisualizerEnabled(settings.enabled)
        prefs.setVisualizerSize(settings.sizeScale)
        prefs.setVisualizerSpeed(settings.speed)
        prefs.setVisualizerAnywhere(settings.anywhere)
        prefs.setVisualizerOpacity(settings.opacity)
        prefs.setVisualizerThickness(settings.thickness)
    }
}

/** App theme choice. AMOLED is true-black for OLED screens. */
enum class ThemeMode { LIGHT, DARK, AMOLED }

/**
 * Design identity (0.5.81), like VaultX's multiple identities:
 * one complete look at a time, never mixed.
 *
 * [WAIFU] is the signature companion theme (character palette,
 * pose background, character logos, face greetings,
 * transparency) layered over the Hibiki Main layout/structure
 * (0.5.90; see usesMainLayout in Theme.kt). [MAIN] is that same
 * layout in sakura/plum with no waifu theme. [BLAZIFY] (0.5.87) is a
 * completely different layout structure - greeting-card home
 * with a Quick picks list, flat bottom navigation, capsule
 * mini player and a ring player over artwork-derived colour -
 * with no waifu art. Design inspiration: Blazify
 * (github.com/rajendra7169/blazify, GPL-3.0), credited here and
 * in the README; implemented Hibiki's own way, no Blazify
 * source code was copied. Material You applies only while the
 * identity is not [WAIFU].
 */
enum class DesignIdentity { WAIFU, MAIN, BLAZIFY }

data class ThemeSettings(
    val mode: ThemeMode = ThemeMode.DARK,
    /** Translucent glassy cards with a subtle animated sheen. */
    val liquidGlass: Boolean = false,
    /**
     * Material You dynamic colour (0.5.77). Applies ONLY when
     * Waifu Theme is off; the two never mix.
     */
    val materialYou: Boolean = true,
    /** Whole-app design identity; see [DesignIdentity]. */
    val identity: DesignIdentity = DesignIdentity.MAIN
)

/** Process-wide theme settings, backed by [HibikiPrefs]. */
object ThemeSettingsStore {
    private val _settings = MutableStateFlow(ThemeSettings())
    val settings: StateFlow<ThemeSettings> = _settings
    @Volatile private var loaded = false

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = HibikiPrefs(context.applicationContext)
            _settings.value = ThemeSettings(
                prefs.themeMode(), prefs.liquidGlass(),
                prefs.materialYouEnabled(),
                prefs.designIdentity()
            )
            loaded = true
            // One truth (0.5.87 audit): the identity wins over
            // the long-standing Waifu Theme flag. An older or
            // inconsistent backup could restore the two out of
            // sync (for example the removed third identity with
            // the waifu flag still on); without this, waifu
            // readers such as the lock screen could show waifu
            // art inside Blazify. Material You likewise never
            // applies in the Waifu identity (see HibikiTheme).
            val waifuExpected =
                _settings.value.identity == DesignIdentity.WAIFU
            if (prefs.waifuThemeEnabled() != waifuExpected) {
                WaifuThemeStore.setEnabled(context, waifuExpected)
            }
        }
    }

    /** Re-read from prefs after a backup restore (0.5.77). */
    fun reload(context: Context) {
        synchronized(this) { loaded = false }
        init(context)
    }

    fun update(context: Context, settings: ThemeSettings) {
        init(context)
        _settings.value = settings
        val prefs = HibikiPrefs(context.applicationContext)
        prefs.setThemeMode(settings.mode)
        prefs.setLiquidGlass(settings.liquidGlass)
        prefs.setMaterialYouEnabled(settings.materialYou)
        prefs.setDesignIdentity(settings.identity)
        // Keep the long-standing Waifu Theme flag in sync: it is
        // true exactly while the Waifu identity is selected, so
        // every existing waifu reader (background, lock screen,
        // floating visualizer, backup) keeps working unchanged.
        WaifuThemeStore.setEnabled(
            context, settings.identity == DesignIdentity.WAIFU
        )
    }
}
