package com.dparadox.hibiki.audio

import android.content.Context
import com.dparadox.hibiki.data.HibikiPrefs
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.pow

/**
 * Hibiki's equalizer state. The 10 bands, bass boost and loudness are
 * processed by our own DSP in ExoPlayer's PCM pipeline
 * ([DspEqAudioProcessor]) because android.media.audiofx.Equalizer /
 * BassBoost attached to the session had NO audible effect on the
 * user's phone (OEM HAL silently ignoring session effects). DSP in
 * the pipeline is guaranteed audible and identical on every device:
 * always 10 bands, always available, no waiting for playback/session.
 *
 * The Virtualizer is DSP too (stereo mid/side widening in
 * [DspEqAudioProcessor]): the audiofx Virtualizer attached to the
 * session was just as inaudible on that phone as the audiofx EQ
 * was, so manual virtualizer changes did nothing there. [attach]
 * and [detach] remain as no-op API for the playback service.
 *
 * Preset edits are NOT auto-saved: moving a band or effect on a
 * built-in/user preset switches the label to Custom and sets
 * [EqState.hasUnsavedCustom]; the UI asks Save/Discard when the
 * user leaves the EQ screen. Only [saveUnsavedCustom],
 * [saveUserPreset], import, delete and [resetCustom] persist.
 *
 * Band levels keep the old millibel semantics for the UI
 * (-1500..+1500 mb = -15..+15 dB, fractions -1f..1f). Old saved
 * Custom presets / exported files with 5 bands are interpolated
 * to 10 on load/import.
 */
object EqualizerManager {

    const val BAND_COUNT = 10
    val CENTER_FREQS_HZ: List<Int> =
        listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
    const val MIN_LEVEL_MB = -1500
    const val MAX_LEVEL_MB = 1500
    const val MAX_GAIN_DB = 15f
    // Bass boost follows allEQ's DynamicsEngine.buildCurve()
    // exactly (see publishSnapshot): a low shelf folded into the
    // band curve, full depth up to 62 Hz fading out by 250 Hz,
    // 8 dB at 100%, and capped so band + shelf never exceeds
    // +15 dB. The old Hibiki shelf (+12.5 dB at 100 Hz stacked
    // on top of the bands) pushed Bankai X's low end ~+16 dB
    // into a tanh soft clipper, which tore vocals and bass.
    const val BASS_SHELF_MAX_DB = 8f
    const val BASS_SHELF_CEILING_DB = 15f
    // Loudness is Hibiki's own extra gain (allEQ has none in its
    // DPE path); it runs into the same limiter, so it stays clean.
    const val MAX_LOUDNESS_DB = 10f
    // Manual preamp slider range, like allEQ's preamp fader.
    // Presets carry their own preamp (usually negative headroom);
    // the slider edits the same value, so dragging it away from
    // a preset becomes an unsaved Custom edit like any effect.
    const val PREAMP_MIN_DB = -12f
    const val PREAMP_MAX_DB = 12f

    data class EqState(
        // DSP EQ is always available; kept for UI/API compatibility.
        val attached: Boolean = true,
        val bandCount: Int = BAND_COUNT,
        val centerFreqsHz: List<Int> = CENTER_FREQS_HZ,
        val minLevelMb: Int = MIN_LEVEL_MB,
        val maxLevelMb: Int = MAX_LEVEL_MB,
        val bandFractions: List<Float> = List(BAND_COUNT) { 0f },
        val presetName: String = "Flat",
        val bassStrength: Float = 0f,        // 0f..1f, allEQ shelf folded into bands
        val virtualizerStrength: Float = 0f, // 0f..1f, DSP stereo widening
        val loudnessGain: Float = 0f,        // 0f..1f, curved to 0..+10 dB DSP gain
        /**
         * True while the audible Custom tuning differs from the
         * last saved/selected preset and has not been saved yet.
         * Leaving the EQ screen in this state asks Save/Discard.
         */
        val hasUnsavedCustom: Boolean = false,
        val preAmpDb: Float = 0f,            // preset preamp, usually negative
        /** What the selected preset is for (small text in the UI). */
        val presetDescription: String = "",
        /** Presets the user saved themselves, in save order. */
        val userPresets: List<EqPreset> = emptyList()
    )

    /**
     * One EQ preset: 10 band fractions (31 Hz -> 16 kHz, of +/-15 dB)
     * PLUS the effect values that belong with it. Selecting a preset
     * applies bands, bass boost, loudness and virtualizer together,
     * so a preset is a complete tuned sound, not just a band curve.
     */
    data class EqPreset(
        val name: String,
        val bands: List<Float>,
        val bass: Float,
        val virtualizer: Float,
        val loudness: Float,
        val description: String,
        val preAmpDb: Float = 0f,
        val builtIn: Boolean = true
    )

    /**
     * Immutable snapshot consumed by [DspEqAudioProcessor] on the
     * playback thread. A new instance (with a bumped [version]) is
     * published on every change; the processor checks the version
     * once per buffer and copies the values into its own arrays.
     * [gainsDb] must never be mutated after publishing.
     */
    class DspSnapshot(
        // Effective band gains: user curve + allEQ bass shelf +
        // vocal preservation, already folded together.
        val gainsDb: FloatArray,
        val loudnessDb: Float,
        val preAmpDb: Float,
        val virtualizerStrength: Float,
        val version: Long
    )

