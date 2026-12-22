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
    RAM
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

    fun update(context: Context, choice: CompanionChoice) {
        init(context)
        _choice.value = choice
        HibikiPrefs(context.applicationContext).setCompanionChoice(choice)
    }
}
