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
    val anywhere: Boolean = false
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
                anywhere = prefs.visualizerAnywhere()
            )
            loaded = true
        }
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
    }
}

/** App theme choice. AMOLED is true-black for OLED screens. */
enum class ThemeMode { LIGHT, DARK, AMOLED }

data class ThemeSettings(
    val mode: ThemeMode = ThemeMode.DARK,
    /** Translucent glassy cards with a subtle animated sheen. */
    val liquidGlass: Boolean = false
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
            _settings.value = ThemeSettings(prefs.themeMode(), prefs.liquidGlass())
            loaded = true
        }
    }

    fun update(context: Context, settings: ThemeSettings) {
        init(context)
        _settings.value = settings
        val prefs = HibikiPrefs(context.applicationContext)
        prefs.setThemeMode(settings.mode)
        prefs.setLiquidGlass(settings.liquidGlass)
    }
}