    /**
     * Preloaded presets. Band values are fractions of +/-15 dB
     * (31, 62, 125, 250, 500, 1k, 2k, 4k, 8k, 16k Hz). Gains stay
     * sane (<= ~0.65 = +9.8 dB) except Bankai X's deliberate extreme
     * low end; the allEQ limiter handles peaks.
     * Effects: bass/virtualizer/loudness are 0f..1f and are applied
     * automatically when the preset is selected.
     */
    // x5, Waifu X, cop, Bankai X, Hoco HC2 Bass and Hoco HC2
    // Loud Safe are the user's own allEQ export
    // (allEQ_Presets_Backup.alleq) same-to-same: band gains in
    // dB (fractions below are dB / 15 at full precision, not
    // rounded), bassBoost % and preAmp dB. allEQ presets have
    // no virtualizer/loudness, so those stay 0 here - adding
    // any would change the sound away from allEQ's. Every preset is tuned moderate and musical for
    // both earphones and Bluetooth speakers: no 100% bass boost,
    // no extreme sub-bass, negative preamp for headroom so the
    // sound stays clean instead of tearing.
    val BUILT_IN_PRESETS: List<EqPreset> = listOf(
        EqPreset(
            name = "Flat",
            // dB: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0]
            bands = listOf(0.000f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f, 0.000f),
            bass = 0f, virtualizer = 0f, loudness = 0f,
            description = "No EQ, no effects - the song exactly as it was recorded.",
            preAmpDb = 0f
        ),
        EqPreset(
            name = "Anime OST",
            // dB: [3.5, 3, 2, 0.5, 0, 1.5, 2.5, 3.5, 4, 3]
            bands = listOf(0.233f, 0.200f, 0.133f, 0.033f, 0.000f, 0.100f, 0.167f, 0.233f, 0.267f, 0.200f),
            bass = 0.35f, virtualizer = 0.25f, loudness = 0.1f,
            description = "For anime openings & OST - punchy drums, bright vocals and sparkle, tuned clean for earphones and Bluetooth speakers.",
            preAmpDb = -3f
        ),
        EqPreset(
            name = "x5",
            // dB: [5.15625, 4.3125, 2.4375, -1.96875, -2.625, 0, 2.0625, 3.84375, 2.8125, 3.375]
            bands = listOf(0.34375f, 0.2875f, 0.1625f, -0.13125f, -0.175f, 0.000f, 0.1375f, 0.25625f, 0.1875f, 0.225f),
            bass = 0.4f, virtualizer = 0f, loudness = 0f,
            description = "Your allEQ tuning, same to same.",
            preAmpDb = -1f
        ),
        EqPreset(
            name = "Waifu X",
            // dB: [4.125, 3.375, 2.625, 1.5, 0.75, 1.594, 3.094, 5.719, 7.5, 5.813]
            bands = listOf(0.275f, 0.225f, 0.175f, 0.100f, 0.050f, 0.10625f, 0.20625f, 0.38125f, 0.500f, 0.3875f),
            bass = 0.25f, virtualizer = 0f, loudness = 0f,
            description = "For kawaii & Japanese cute songs - sweet vocals, soft bass, no harshness. Your allEQ tuning, same to same.",
            preAmpDb = -2f
        ),
        EqPreset(
            name = "cop",
            // dB: [6.75, 5.4375, 3.9375, 1.96875, 0.75, -1.59375, -2.15625, 4.59375, 5.4375, 2.90625]
            bands = listOf(0.450f, 0.3625f, 0.2625f, 0.13125f, 0.050f, -0.10625f, -0.14375f, 0.30625f, 0.3625f, 0.19375f),
            bass = 0.51f, virtualizer = 0f, loudness = 0f,
            description = "Your allEQ tuning, same to same.",
            preAmpDb = -2f
        ),
        EqPreset(
            name = "Bankai X",
            // dB: [8.344, 7.875, 5.25, 2.438, 0.75, -2.063, -3.469, 2.625, 3.563, 1.5]
            bands = listOf(0.55625f, 0.525f, 0.350f, 0.1625f, 0.050f, -0.1375f, -0.23125f, 0.175f, 0.2375f, 0.100f),
            bass = 0.55f, virtualizer = 0f, loudness = 0f,
            description = "Strong clean bass - deep rumble without tearing the speaker. Your allEQ tuning, same to same.",
            preAmpDb = -3f
        ),
        EqPreset(
            name = "Hoco HC2 Bass",
            // dB: [3, 7, 6, 3, 1, -1, -2, 2, 3, 1]
            bands = listOf(0.200f, 0.4666667f, 0.400f, 0.200f, 0.0666667f, -0.0666667f, -0.1333333f, 0.1333333f, 0.200f, 0.0666667f),
            bass = 0.4f, virtualizer = 0f, loudness = 0f,
            description = "Bass-boosted preset tuned for Hoco HC2 small drivers: strong 62-125Hz punch without wasting headroom on 31Hz, clear vocals and crisp highs",
            preAmpDb = -4f
        ),
        EqPreset(
            name = "Hoco HC2 Loud Safe",
            // dB: [0, 4, 4, 2, 0, -1, -2, 1, 2, 0]
            bands = listOf(0.000f, 0.2666667f, 0.2666667f, 0.1333333f, 0.000f, -0.0666667f, -0.1333333f, 0.0666667f, 0.1333333f, 0.000f),
            bass = 0.15f, virtualizer = 0f, loudness = 0f,
            description = "For 90-100% volume on Hoco HC2: gentler 62-125Hz punch so the passive radiator still moves, no 31Hz boost, lower bass boost and more pre-amp headroom with limiter on to protect the small drivers",
            preAmpDb = -6f
        ),
        EqPreset(
            name = "Bass",
            // dB: [5, 4.5, 3, 1.5, 0, -0.5, -0.5, 0, 0.5, 0.5]
            bands = listOf(0.333f, 0.300f, 0.200f, 0.100f, 0.000f, -0.033f, -0.033f, 0.000f, 0.033f, 0.033f),
            bass = 0.45f, virtualizer = 0.15f, loudness = 0.05f,
            description = "Strong, warm bass for everyday listening without going extreme.",
            preAmpDb = -3.5f
        ),
        EqPreset(
            name = "Vocal",
            // dB: [-2, -1.5, 0, 1, 3, 4, 3.5, 2, 1, 0]
            bands = listOf(-0.133f, -0.100f, 0.000f, 0.067f, 0.200f, 0.267f, 0.233f, 0.133f, 0.067f, 0.000f),
            bass = 0.1f, virtualizer = 0.2f, loudness = 0.15f,
            description = "Voices front and clear - podcasts, acoustic and vocal songs.",
            preAmpDb = -2.5f
        ),
        EqPreset(
            name = "Pop",
            // dB: [2.5, 2.5, 1.5, 0.5, 1, 2, 2.5, 3, 2.5, 2]
            bands = listOf(0.167f, 0.167f, 0.100f, 0.033f, 0.067f, 0.133f, 0.167f, 0.200f, 0.167f, 0.133f),
            bass = 0.3f, virtualizer = 0.3f, loudness = 0.1f,
            description = "Bright and catchy - modern pop with clear vocals and shine.",
            preAmpDb = -2.5f
        ),
        EqPreset(
            name = "Rock",
            // dB: [3.5, 3, 1.5, 0, -1, 0, 2, 3, 3.5, 2.5]
            bands = listOf(0.233f, 0.200f, 0.100f, 0.000f, -0.067f, 0.000f, 0.133f, 0.200f, 0.233f, 0.167f),
            bass = 0.35f, virtualizer = 0.2f, loudness = 0.1f,
            description = "Guitars and drums with bite - classic and modern rock.",
            preAmpDb = -3f
        ),
        EqPreset(
            name = "Hip Hop",
            // dB: [5.5, 5, 3.5, 1.5, 0, 0.5, 1, 1.5, 2, 1.5]
            bands = listOf(0.367f, 0.333f, 0.233f, 0.100f, 0.000f, 0.033f, 0.067f, 0.100f, 0.133f, 0.100f),
            bass = 0.55f, virtualizer = 0.25f, loudness = 0.1f,
            description = "Deep 808s and heavy kick, vocals kept readable on top.",
            preAmpDb = -4f
        ),
        EqPreset(
            name = "EDM",
            // dB: [5, 4.5, 2.5, 0.5, -0.5, 1, 2.5, 3.5, 4, 3.5]
            bands = listOf(0.333f, 0.300f, 0.167f, 0.033f, -0.033f, 0.067f, 0.167f, 0.233f, 0.267f, 0.233f),
            bass = 0.5f, virtualizer = 0.4f, loudness = 0.1f,
            description = "Big drops and wide synths - electronic and dance music.",
            preAmpDb = -4f
        ),
        EqPreset(
            name = "Jazz",
            // dB: [1.5, 1.5, 1, 0.5, 1, 2, 2.5, 2, 1.5, 1]
            bands = listOf(0.100f, 0.100f, 0.067f, 0.033f, 0.067f, 0.133f, 0.167f, 0.133f, 0.100f, 0.067f),
            bass = 0.2f, virtualizer = 0.35f, loudness = 0.05f,
            description = "Warm and spacious - jazz, classical and live recordings.",
            preAmpDb = -2f
        ),
        EqPreset(
            name = "Lo-fi",
            // dB: [2.5, 2, 1.5, 1, 0, -1, -2, -3, -4, -5]
            bands = listOf(0.167f, 0.133f, 0.100f, 0.067f, 0.000f, -0.067f, -0.133f, -0.200f, -0.267f, -0.333f),
            bass = 0.25f, virtualizer = 0.15f, loudness = 0.0f,
            description = "Dusty and mellow - lo-fi beats and chill study sessions.",
            preAmpDb = -1.5f
        ),
        EqPreset(
            name = "Night",
            // dB: [2, 1.5, 1, 0.5, 0, -0.5, -1.5, -2.5, -3.5, -4.5]
            bands = listOf(0.133f, 0.100f, 0.067f, 0.033f, 0.000f, -0.033f, -0.100f, -0.167f, -0.233f, -0.300f),
            bass = 0.2f, virtualizer = 0.1f, loudness = 0.0f,
            description = "Soft treble and gentle bass - late-night listening at low volume.",
            preAmpDb = -1f
        )
    )

