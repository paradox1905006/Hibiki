package com.dparadox.hibiki.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Now Playing / mini-player art mode — one setting, three
 * behaviours, and the labels say exactly what each one does.
 * This replaces the old single boolean
 * "now_playing_show_art_card" (true = show thumbnail, false =
 * companion face), whose menu label "Hide thumbnail (character
 * face)" said the opposite of what the user saw: tapping it
 * showed the character face, and "hiding" never showed the
 * face. The three modes are:
 *
 * - SHOW_THUMBNAIL: the playing song's ORIGINAL thumbnail/art.
 *   (A song with no art at all still falls back to the
 *   companion face — there is nothing else to show — and the
 *   plain note icon only when even that is disabled.)
 * - CHARACTER_FACE: the CURRENT waifu theme's character face
 *   in the circle; tapping it cycles her expression happy ->
 *   shy -> angry, exactly as before.
 * - HIDDEN: nothing at all — no face, no thumbnail. The art
 *   area stays the same size (controls below do not move) but
 *   is fully transparent, so the background waifu picture
 *   behind it is clearly visible.
 *
 * The mode is stored in "hibiki_prefs" (same file as before)
 * and applies everywhere AlbumArt is used — Now Playing and
 * the mini-player — because AlbumArt reads it from here.
 * The old boolean is migrated once (true -> SHOW_THUMBNAIL,
 * false -> CHARACTER_FACE) and kept in sync on write, so the
 * lock screen and any other reader of the old key keep working.
 */
enum class ThumbnailMode(val label: String, val storedValue: String) {
    SHOW_THUMBNAIL("Show thumbnail", "show"),
    CHARACTER_FACE("Character face", "face"),
    HIDDEN("Hide thumbnail", "hidden");

    companion object {
        fun fromStored(value: String?): ThumbnailMode? =
            entries.firstOrNull { it.storedValue == value }
    }
}

object ThumbnailModeStore {
    const val KEY_MODE = "now_playing_thumbnail_mode"

    /** Legacy key, kept in sync (true = show thumbnail). */
    const val LEGACY_KEY_SHOW_ART_CARD = "now_playing_show_art_card"

    private const val PREFS = "hibiki_prefs"

    private val _mode = MutableStateFlow(ThumbnailMode.SHOW_THUMBNAIL)
    val mode: StateFlow<ThumbnailMode> = _mode.asStateFlow()

    private var initialized = false

    /** Read from prefs (migrating the old boolean once), update the flow. */
    fun read(context: Context): ThumbnailMode {
        val prefs = context.getSharedPreferences(
            PREFS, Context.MODE_PRIVATE
        )
        val mode = readFrom(prefs)
        _mode.value = mode
        initialized = true
        return mode
    }

    private fun readFrom(prefs: SharedPreferences): ThumbnailMode {
        val stored = prefs.getString(KEY_MODE, null)
        ThumbnailMode.fromStored(stored)?.let { return it }
        // First run after the upgrade: migrate the old boolean.
        // No old key at all (fresh install) -> show thumbnail.
        return if (prefs.contains(LEGACY_KEY_SHOW_ART_CARD)) {
            if (prefs.getBoolean(LEGACY_KEY_SHOW_ART_CARD, true)) {
                ThumbnailMode.SHOW_THUMBNAIL
            } else {
                ThumbnailMode.CHARACTER_FACE
            }
        } else {
            ThumbnailMode.SHOW_THUMBNAIL
        }
    }

    /** Persist the mode and publish it to every AlbumArt at once. */
    fun write(context: Context, mode: ThumbnailMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_MODE, mode.storedValue)
            .putBoolean(
                LEGACY_KEY_SHOW_ART_CARD,
                mode == ThumbnailMode.SHOW_THUMBNAIL
            )
            .apply()
        _mode.value = mode
        initialized = true
    }

    fun isInitialized(): Boolean = initialized
}

/**
 * The current thumbnail mode as Compose state. Reads (and
 * migrates) the stored value on first composition, then follows
 * every write — so changing the mode in the Now Playing menu
 * updates the mini-player art too, without reopening anything.
 */
@Composable
fun rememberThumbnailMode(): ThumbnailMode {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        ThumbnailModeStore.read(context)
    }
    val mode by ThumbnailModeStore.mode.collectAsState()
    return mode
}
