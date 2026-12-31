package com.dparadox.hibiki.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Which companion character face Hibiki shows next to the greeting
 * (and in the drawer header / terms welcome). [AUTO] rotates through
 * all characters automatically; any other value pins that character.
 */
enum class CompanionChoice {
    AUTO,
    NEZUKO,
    MITSURI,
    SHINOBU,
    HINATA,
    MARIN,
    ROXY,
    REM,
    RAM,
    MIKU,
    TETO,
    NERU
}

/** Process-wide companion choice, backed by [HibikiPrefs]. */
object CompanionStore {
    private val _choice = MutableStateFlow(CompanionChoice.AUTO)
    val choice: StateFlow<CompanionChoice> = _choice

    @Volatile
    private var loaded = false

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            _choice.value = HibikiPrefs(context.applicationContext).companionChoice()
            loaded = true
        }
    }

    /** Re-read from prefs after a backup restore (0.5.77). */
    fun reload(context: Context) {
        synchronized(this) { loaded = false }
        init(context)
    }

    fun update(context: Context, choice: CompanionChoice) {
        init(context)
        _choice.value = choice
        HibikiPrefs(context.applicationContext).setCompanionChoice(choice)
    }
}

/** Waifu Theme UI state: on/off + faint background opacity. */
data class WaifuThemeState(
    val enabled: Boolean = false,
    val backgroundOpacity: Float = 0.16f
)

object WaifuThemeStore {
    private val _state = MutableStateFlow(WaifuThemeState())
    val state: StateFlow<WaifuThemeState> = _state

    @Volatile
    private var loaded = false

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = HibikiPrefs(context.applicationContext)
            _state.value = WaifuThemeState(
                enabled = prefs.waifuThemeEnabled(),
                backgroundOpacity = prefs.waifuBackgroundOpacity()
            )
            loaded = true
        }
    }

    /** Re-read from prefs after a backup restore (0.5.77). */
    fun reload(context: Context) {
        synchronized(this) { loaded = false }
        init(context)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        init(context)
        _state.value = _state.value.copy(enabled = enabled)
        HibikiPrefs(context.applicationContext).setWaifuThemeEnabled(enabled)
    }

    fun setBackgroundOpacity(context: Context, opacity: Float) {
        init(context)
        val value = opacity.coerceIn(0f, 0.4f)
        _state.value = _state.value.copy(backgroundOpacity = value)
        HibikiPrefs(context.applicationContext).setWaifuBackgroundOpacity(value)
    }
}