    const val CUSTOM_DESCRIPTION =
        "Your saved Custom tuning. Reset returns it to flat."

    const val UNSAVED_CUSTOM_DESCRIPTION =
        "Unsaved Custom tuning. Leaving the equalizer asks whether " +
            "to save or discard it."

    const val CUSTOM = "Custom"

    // Saved-Custom effect values live under their own keys. The
    // shared fx_* keys always hold the CURRENTLY selected preset's
    // effects (applyPreset overwrites them), so reading Custom back
    // from the shared keys after a preset round-trip used to return
    // that preset's bass/virtualizer/loudness/preamp instead of
    // Custom's own. These keys are written only when Custom itself
    // is saved/reset/imported/deleted-into, never by preset applies.
    private const val KEY_CUSTOM_BASS = "fx_custom_bass"
    private const val KEY_CUSTOM_VIRTUALIZER = "fx_custom_virtualizer"
    private const val KEY_CUSTOM_LOUDNESS = "fx_custom_loudness"
    private const val KEY_CUSTOM_PREAMP = "fx_custom_preamp_db"

    private data class FxValues(
        val bass: Float,
        val virtualizer: Float,
        val loudness: Float,
        val preAmpDb: Float
    )

    /** Persist [fx] as the saved Custom effects (fx_custom_* keys). */
    private fun persistCustomEffects(fx: FxValues) {
        prefs?.setEffectValue(KEY_CUSTOM_BASS, fx.bass)
        prefs?.setEffectValue(KEY_CUSTOM_VIRTUALIZER, fx.virtualizer)
        prefs?.setEffectValue(KEY_CUSTOM_LOUDNESS, fx.loudness)
        prefs?.setEffectValue(KEY_CUSTOM_PREAMP, fx.preAmpDb)
    }

    /**
     * Saved Custom effects. Migration: installs from before the
     * fx_custom_* keys have none, so a missing key falls back to
     * the shared fx_* value (correct when Custom was the selected
     * preset at upgrade) and is then seeded into fx_custom_*, so a
     * later preset round-trip cannot lose it again. [fallback] is
     * used only when prefs are unavailable.
     */
    private fun savedCustomEffects(fallback: FxValues): FxValues {
        val p = prefs ?: return fallback
        fun read(customKey: String, sharedKey: String, fb: Float): Float {
            val saved = p.effectValue(customKey, Float.NaN)
            if (!saved.isNaN()) return saved
            val migrated = p.effectValue(sharedKey, fb)
            p.setEffectValue(customKey, migrated)
            return migrated
        }
        return FxValues(
            bass = read(KEY_CUSTOM_BASS, HibikiPrefs.KEY_BASS, fallback.bass),
            virtualizer = read(
                KEY_CUSTOM_VIRTUALIZER,
                HibikiPrefs.KEY_VIRTUALIZER,
                fallback.virtualizer
            ),
            loudness = read(
                KEY_CUSTOM_LOUDNESS, HibikiPrefs.KEY_LOUDNESS, fallback.loudness
            ),
            preAmpDb = read(
                KEY_CUSTOM_PREAMP, HibikiPrefs.KEY_PREAMP, fallback.preAmpDb
            )
        )
    }

    private val _state = MutableStateFlow(EqState())
    val state: StateFlow<EqState> = _state

    private val versionCounter = AtomicLong(0L)

    @Volatile
    private var snapshot = DspSnapshot(
        gainsDb = FloatArray(BAND_COUNT),
        loudnessDb = 0f,
        preAmpDb = 0f,
        virtualizerStrength = 0f,
        version = 0L
    )

    /**
     * The last saved/selected sound: what Discard returns to and
     * what manual edits are compared against. Captured after init,
     * preset apply, save, import, delete and reset - i.e. whenever
     * the audible state and the persisted state agree.
     */
    private data class Baseline(
        val presetName: String,
        val bandFractions: List<Float>,
        val bassStrength: Float,
        val virtualizerStrength: Float,
        val loudnessGain: Float,
        val preAmpDb: Float,
        val presetDescription: String
    )

