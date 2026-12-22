package com.dparadox.hibiki.audio

import android.content.Context
import android.media.audiofx.Virtualizer
import com.dparadox.hibiki.data.HibikiPrefs
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * Hibiki's equalizer state. The 10 bands, bass boost and loudness are
 * processed by our own DSP in ExoPlayer's PCM pipeline
 * ([DspEqAudioProcessor]) because android.media.audiofx.Equalizer /
 * BassBoost attached to the session had NO audible effect on the
 * user's phone (OEM HAL silently ignoring session effects). DSP in
 * the pipeline is guaranteed audible and identical on every device:
 * always 10 bands, always available, no waiting for playback/session.
 *
 * Only the Virtualizer remains an audiofx effect attached to the
 * player's session via [attach] (spatialization is not something a
 * simple PCM processor does well); if a device ignores it, the EQ,
 * bass and loudness still work.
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
    const val MAX_BASS_DB = 8f
    const val MAX_LOUDNESS_DB = 6f

    data class EqState(
        // DSP EQ is always available; kept for UI/API compatibility.
        val attached: Boolean = true,
        val bandCount: Int = BAND_COUNT,
        val centerFreqsHz: List<Int> = CENTER_FREQS_HZ,
        val minLevelMb: Int = MIN_LEVEL_MB,
        val maxLevelMb: Int = MAX_LEVEL_MB,
        val bandFractions: List<Float> = List(BAND_COUNT) { 0f },
        val presetName: String = "Flat",
        val bassStrength: Float = 0f,        // 0f..1f -> 0..+8 dB shelf
        val virtualizerStrength: Float = 0f, // 0f..1f, audiofx
        val loudnessGain: Float = 0f,        // 0f..1f -> 0..+6 dB DSP gain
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
        val gainsDb: FloatArray,
        val bassDb: Float,
        val loudnessDb: Float,
        val preAmpDb: Float,
        val version: Long
    )

    /**
     * Preloaded presets. Band values are fractions of +/-15 dB
     * (31, 62, 125, 250, 500, 1k, 2k, 4k, 8k, 16k Hz). Gains stay
     * sane (<= ~0.65 = +9.8 dB) except Bankai X's deliberate extreme
     * low end; the DSP preamp headroom + soft limiter handle peaks.
     * Effects: bass/virtualizer/loudness are 0f..1f and are applied
     * automatically when the preset is selected.
     */
    // Waifu X, Bankai X and Hoco HC2 Bass use the user's own allEQ
    // preset values same-to-same (band gains in dB, bassBoost %,
    // preAmp dB). Every preset is tuned moderate and musical for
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
            name = "Waifu X",
            // dB: [4.125, 3.375, 2.625, 1.5, 0.75, 1.594, 3.094, 5.719, 7.5, 5.813]
            bands = listOf(0.275f, 0.225f, 0.175f, 0.100f, 0.050f, 0.106f, 0.206f, 0.381f, 0.500f, 0.388f),
            bass = 0.25f, virtualizer = 0.2f, loudness = 0.05f,
            description = "For kawaii & Japanese cute songs - sweet vocals, soft bass, no harshness. Your allEQ tuning, same to same.",
            preAmpDb = -2f
        ),
        EqPreset(
            name = "Bankai X",
            // dB: [8.344, 7.875, 5.25, 2.438, 0.75, -2.063, -3.469, 2.625, 3.563, 1.5]
            bands = listOf(0.556f, 0.525f, 0.350f, 0.163f, 0.050f, -0.138f, -0.231f, 0.175f, 0.238f, 0.100f),
            bass = 0.55f, virtualizer = 0.15f, loudness = 0.05f,
            description = "Strong clean bass - deep rumble without tearing the speaker. Your allEQ tuning, same to same.",
            preAmpDb = -3f
        ),
        EqPreset(
            name = "Hoco HC2 Bass",
            // dB: [3, 7, 6, 3, 1, -1, -2, 2, 3, 1]
            bands = listOf(0.200f, 0.467f, 0.400f, 0.200f, 0.067f, -0.067f, -0.133f, 0.133f, 0.200f, 0.067f),
            bass = 0.4f, virtualizer = 0.1f, loudness = 0.05f,
            description = "Bass-boosted preset tuned for Hoco HC2 small drivers: strong 62-125Hz punch without wasting headroom on 31Hz, clear vocals and crisp highs",
            preAmpDb = -4f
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
        "Your own tuning. Move any band or effect and it is saved here automatically."

    const val CUSTOM = "Custom"

    private val _state = MutableStateFlow(EqState())
    val state: StateFlow<EqState> = _state

    private val versionCounter = AtomicLong(0L)

    @Volatile
    private var snapshot = DspSnapshot(
        gainsDb = FloatArray(BAND_COUNT),
        bassDb = 0f,
        loudnessDb = 0f,
        preAmpDb = 0f,
        version = 0L
    )

    fun dspSnapshot(): DspSnapshot = snapshot

    private var virtualizer: Virtualizer? = null
    private var prefs: HibikiPrefs? = null
    private var attachedSessionId: Int = -1

    fun init(context: Context) {
        if (prefs != null) return
        prefs = HibikiPrefs(context.applicationContext)
        val p = prefs!!
        val preset = p.eqPresetName()
        val userPresets = loadUserPresets()
        _state.value = EqState(
            attached = true,
            presetName = preset,
            bandFractions = fractionsFor(preset, userPresets),
            bassStrength = p.effectValue(HibikiPrefs.KEY_BASS, 0f),
            virtualizerStrength = p.effectValue(HibikiPrefs.KEY_VIRTUALIZER, 0f),
            loudnessGain = p.effectValue(HibikiPrefs.KEY_LOUDNESS, 0f),
            preAmpDb = p.effectValue(
                HibikiPrefs.KEY_PREAMP,
                (BUILT_IN_PRESETS + userPresets).firstOrNull { it.name == preset }?.preAmpDb ?: 0f
            ),
            presetDescription = descriptionFor(preset, userPresets),
            userPresets = userPresets
        )
        publishSnapshot()
    }

    /**
     * Attach the audiofx Virtualizer to the ExoPlayer audio session.
     * The EQ/bass/loudness DSP needs no session and is always on;
     * this only exists for the virtualizer. Safe to call repeatedly;
     * ignores 0/unset ids and no-ops on the same session.
     */
    fun attach(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        if (audioSessionId == attachedSessionId && virtualizer != null) {
            applyVirtualizer()
            return
        }
        releaseVirtualizer()
        attachedSessionId = audioSessionId
        virtualizer = try {
            Virtualizer(0, audioSessionId).apply { enabled = true }
        } catch (e: Exception) {
            // Unsupported on this device: allow a later retry, and
            // everything else (DSP EQ/bass/loudness) keeps working.
            attachedSessionId = -1
            null
        }
        applyVirtualizer()
    }

    /** All selectable presets: built-ins first, then the user's own. */
    fun allPresets(): List<EqPreset> = BUILT_IN_PRESETS + _state.value.userPresets

    fun presetByName(name: String): EqPreset? =
        allPresets().firstOrNull { it.name == name }

    /**
     * Apply a preset completely: bands AND its tuned bass boost,
     * virtualizer and loudness, all at once. Unknown names fall
     * back to Custom (saved bands, effects untouched).
     */
    fun applyPreset(name: String) {
        val preset = presetByName(name)
        if (preset == null) {
            prefs?.setEqPresetName(CUSTOM)
            _state.value = _state.value.copy(
                presetName = CUSTOM,
                bandFractions = fractionsFor(CUSTOM, _state.value.userPresets),
                presetDescription = CUSTOM_DESCRIPTION
            )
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
            presetDescription = preset.description
        )
        publishSnapshot()
        applyVirtualizer()
    }

    /**
     * Save the current bands + effects as the user's own preset.
     * Re-saving an existing user name overwrites it. Built-in names
     * and "Custom" are refused. Returns true on success.
     */
    fun saveUserPreset(name: String): Boolean {
        val clean = name.trim()
        if (clean.isBlank() || clean == CUSTOM) return false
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
        val updated = s.userPresets.filter { it.name != clean } + preset
        persistUserPresets(updated)
        prefs?.setEqPresetName(clean)
        _state.value = s.copy(
            presetName = clean,
            presetDescription = preset.description,
            userPresets = updated
        )
        return true
    }

    /** Delete a user preset; if it was selected, keep the sound as Custom. */
    fun deleteUserPreset(name: String) {
        val s = _state.value
        val updated = s.userPresets.filter { it.name != name }
        if (updated.size == s.userPresets.size) return
        persistUserPresets(updated)
        if (s.presetName == name) {
            prefs?.setCustomBandFractions(s.bandFractions)
            prefs?.setEqPresetName(CUSTOM)
            _state.value = s.copy(
                presetName = CUSTOM,
                presetDescription = CUSTOM_DESCRIPTION,
                userPresets = updated
            )
        } else {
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
                                .coerceIn(-1f, 1f)
                        }
                    ),
                    bass = obj.optDouble("bass", 0.0).toFloat().coerceIn(0f, 1f),
                    virtualizer = obj.optDouble("virtualizer", 0.0)
                        .toFloat().coerceIn(0f, 1f),
                    loudness = obj.optDouble("loudness", 0.0)
                        .toFloat().coerceIn(0f, 1f),
                    description = obj.optString("description")
                        .ifBlank { "Your saved preset." },
                    preAmpDb = obj.optDouble("preAmpDb", 0.0)
                        .toFloat().coerceIn(-12f, 6f),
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
     * Import an EQ preset JSON previously exported by Hibiki (or a
     * plain {"bands":[...]} file). Old version-1 files with 5 bands
     * are interpolated to 10. Returns true on success. Imported
     * bands become the Custom preset and apply immediately.
     */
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
                bandsArray.optDouble(i, 0.0).toFloat().coerceIn(-1f, 1f)
            }
            val fractions = interpolateToBands(imported)
            val bass = root.optDouble("bass", _state.value.bassStrength.toDouble())
                .toFloat().coerceIn(0f, 1f)
            val virt = root.optDouble(
                "virtualizer", _state.value.virtualizerStrength.toDouble()
            ).toFloat().coerceIn(0f, 1f)
            val loud = root.optDouble(
                "loudness", _state.value.loudnessGain.toDouble()
            ).toFloat().coerceIn(0f, 1f)
            val preAmp = root.optDouble(
                "preAmpDb", _state.value.preAmpDb.toDouble()
            ).toFloat().coerceIn(-12f, 6f)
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
            if (rawName.isBlank() || rawName == CUSTOM) {
                prefs?.setCustomBandFractions(fractions)
                prefs?.setEqPresetName(CUSTOM)
                _state.value = _state.value.copy(
                    presetName = CUSTOM,
                    bandFractions = fractions,
                    bassStrength = bass,
                    virtualizerStrength = virt,
                    loudnessGain = loud,
                    preAmpDb = preAmp,
                    presetDescription = CUSTOM_DESCRIPTION
                )
            } else {
                val name = if (BUILT_IN_PRESETS.any {
                        it.name.equals(rawName, ignoreCase = true)
                    }
                ) {
                    "$rawName (imported)"
                } else {
                    rawName
                }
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
                    userPresets = updated
                )
            }
            publishSnapshot()
            applyVirtualizer()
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
            val name = if (BUILT_IN_PRESETS.any {
                    it.name.equals(rawName, ignoreCase = true)
                }
            ) {
                "$rawName (imported)"
            } else {
                rawName
            }
            val fractions = interpolateToBands(
                FloatArray(gains.length()) { b ->
                    (gains.optDouble(b, 0.0) / MAX_GAIN_DB)
                        .toFloat().coerceIn(-1f, 1f)
                }
            )
            imported += EqPreset(
                name = name,
                bands = fractions,
                bass = (obj.optDouble("bassBoostPercent", 0.0) / 100.0)
                    .toFloat().coerceIn(0f, 1f),
                virtualizer = 0.15f,
                loudness = 0.05f,
                description = obj.optString("description").trim()
                    .ifBlank { "Imported from allEQ." },
                preAmpDb = obj.optDouble("preAmpDb", 0.0)
                    .toFloat().coerceIn(-12f, 6f),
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
            userPresets = updated
        )
        publishSnapshot()
        applyVirtualizer()
        return true
    }

    fun setBandFraction(band: Int, fraction: Float) {
        if (band !in 0 until BAND_COUNT) return
        val current = _state.value.bandFractions.toMutableList()
        while (current.size < BAND_COUNT) current.add(0f)
        current[band] = fraction.coerceIn(-1f, 1f)
        prefs?.setCustomBandFractions(current)
        prefs?.setEqPresetName(CUSTOM)
        _state.value = _state.value.copy(
            presetName = CUSTOM,
            bandFractions = current,
            presetDescription = CUSTOM_DESCRIPTION
        )
        publishSnapshot()
    }

    fun setBassStrength(value: Float) {
        val v = value.coerceIn(0f, 1f)
        prefs?.setEffectValue(HibikiPrefs.KEY_BASS, v)
        // Touching an effect by hand makes it your own tuning.
        prefs?.setCustomBandFractions(_state.value.bandFractions)
        prefs?.setEqPresetName(CUSTOM)
        _state.value = _state.value.copy(
            bassStrength = v,
            presetName = CUSTOM,
            presetDescription = CUSTOM_DESCRIPTION
        )
        publishSnapshot()
    }

    fun setVirtualizerStrength(value: Float) {
        val v = value.coerceIn(0f, 1f)
        prefs?.setEffectValue(HibikiPrefs.KEY_VIRTUALIZER, v)
        // Touching an effect by hand makes it your own tuning.
        prefs?.setCustomBandFractions(_state.value.bandFractions)
        prefs?.setEqPresetName(CUSTOM)
        _state.value = _state.value.copy(
            virtualizerStrength = v,
            presetName = CUSTOM,
            presetDescription = CUSTOM_DESCRIPTION
        )
        applyVirtualizer()
    }

    fun setLoudnessGain(value: Float) {
        val v = value.coerceIn(0f, 1f)
        prefs?.setEffectValue(HibikiPrefs.KEY_LOUDNESS, v)
        // Touching an effect by hand makes it your own tuning.
        prefs?.setCustomBandFractions(_state.value.bandFractions)
        prefs?.setEqPresetName(CUSTOM)
        _state.value = _state.value.copy(
            loudnessGain = v,
            presetName = CUSTOM,
            presetDescription = CUSTOM_DESCRIPTION
        )
        publishSnapshot()
    }

    /** Release the audiofx virtualizer (playback service going away). */
    fun detach() {
        releaseVirtualizer()
        attachedSessionId = -1
        // attached stays true: the DSP EQ is always available and the
        // sliders must keep working for the next playback.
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
            return reference.map { it.coerceIn(-1f, 1f) }
        }
        if (reference.size == 1) {
            return List(BAND_COUNT) { reference[0].coerceIn(-1f, 1f) }
        }
        return (0 until BAND_COUNT).map { band ->
            val position = band.toFloat() / (BAND_COUNT - 1) * (reference.size - 1)
            val lower = position.toInt().coerceIn(0, reference.size - 1)
            val upper = (lower + 1).coerceAtMost(reference.size - 1)
            val mix = position - lower
            (reference[lower] + (reference[upper] - reference[lower]) * mix)
                .coerceIn(-1f, 1f)
        }
    }

    private fun publishSnapshot() {
        val s = _state.value
        val gains = FloatArray(BAND_COUNT) { i ->
            (s.bandFractions.getOrElse(i) { 0f }).coerceIn(-1f, 1f) * MAX_GAIN_DB
        }
        snapshot = DspSnapshot(
            gainsDb = gains,
            bassDb = s.bassStrength.coerceIn(0f, 1f) * MAX_BASS_DB,
            loudnessDb = s.loudnessGain.coerceIn(0f, 1f) * MAX_LOUDNESS_DB,
            preAmpDb = s.preAmpDb.coerceIn(-12f, 6f),
            version = versionCounter.incrementAndGet()
        )
    }

    private fun applyVirtualizer() {
        try {
            virtualizer?.setStrength(
                (_state.value.virtualizerStrength * 1000).roundToInt().toShort()
            )
        } catch (e: Exception) {
            // Ignore: effect may have been released by the system.
        }
    }

    private fun releaseVirtualizer() {
        try { virtualizer?.release() } catch (e: Exception) { }
        virtualizer = null
    }
}