    private var baseline: Baseline? = null

    private fun captureBaseline() {
        val s = _state.value
        baseline = Baseline(
            presetName = s.presetName,
            bandFractions = s.bandFractions,
            bassStrength = s.bassStrength,
            virtualizerStrength = s.virtualizerStrength,
            loudnessGain = s.loudnessGain,
            preAmpDb = s.preAmpDb,
            presetDescription = s.presetDescription
        )
    }

    fun dspSnapshot(): DspSnapshot = snapshot

    /** coerceIn passes NaN through; imported "NaN" must not poison DSP. */
    private fun Float.saneIn(min: Float, max: Float): Float =
        if (isNaN() || isInfinite()) 0f.coerceIn(min, max)
        else coerceIn(min, max)

    private var prefs: HibikiPrefs? = null

    /** Re-read EQ prefs after a backup restore (0.5.78). */
    fun reload(context: Context) {
        prefs = null
        baseline = null
        init(context)
    }

    fun init(context: Context) {
        if (prefs != null) return
        prefs = HibikiPrefs(context.applicationContext)
        val p = prefs!!
        val preset = p.eqPresetName()
        // Older saves could hold case-only duplicates ("Bass" and
        // "bass"); keep the last of each name, case-insensitively.
        val userPresets = loadUserPresets()
            .associateBy { it.name.lowercase() }.values.toList()
        // Custom's effects come from fx_custom_* (migrating from the
        // shared keys on first run); any other preset's are in the
        // shared keys. Seeding here, while Custom is selected and
        // the shared keys still hold Custom's values, is what makes
        // the migration exact.
        val sharedFx = FxValues(
            bass = p.effectValue(HibikiPrefs.KEY_BASS, 0f),
            virtualizer = p.effectValue(HibikiPrefs.KEY_VIRTUALIZER, 0f),
            loudness = p.effectValue(HibikiPrefs.KEY_LOUDNESS, 0f),
            preAmpDb = p.effectValue(
                HibikiPrefs.KEY_PREAMP,
                (BUILT_IN_PRESETS + userPresets).firstOrNull { it.name == preset }?.preAmpDb ?: 0f
            )
        )
        // A selected built-in/user preset carries its own effect
        // values; the shared keys only mirror them. Taking the
        // preset's values (not the possibly stale shared keys)
        // means a preset definition update - e.g. Waifu/Bankai
        // virtualizer+loudness going to allEQ's exact 0 - takes
        // effect on the next launch without re-tapping the
        // preset. Unsaved manual edits are never persisted, so
        // nothing of the user's is lost by this.
        val selectedPreset = (BUILT_IN_PRESETS + userPresets)
            .firstOrNull { it.name == preset }
        val fx = when {
            preset == CUSTOM -> savedCustomEffects(sharedFx)
            selectedPreset != null -> FxValues(
                bass = selectedPreset.bass,
                virtualizer = selectedPreset.virtualizer,
                loudness = selectedPreset.loudness,
                preAmpDb = selectedPreset.preAmpDb
            )
            else -> sharedFx
        }
        _state.value = EqState(
            attached = true,
            presetName = preset,
            bandFractions = fractionsFor(preset, userPresets),
            bassStrength = fx.bass.saneIn(0f, 1f),
            virtualizerStrength = fx.virtualizer.saneIn(0f, 1f),
            loudnessGain = fx.loudness.saneIn(0f, 1f),
            preAmpDb = fx.preAmpDb.saneIn(PREAMP_MIN_DB, PREAMP_MAX_DB),
            presetDescription = descriptionFor(preset, userPresets),
            userPresets = userPresets
        )
        captureBaseline()
        publishSnapshot()
    }

    /**
     * Kept for the playback service, which calls this with the
     * ExoPlayer audio session id. The virtualizer is DSP now
     * (mid/side widening in [DspEqAudioProcessor]) because the
     * audiofx Virtualizer was inaudible on devices whose HAL
     * ignores session effects, so there is nothing to attach.
     */
    fun attach(audioSessionId: Int) {
        // No-op: all EQ processing happens in the PCM pipeline.
    }

    /** All selectable presets: built-ins first, then the user's own. */
    fun allPresets(): List<EqPreset> = BUILT_IN_PRESETS + _state.value.userPresets

    fun presetByName(name: String): EqPreset? =
        allPresets().firstOrNull { it.name == name }

    /**
     * Apply a preset completely: bands AND its tuned bass boost,
     * virtualizer and loudness, all at once. Custom (and unknown
     * names) restore the saved Custom bands and Custom's own
     * fx_custom_* effect values (see [savedCustomEffects]), so a
     * round-trip through another preset returns Custom exactly as
     * saved. Applying any preset discards unsaved edits and
     * clears the flag; the UI asks Save/Discard first.
     */
    fun applyPreset(name: String) {
        val preset = presetByName(name)
        if (preset == null) {
            val current = _state.value
            val fx = savedCustomEffects(
                FxValues(
                    bass = current.bassStrength,
                    virtualizer = current.virtualizerStrength,
                    loudness = current.loudnessGain,
                    preAmpDb = current.preAmpDb
                )
            )
            prefs?.setEqPresetName(CUSTOM)
            // Shared keys mirror the now-current (Custom) sound, as
            // init() and discard read them for non-Custom presets.
            prefs?.setEffectValue(HibikiPrefs.KEY_BASS, fx.bass)
            prefs?.setEffectValue(HibikiPrefs.KEY_VIRTUALIZER, fx.virtualizer)
            prefs?.setEffectValue(HibikiPrefs.KEY_LOUDNESS, fx.loudness)
            prefs?.setEffectValue(HibikiPrefs.KEY_PREAMP, fx.preAmpDb)
            _state.value = current.copy(
                presetName = CUSTOM,
                bandFractions = fractionsFor(CUSTOM, current.userPresets),
                bassStrength = fx.bass,
                virtualizerStrength = fx.virtualizer,
                loudnessGain = fx.loudness,
                preAmpDb = fx.preAmpDb,
                presetDescription = CUSTOM_DESCRIPTION,
                hasUnsavedCustom = false
            )
            captureBaseline()
            publishSnapshot()
            return
        }
        prefs?.setEqPresetName(preset.name)
        prefs?.setEffectValue(HibikiPrefs.KEY_BASS, preset.bass)
        prefs?.setEffectValue(HibikiPrefs.KEY_VIRTUALIZER, preset.virtualizer)
        prefs?.setEffectValue(HibikiPrefs.KEY_LOUDNESS, preset.loudness)
        prefs?.setEffectValue(HibikiPrefs.KEY_PREAMP, preset.preAmpDb)
        _state.value = _state.value.copy(
            presetName = preset.name,
            bandFractions = preset.bands,
            bassStrength = preset.bass,
            virtualizerStrength = preset.virtualizer,
            loudnessGain = preset.loudness,
            preAmpDb = preset.preAmpDb,
            presetDescription = preset.description,
            hasUnsavedCustom = false
        )
        captureBaseline()
        publishSnapshot()
    }

    /**
     * Save the current bands + effects as the user's own preset.
     * Re-saving an existing user name overwrites it. Built-in names
     * and "Custom" are refused. Returns true on success.
     */
    fun saveUserPreset(name: String): Boolean {
        val clean = name.trim()
        // Case-insensitive: "custom" must not duplicate Custom,
        // and re-saving "bass" overwrites the existing "Bass"
        // instead of leaving two presets differing only by case.
        if (clean.isBlank() ||
            clean.equals(CUSTOM, ignoreCase = true)
        ) return false
        if (BUILT_IN_PRESETS.any { it.name.equals(clean, ignoreCase = true) }) {
            return false
        }
        val s = _state.value
        val preset = EqPreset(
            name = clean,
            bands = s.bandFractions,
            bass = s.bassStrength,
            virtualizer = s.virtualizerStrength,
            loudness = s.loudnessGain,
            description = "Your saved preset.",
            preAmpDb = s.preAmpDb,
            builtIn = false
        )
        val updated = s.userPresets.filter {
            !it.name.equals(clean, ignoreCase = true)
        } + preset
        persistUserPresets(updated)
        prefs?.setEqPresetName(clean)
        // Persist effects/preamp as well: manual edits no longer
        // auto-save them, and init() reads them back from prefs.
        prefs?.setEffectValue(HibikiPrefs.KEY_BASS, s.bassStrength)
        prefs?.setEffectValue(HibikiPrefs.KEY_VIRTUALIZER, s.virtualizerStrength)
        prefs?.setEffectValue(HibikiPrefs.KEY_LOUDNESS, s.loudnessGain)
        prefs?.setEffectValue(HibikiPrefs.KEY_PREAMP, s.preAmpDb)
        _state.value = s.copy(
            presetName = clean,
            presetDescription = preset.description,
            userPresets = updated,
            hasUnsavedCustom = false
        )
        captureBaseline()
        return true
    }

    /** Delete a user preset; if it was selected, keep the sound as Custom. */
    fun deleteUserPreset(name: String) {
        val s = _state.value
        val updated = s.userPresets.filter { it.name != name }
        if (updated.size == s.userPresets.size) return
        persistUserPresets(updated)
        if (s.presetName == name) {
            // Keep the current sound, now as the saved Custom.
            prefs?.setCustomBandFractions(s.bandFractions)
            persistCustomEffects(
                FxValues(
                    s.bassStrength, s.virtualizerStrength,
                    s.loudnessGain, s.preAmpDb
                )
            )
            prefs?.setEffectValue(HibikiPrefs.KEY_BASS, s.bassStrength)
            prefs?.setEffectValue(
                HibikiPrefs.KEY_VIRTUALIZER, s.virtualizerStrength
            )
            prefs?.setEffectValue(HibikiPrefs.KEY_LOUDNESS, s.loudnessGain)
            prefs?.setEffectValue(HibikiPrefs.KEY_PREAMP, s.preAmpDb)
            prefs?.setEqPresetName(CUSTOM)
            _state.value = s.copy(
                presetName = CUSTOM,
                presetDescription = CUSTOM_DESCRIPTION,
                userPresets = updated,
                hasUnsavedCustom = false
            )
            captureBaseline()
        } else {
            if (baseline?.presetName == name) {
                baseline = baseline?.copy(
                    presetName = CUSTOM,
                    presetDescription = CUSTOM_DESCRIPTION
                )
            }
            _state.value = s.copy(userPresets = updated)
        }
    }

    private fun descriptionFor(name: String, userPresets: List<EqPreset>): String {
        if (name == CUSTOM) return CUSTOM_DESCRIPTION
        return (BUILT_IN_PRESETS + userPresets)
            .firstOrNull { it.name == name }?.description
            ?: CUSTOM_DESCRIPTION
    }

    private fun loadUserPresets(): List<EqPreset> {
        val json = prefs?.eqUserPresetsJson().orEmpty()
        if (json.isBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                val name = obj.optString("name").trim()
                val bandsArray = obj.optJSONArray("bands")
                    ?: return@mapNotNull null
                if (name.isBlank() || bandsArray.length() == 0) {
                    return@mapNotNull null
                }
                EqPreset(
                    name = name,
                    bands = interpolateToBands(
                        FloatArray(bandsArray.length()) { b ->
                            bandsArray.optDouble(b, 0.0).toFloat()
                                .saneIn(-1f, 1f)
                        }
                    ),
                    bass = obj.optDouble("bass", 0.0).toFloat().saneIn(0f, 1f),
                    virtualizer = obj.optDouble("virtualizer", 0.0)
                        .toFloat().saneIn(0f, 1f),
                    loudness = obj.optDouble("loudness", 0.0)
                        .toFloat().saneIn(0f, 1f),
                    description = obj.optString("description")
                        .ifBlank { "Your saved preset." },
                    preAmpDb = obj.optDouble("preAmpDb", 0.0)
                        .toFloat().saneIn(PREAMP_MIN_DB, PREAMP_MAX_DB),
                    builtIn = false
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun persistUserPresets(presets: List<EqPreset>) {
        val array = JSONArray()
        for (preset in presets) {
            val obj = JSONObject()
            obj.put("name", preset.name)
            obj.put("bands", JSONArray(preset.bands.map { it.toDouble() }))
            obj.put("bass", preset.bass.toDouble())
            obj.put("virtualizer", preset.virtualizer.toDouble())
            obj.put("loudness", preset.loudness.toDouble())
            obj.put("description", preset.description)
            obj.put("preAmpDb", preset.preAmpDb.toDouble())
            array.put(obj)
        }
        prefs?.setEqUserPresetsJson(array.toString())
    }

    /** Export current EQ settings as JSON (version 3: bands + effects + description). */
    fun exportJson(): String {
        val s = _state.value
        val root = JSONObject()
        root.put("app", "Hibiki")
        root.put("type", "hibiki-eq-preset")
        root.put("version", 3)
        root.put("preset", s.presetName)
        root.put("bands", JSONArray(s.bandFractions.map { it.toDouble() }))
        root.put("centerFreqsHz", JSONArray(s.centerFreqsHz))
        root.put("bass", s.bassStrength.toDouble())
        root.put("virtualizer", s.virtualizerStrength.toDouble())
        root.put("loudness", s.loudnessGain.toDouble())
        root.put("description", s.presetDescription)
        root.put("preAmpDb", s.preAmpDb.toDouble())
        return root.toString(2)
    }

    /**
     * True when [text] is an importable EQ file (same shapes
     * [importJson] accepts), without applying anything. The UI
     * uses this to ask Save/Discard about unsaved edits only for
     * an import that will actually succeed.
     */
    fun canImportJson(text: String): Boolean {
        return try {
            val root = JSONObject(text)
            val pack = root.optJSONArray("presets")
            if (pack != null && pack.length() > 0) {
                return (0 until pack.length()).any { i ->
                    val gains = pack.optJSONObject(i)
                        ?.optJSONArray("bandGains")
                    gains != null && gains.length() > 0
                }
            }
            val gainsArray = root.optJSONArray("bandGains")
            if (gainsArray != null && gainsArray.length() > 0) return true
            val bandsArray = root.optJSONArray("bands") ?: return false
            bandsArray.length() > 0
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Import an EQ preset JSON previously exported by Hibiki (or a
     * plain {"bands":[...]} file). Old version-1 files with 5 bands
     * are interpolated to 10. Returns true on success. Imported
     * bands become the Custom preset and apply immediately.
     */

    /** Unique import name: never silently overwrite an earlier import. */
    private fun uniqueImportName(
        rawName: String,
        extraTaken: List<String> = emptyList()
    ): String {
        val taken = (BUILT_IN_PRESETS.map { it.name } +
            listOf(CUSTOM) +
            _state.value.userPresets.map { it.name } + extraTaken)
            .map { it.lowercase() }.toSet()
        if (rawName.lowercase() !in taken) return rawName
        var candidate = "$rawName (imported)"
        var n = 2
        while (candidate.lowercase() in taken) {
            candidate = "$rawName (imported $n)"
            n++
        }
        return candidate
    }

    fun importJson(text: String): Boolean {
        return try {
            val root = JSONObject(text)
            // allEQ preset pack (.alleq): {"format":"allEQ",
            // "type":"preset_pack","presets":[{name, description,
            // preAmpDb, bassBoostPercent, limiterEnabled,
            // bandGains:[dB x10]}]}. Import every preset as a
            // user preset and select the first one.
            val pack = root.optJSONArray("presets")
            if (pack != null && pack.length() > 0) {
                return importAllEqPack(pack)
            }
            // Single allEQ preset object with bandGains in dB.
            val gainsArray = root.optJSONArray("bandGains")
            if (gainsArray != null && gainsArray.length() > 0) {
                val single = JSONArray().put(root)
                return importAllEqPack(single)
            }
            val bandsArray = root.optJSONArray("bands") ?: return false
            if (bandsArray.length() == 0) return false
            val imported = FloatArray(bandsArray.length()) { i ->
                bandsArray.optDouble(i, 0.0).toFloat().saneIn(-1f, 1f)
            }
            val fractions = interpolateToBands(imported)
            val bass = root.optDouble("bass", _state.value.bassStrength.toDouble())
                .toFloat().saneIn(0f, 1f)
            val virt = root.optDouble(
                "virtualizer", _state.value.virtualizerStrength.toDouble()
            ).toFloat().saneIn(0f, 1f)
            val loud = root.optDouble(
                "loudness", _state.value.loudnessGain.toDouble()
            ).toFloat().saneIn(0f, 1f)
            val preAmp = root.optDouble(
                "preAmpDb", _state.value.preAmpDb.toDouble()
            ).toFloat().saneIn(PREAMP_MIN_DB, PREAMP_MAX_DB)
            prefs?.setEffectValue(HibikiPrefs.KEY_PREAMP, preAmp)
            prefs?.setEffectValue(HibikiPrefs.KEY_BASS, bass)
            prefs?.setEffectValue(HibikiPrefs.KEY_VIRTUALIZER, virt)
            prefs?.setEffectValue(HibikiPrefs.KEY_LOUDNESS, loud)
            // A named import is kept as the user's own preset (with
            // its description); a built-in name gets " (imported)"
            // so it never shadows the preloaded preset. Unnamed
            // files become Custom, as before.
            val rawName = root.optString("preset").trim()
            val description = root.optString("description").trim()
                .ifBlank { "Imported preset." }
            if (rawName.isBlank() ||
                rawName.equals(CUSTOM, ignoreCase = true)
            ) {
                prefs?.setCustomBandFractions(fractions)
                persistCustomEffects(FxValues(bass, virt, loud, preAmp))
                prefs?.setEqPresetName(CUSTOM)
                _state.value = _state.value.copy(
                    presetName = CUSTOM,
                    bandFractions = fractions,
                    bassStrength = bass,
                    virtualizerStrength = virt,
                    loudnessGain = loud,
                    preAmpDb = preAmp,
                    presetDescription = CUSTOM_DESCRIPTION,
                    hasUnsavedCustom = false
                )
            } else {
                val name = uniqueImportName(rawName)
                val preset = EqPreset(
                    name = name,
                    bands = fractions,
                    bass = bass,
                    virtualizer = virt,
                    loudness = loud,
                    description = description,
                    preAmpDb = preAmp,
                    builtIn = false
                )
                val updated = _state.value.userPresets
                    .filter { it.name != name } + preset
                persistUserPresets(updated)
                prefs?.setEqPresetName(name)
                _state.value = _state.value.copy(
                    presetName = name,
                    bandFractions = fractions,
                    bassStrength = bass,
                    virtualizerStrength = virt,
                    loudnessGain = loud,
                    preAmpDb = preAmp,
                    presetDescription = description,
                    userPresets = updated,
                    hasUnsavedCustom = false
                )
            }
            captureBaseline()
            publishSnapshot()
            true
        } catch (e: Exception) {
            false
        }
    }


    /**
     * Import allEQ presets (bandGains in dB, bassBoostPercent
     * 0..100, preAmpDb). Each becomes a user preset; a name that
     * collides with a built-in gets " (imported)". The first
     * imported preset is selected so the user hears it at once.
     */
    private fun importAllEqPack(pack: JSONArray): Boolean {
        val imported = mutableListOf<EqPreset>()
        for (i in 0 until pack.length()) {
            val obj = pack.optJSONObject(i) ?: continue
            val gains = obj.optJSONArray("bandGains") ?: continue
            if (gains.length() == 0) continue
            val rawName = obj.optString("name").trim()
                .ifBlank { "Imported ${i + 1}" }
            val name = uniqueImportName(
                rawName, imported.map { it.name }
            )
            val fractions = interpolateToBands(
                FloatArray(gains.length()) { b ->
                    (gains.optDouble(b, 0.0) / MAX_GAIN_DB)
                        .toFloat().saneIn(-1f, 1f)
                }
            )
            imported += EqPreset(
                name = name,
                bands = fractions,
                bass = (obj.optDouble("bassBoostPercent", 0.0) / 100.0)
                    .toFloat().saneIn(0f, 1f),
                // allEQ presets carry no virtualizer/loudness;
                // inventing values here would change the sound.
                virtualizer = 0f,
                loudness = 0f,
                description = obj.optString("description").trim()
                    .ifBlank { "Imported from allEQ." },
                preAmpDb = obj.optDouble("preAmpDb", 0.0)
                    .toFloat().saneIn(PREAMP_MIN_DB, PREAMP_MAX_DB),
                builtIn = false
            )
        }
        if (imported.isEmpty()) return false
        val names = imported.map { it.name }.toSet()
        val updated = _state.value.userPresets
            .filter { it.name !in names } + imported
        persistUserPresets(updated)
        val first = imported.first()
        prefs?.setEqPresetName(first.name)
        prefs?.setEffectValue(HibikiPrefs.KEY_BASS, first.bass)
        prefs?.setEffectValue(HibikiPrefs.KEY_VIRTUALIZER, first.virtualizer)
        prefs?.setEffectValue(HibikiPrefs.KEY_LOUDNESS, first.loudness)
        prefs?.setEffectValue(HibikiPrefs.KEY_PREAMP, first.preAmpDb)
        _state.value = _state.value.copy(
            presetName = first.name,
            bandFractions = first.bands,
            bassStrength = first.bass,
            virtualizerStrength = first.virtualizer,
            loudnessGain = first.loudness,
            preAmpDb = first.preAmpDb,
            presetDescription = first.description,
            userPresets = updated,
            hasUnsavedCustom = false
        )
        captureBaseline()
        publishSnapshot()
        return true
    }

    /**
     * Manual edit entry point. The new sound is audible at once
     * and the label switches to Custom, but NOTHING is persisted:
     * [EqState.hasUnsavedCustom] stays true until the user saves
     * (leaving the EQ screen asks Save/Discard). Dragging every
     * value back to exactly the saved/selected preset restores
     * that preset's label and clears the flag.
     */
    private fun applyManualEdit(updated: EqState) {
        val base = baseline
        val matchesBaseline = base != null &&
            updated.bandFractions == base.bandFractions &&
            updated.bassStrength == base.bassStrength &&
            updated.virtualizerStrength == base.virtualizerStrength &&
            updated.loudnessGain == base.loudnessGain &&
            updated.preAmpDb == base.preAmpDb
        _state.value = if (matchesBaseline && base != null) {
            updated.copy(
                presetName = base.presetName,
                presetDescription = base.presetDescription,
                hasUnsavedCustom = false
            )
        } else {
            updated.copy(
                presetName = CUSTOM,
                presetDescription = UNSAVED_CUSTOM_DESCRIPTION,
                hasUnsavedCustom = true
            )
        }
        publishSnapshot()
    }

    fun setBandFraction(band: Int, fraction: Float) {
        if (band !in 0 until BAND_COUNT) return
        val current = _state.value.bandFractions.toMutableList()
        while (current.size < BAND_COUNT) current.add(0f)
        current[band] = fraction.saneIn(-1f, 1f)
        applyManualEdit(_state.value.copy(bandFractions = current))
    }

    fun setBassStrength(value: Float) {
        applyManualEdit(
            _state.value.copy(bassStrength = value.saneIn(0f, 1f))
        )
    }

    fun setVirtualizerStrength(value: Float) {
        // DSP widening via the snapshot, like every other effect;
        // the old audiofx path never published a snapshot and was
        // inaudible on HALs that ignore session effects.
        applyManualEdit(
            _state.value.copy(
                virtualizerStrength = value.saneIn(0f, 1f)
            )
        )
    }

    fun setLoudnessGain(value: Float) {
        applyManualEdit(
            _state.value.copy(loudnessGain = value.saneIn(0f, 1f))
        )
    }

    /**
     * Manual preamp edit (-12..+12 dB), the same input gain the
     * presets carry. Goes through [applyManualEdit], so it is
     * audible at once, switches to unsaved Custom, and is only
     * persisted on Save (saveUnsavedCustom / saveUserPreset
     * already store preAmpDb); Discard restores the preset's
     * preamp and Reset Custom zeroes it.
     */
    fun setPreAmpDb(db: Float) {
        applyManualEdit(
            _state.value.copy(
                preAmpDb = db.saneIn(PREAMP_MIN_DB, PREAMP_MAX_DB)
            )
        )
    }

    /**
     * Persist the current (possibly unsaved) tuning as the saved
     * Custom preset: bands, bass, virtualizer, loudness, preamp.
     */
    fun saveUnsavedCustom() {
        val s = _state.value
        prefs?.setCustomBandFractions(s.bandFractions)
        persistCustomEffects(
            FxValues(
                s.bassStrength, s.virtualizerStrength,
                s.loudnessGain, s.preAmpDb
            )
        )
        prefs?.setEffectValue(HibikiPrefs.KEY_BASS, s.bassStrength)
        prefs?.setEffectValue(
            HibikiPrefs.KEY_VIRTUALIZER, s.virtualizerStrength
        )
        prefs?.setEffectValue(HibikiPrefs.KEY_LOUDNESS, s.loudnessGain)
        prefs?.setEffectValue(HibikiPrefs.KEY_PREAMP, s.preAmpDb)
        prefs?.setEqPresetName(CUSTOM)
        _state.value = s.copy(
            presetName = CUSTOM,
            presetDescription = CUSTOM_DESCRIPTION,
            hasUnsavedCustom = false
        )
        captureBaseline()
    }

    /**
     * Throw away unsaved edits and return to the last
     * saved/selected preset (built-in, user, or saved Custom),
     * bands and effects together.
     */
    fun discardUnsavedCustom() {
        val base = baseline
        if (base == null) {
            _state.value = _state.value.copy(hasUnsavedCustom = false)
            return
        }
        // Re-persist the baseline defensively; normally prefs
        // already hold it because edits are never auto-saved.
        // Saved Custom bands are only rewritten when the baseline
        // IS Custom, so discarding back to a preset never clobbers
        // the previously saved Custom tuning.
        prefs?.setEqPresetName(base.presetName)
        prefs?.setEffectValue(HibikiPrefs.KEY_BASS, base.bassStrength)
        prefs?.setEffectValue(
            HibikiPrefs.KEY_VIRTUALIZER, base.virtualizerStrength
        )
        prefs?.setEffectValue(HibikiPrefs.KEY_LOUDNESS, base.loudnessGain)
        prefs?.setEffectValue(HibikiPrefs.KEY_PREAMP, base.preAmpDb)
        if (base.presetName == CUSTOM) {
            prefs?.setCustomBandFractions(base.bandFractions)
            persistCustomEffects(
                FxValues(
                    base.bassStrength, base.virtualizerStrength,
                    base.loudnessGain, base.preAmpDb
                )
            )
        }
        _state.value = _state.value.copy(
            presetName = base.presetName,
            bandFractions = base.bandFractions,
            bassStrength = base.bassStrength,
            virtualizerStrength = base.virtualizerStrength,
            loudnessGain = base.loudnessGain,
            preAmpDb = base.preAmpDb,
            presetDescription = base.presetDescription,
            hasUnsavedCustom = false
        )
        publishSnapshot()
    }

    /**
     * Reset the saved Custom preset to flat: all bands and
     * effects zero, preamp zero, persisted immediately. Only
     * applies while Custom is selected.
     */
    fun resetCustom() {
        if (_state.value.presetName != CUSTOM) return
        val flat = List(BAND_COUNT) { 0f }
        prefs?.setCustomBandFractions(flat)
        persistCustomEffects(FxValues(0f, 0f, 0f, 0f))
        prefs?.setEffectValue(HibikiPrefs.KEY_BASS, 0f)
        prefs?.setEffectValue(HibikiPrefs.KEY_VIRTUALIZER, 0f)
        prefs?.setEffectValue(HibikiPrefs.KEY_LOUDNESS, 0f)
        prefs?.setEffectValue(HibikiPrefs.KEY_PREAMP, 0f)
        prefs?.setEqPresetName(CUSTOM)
        _state.value = _state.value.copy(
            bandFractions = flat,
            bassStrength = 0f,
            virtualizerStrength = 0f,
            loudnessGain = 0f,
            preAmpDb = 0f,
            presetDescription = CUSTOM_DESCRIPTION,
            hasUnsavedCustom = false
        )
        captureBaseline()
        publishSnapshot()
    }

    /** Kept for the playback service; DSP needs no teardown. */
    fun detach() {
        // No-op: see attach().
    }

    private fun fractionsFor(
        presetName: String,
        userPresets: List<EqPreset>
    ): List<Float> {
        if (presetName != CUSTOM) {
            val preset = (BUILT_IN_PRESETS + userPresets)
                .firstOrNull { it.name == presetName }
            if (preset != null) return preset.bands
            // Unknown name (e.g. from a newer version): fall through
            // to the saved Custom bands instead of flattening.
        }
        val saved = prefs?.customBandFractions().orEmpty()
        if (saved.isEmpty()) return List(BAND_COUNT) { 0f }
        // Old saves have 5 values; interpolate gracefully to 10.
        return interpolateToBands(saved.toFloatArray())
    }

    /** Linearly resample any band count (e.g. old 5) onto 10 bands. */
    private fun interpolateToBands(reference: FloatArray): List<Float> {
        if (reference.size == BAND_COUNT) {
            return reference.map { it.saneIn(-1f, 1f) }
        }
        if (reference.size == 1) {
            return List(BAND_COUNT) { reference[0].saneIn(-1f, 1f) }
        }
        return (0 until BAND_COUNT).map { band ->
            val position = band.toFloat() / (BAND_COUNT - 1) * (reference.size - 1)
            val lower = position.toInt().coerceIn(0, reference.size - 1)
            val upper = (lower + 1).coerceAtMost(reference.size - 1)
            val mix = position - lower
            (reference[lower] + (reference[upper] - reference[lower]) * mix)
                .saneIn(-1f, 1f)
        }
    }

    private fun publishSnapshot() {
        val s = _state.value
        val userGains = FloatArray(BAND_COUNT) { i ->
            (s.bandFractions.getOrElse(i) { 0f }).saneIn(-1f, 1f) * MAX_GAIN_DB
        }
        val bassPercent = s.bassStrength.saneIn(0f, 1f)
        val loudness = s.loudnessGain.saneIn(0f, 1f)

        // Effective curve copied from allEQ's
        // DynamicsEngine.buildCurve() (GPL-3.0, credited in the
        // README): bass boost is a low shelf folded into the
        // bands (full depth to 62 Hz, 0.6 at 125 Hz, 0.2 at
        // 250 Hz, 8 dB at 100%) that only fills headroom up to
        // the +15 dB ceiling, so band +15 with bass 100% stays
        // +15 instead of stacking into the limiter. When the
        // low end is pushed, a vocal-preservation boost (25% of
        // the bass push, max +2 dB) lifts 800 Hz - 3 kHz so
        // vocals stay clear instead of being buried and torn.
        val totalBassActive = maxOf(
            userGains.take(3).maxOrNull() ?: 0f,
            bassPercent * 6f
        )
        val vocalPreservation = if (totalBassActive > 1.5f) {
            (totalBassActive * 0.25f).coerceAtMost(2.0f)
        } else {
            0f
        }
        val gains = FloatArray(BAND_COUNT) { i ->
            val freqHz = CENTER_FREQS_HZ[i]
            val shelfDepth = when {
                freqHz <= 62 -> 1f
                freqHz <= 125 -> 0.6f
                freqHz <= 250 -> 0.2f
                else -> 0f
            }
            val shelf = bassPercent * BASS_SHELF_MAX_DB * shelfDepth
            val extraBass = shelf.coerceAtMost(
                (BASS_SHELF_CEILING_DB - userGains[i]).coerceAtLeast(0f)
            )
            val speechBoost =
                if (freqHz in 800..3000) vocalPreservation else 0f
            (userGains[i] + extraBass + speechBoost)
                .coerceIn(-20f, 20f)
        }
        snapshot = DspSnapshot(
            gainsDb = gains,
            // Anchored curve: preset range (<= 0.15) stays gentle,
            // manual upper range grows to +10 dB. The limiter in
            // DspEqAudioProcessor is its ceiling, like allEQ's.
            loudnessDb = MAX_LOUDNESS_DB * loudness.pow(1.35f),
            preAmpDb = s.preAmpDb.saneIn(PREAMP_MIN_DB, PREAMP_MAX_DB),
            virtualizerStrength = s.virtualizerStrength.saneIn(0f, 1f),
            version = versionCounter.incrementAndGet()
        )
    }

}
