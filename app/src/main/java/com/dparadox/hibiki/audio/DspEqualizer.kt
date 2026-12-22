package com.dparadox.hibiki.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Hibiki's own DSP equalizer, running inside ExoPlayer's PCM pipeline
 * (DefaultAudioSink audio-processor chain, before the FFT visualizer
 * tap so the visualizer shows the EQ'd audio).
 *
 * Why not android.media.audiofx.Equalizer? On the user's phone the
 * audiofx Equalizer/BassBoost attached to the session produced no
 * audible change at all (some OEM audio HALs silently ignore session
 * effects). Processing the PCM ourselves is guaranteed audible on
 * every device. The Virtualizer is DSP too (stereo mid/side
 * widening below): the audiofx Virtualizer was equally inaudible
 * on that phone, which is why manual virtualizer changes seemed
 * to do nothing while presets (bands + bass + loudness changing
 * together) were clearly audible.
 *
 * Chain per channel:
 *   10 peaking biquads (RBJ cookbook, Q = sqrt(2) ~= one octave)
 *   at 31/62/125/250/500/1k/2k/4k/8k/16k Hz, -15..+15 dB each
 *   + 1 low-shelf biquad at 100 Hz for bass boost (0..+12.5 dB)
 *   -> stereo mid/side widening for the virtualizer (side gain
 *      1.0..1.9, mid/center untouched; stereo only)
 *   -> preset preamp + headroom (-0.25 * max positive boost,
 *      capped at -3 dB so manual bass is not compensated away)
 *      + loudness gain
 *   -> soft clipper (linear up to 0.7, tanh knee, asymptote 0.95)
 *
 * Gain changes are ramped with a ~50 ms time constant per buffer so
 * dragging a slider does not zipper/click. When every band, bass and
 * loudness are (settled at) zero the processor is a bit-exact
 * passthrough. Handles PCM16 and PCM_FLOAT, same format out; any
 * other encoding returns NOT_SET so the chain bypasses this
 * processor instead of failing playback.
 *
 * Threading: queueInput runs on ExoPlayer's playback thread. Targets
 * come from EqualizerManager's volatile immutable snapshot; a version
 * counter is checked once per buffer. No allocations in the hot loop
 * beyond the framework output buffer.
 */
@UnstableApi
class DspEqAudioProcessor : BaseAudioProcessor() {

    private var sampleRate = 44100
    private var channelCount = 2
    private var encoding = C.ENCODING_PCM_16BIT

    // Target values from EqualizerManager (updated on version change).
    private val targetGainsDb = FloatArray(BAND_COUNT)
    private var targetBassDb = 0f
    private var targetLoudnessDb = 0f
    private var targetPreAmpDb = 0f
    private var targetVirtualizer = 0f
    private var seenVersion = -1L

    // Smoothed (currently audible) values, ramped toward targets.
    private val currentGainsDb = FloatArray(BAND_COUNT)
    private var currentBassDb = 0f
    private var currentLoudnessDb = 0f
    private var currentPreAmpDb = 0f
    private var currentVirtualizer = 0f

    // One frame of samples, reused; mid/side widening needs both
    // stereo channels of a frame before either is written out.
    private val frameSamples = DoubleArray(MAX_CHANNELS)

    // Biquad coefficients, FILTER_COUNT * 5 doubles: b0,b1,b2,a1,a2
    // (a0 normalized to 1). Shared by all channels.
    private val coefficients = DoubleArray(FILTER_COUNT * 5)
    private var coefficientsDirty = true

    // Per-channel filter state: channels * FILTER_COUNT * (x1,x2,y1,y2).
    private var filterState = DoubleArray(0)

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        if (inputAudioFormat.sampleRate <= 0 ||
            inputAudioFormat.channelCount !in 1..MAX_CHANNELS
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        encoding = enc
        if (inputAudioFormat.sampleRate != sampleRate) {
            sampleRate = inputAudioFormat.sampleRate
            coefficientsDirty = true
        }
        channelCount = inputAudioFormat.channelCount
        val needed = channelCount * FILTER_COUNT * 4
        if (filterState.size != needed) {
            filterState = DoubleArray(needed)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frames = remaining / (bytesPerSample * channelCount)
        if (frames == 0) {
            // Partial frame: forward untouched rather than drop bytes.
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        refreshTargets()
        val settled = rampTowardTargets(frames)

        if (settled && isFlat(targetGainsDb, targetBassDb, targetLoudnessDb) &&
            abs(targetPreAmpDb) < SNAP_DB && targetVirtualizer < 0.001f
        ) {
            // Bit-exact passthrough: flat EQ must not touch the audio.
            // Clear state once so a later boost starts from silence.
            if (filterState.any { it != 0.0 }) filterState.fill(0.0)
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val filtersActive = !isFlat(currentGainsDb, currentBassDb, 0f)
        if (filtersActive && coefficientsDirty) {
            computeCoefficients()
            coefficientsDirty = false
        }

        // Preamp headroom from the smoothed boosts (so it ramps with
        // them), plus the user's loudness gain on top. Loudness is
        // deliberately not compensated away; the soft clipper below
        // is its limiter. The compensation factor/cap are gentler
        // than the old -0.35 * maxBoost: that ate a third of every
        // manual bass increase as broadband turn-down, which made
        // manual sliders feel weak next to presets. The soft
        // clipper remains the
        // anti-clipping limiter for the extra level.
        var maxBoostDb = max(0f, currentBassDb)
        for (g in currentGainsDb) if (g > maxBoostDb) maxBoostDb = g
        val headroomDb = min(0.25f * maxBoostDb, 3f)
        val totalGainDb = currentPreAmpDb - headroomDb + currentLoudnessDb
        val gain = 10.0.pow(totalGainDb / 20.0)
        // Virtualizer side gain: preset strengths (0.1..0.4) give a
        // gentle 1.06..1.30 widening; manual full strength reaches
        // 1.9, which is unmistakably wider. Center (mid) is never
        // touched, so vocals stay put and only the stereo edges
        // move outward.
        val sideGain = 1.0 + 0.9 * currentVirtualizer.toDouble().pow(1.2)

        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val output = replaceOutputBuffer(remaining)
        output.order(ByteOrder.LITTLE_ENDIAN)

        if (encoding == C.ENCODING_PCM_FLOAT) {
            for (frame in 0 until frames) {
                for (ch in 0 until channelCount) {
                    var sample = inputBuffer.float.toDouble()
                    if (filtersActive) sample = runFilters(ch, sample)
                    frameSamples[ch] = sample
                }
                applyWidening(sideGain)
                for (ch in 0 until channelCount) {
                    output.putFloat(
                        softClip(frameSamples[ch] * gain).toFloat()
                    )
                }
            }
        } else {
            for (frame in 0 until frames) {
                for (ch in 0 until channelCount) {
                    var sample = inputBuffer.short / 32768.0
                    if (filtersActive) sample = runFilters(ch, sample)
                    frameSamples[ch] = sample
                }
                applyWidening(sideGain)
                for (ch in 0 until channelCount) {
                    val clipped = softClip(frameSamples[ch] * gain)
                    output.putShort(
                        (clipped * 32768.0).roundToInt()
                            .coerceIn(-32768, 32767).toShort()
                    )
                }
            }
        }
        // Forward any trailing partial-frame bytes untouched.
        while (inputBuffer.hasRemaining()) output.put(inputBuffer.get())
        output.flip()
    }

    override fun onFlush() {
        // Seek / discontinuity: drop filter history to avoid a thump
        // from the previous position. Smoothed gains are kept.
        filterState.fill(0.0)
    }

    override fun onReset() {
        filterState.fill(0.0)
        coefficientsDirty = true
        seenVersion = -1L
    }

    /** Mid/side stereo widening in place on [frameSamples]. */
    private fun applyWidening(sideGain: Double) {
        if (channelCount != 2 || sideGain <= 1.0) return
        val mid = (frameSamples[0] + frameSamples[1]) * 0.5
        val side = (frameSamples[0] - frameSamples[1]) * 0.5 * sideGain
        frameSamples[0] = mid + side
        frameSamples[1] = mid - side
    }

    /** Pull new targets if EqualizerManager published a new snapshot. */
    private fun refreshTargets() {
        val snapshot = EqualizerManager.dspSnapshot()
        if (snapshot.version == seenVersion) return
        seenVersion = snapshot.version
        snapshot.gainsDb.copyInto(targetGainsDb)
        targetBassDb = snapshot.bassDb
        targetLoudnessDb = snapshot.loudnessDb
        targetPreAmpDb = snapshot.preAmpDb
        targetVirtualizer = snapshot.virtualizerStrength
    }

    /**
     * Ramp smoothed gains toward targets with a ~50 ms time constant.
     * Returns true when everything has settled (snapped to target).
     */
    private fun rampTowardTargets(frames: Int): Boolean {
        val alpha = 1.0 - exp(-frames.toDouble() / (sampleRate * 0.05))
        var maxDelta = 0f
        for (i in 0 until BAND_COUNT) {
            val delta = targetGainsDb[i] - currentGainsDb[i]
            if (abs(delta) > maxDelta) maxDelta = abs(delta)
            currentGainsDb[i] += (delta * alpha).toFloat()
        }
        val bassDelta = targetBassDb - currentBassDb
        if (abs(bassDelta) > maxDelta) maxDelta = abs(bassDelta)
        currentBassDb += (bassDelta * alpha).toFloat()
        val loudDelta = targetLoudnessDb - currentLoudnessDb
        if (abs(loudDelta) > maxDelta) maxDelta = abs(loudDelta)
        currentLoudnessDb += (loudDelta * alpha).toFloat()
        val preDelta = targetPreAmpDb - currentPreAmpDb
        if (abs(preDelta) > maxDelta) maxDelta = abs(preDelta)
        currentPreAmpDb += (preDelta * alpha).toFloat()
        // Virtualizer strength is unitless, ramped separately from
        // the dB values; it needs no coefficient recompute.
        val virtDelta = targetVirtualizer - currentVirtualizer
        currentVirtualizer += (virtDelta * alpha).toFloat()

        // Coefficients only need recomputing while gains actually move.
        if (maxDelta * alpha > 0.001) coefficientsDirty = true
        if (maxDelta < SNAP_DB && abs(virtDelta) < 0.001f) {
            targetGainsDb.copyInto(currentGainsDb)
            currentBassDb = targetBassDb
            currentLoudnessDb = targetLoudnessDb
            currentPreAmpDb = targetPreAmpDb
            currentVirtualizer = targetVirtualizer
            return true
        }
        return false
    }

    private fun isFlat(gainsDb: FloatArray, bassDb: Float, loudnessDb: Float): Boolean {
        if (abs(bassDb) >= SNAP_DB || abs(loudnessDb) >= SNAP_DB) return false
        for (g in gainsDb) if (abs(g) >= SNAP_DB) return false
        return true
    }

    /** Direct Form I biquad cascade for one sample of one channel. */
    private fun runFilters(channel: Int, input: Double): Double {
        var sample = input
        val stateBase = channel * FILTER_COUNT * 4
        for (filter in 0 until FILTER_COUNT) {
            val c = filter * 5
            val s = stateBase + filter * 4
            val y = coefficients[c] * sample +
                coefficients[c + 1] * filterState[s] +
                coefficients[c + 2] * filterState[s + 1] -
                coefficients[c + 3] * filterState[s + 2] -
                coefficients[c + 4] * filterState[s + 3]
            filterState[s + 1] = filterState[s]
            filterState[s] = sample
            filterState[s + 3] = filterState[s + 2]
            // Flush denormals to zero; they can stall some ARM cores.
            filterState[s + 2] = if (abs(y) < 1e-15) 0.0 else y
            sample = y
        }
        return sample
    }

    /** RBJ Audio EQ Cookbook coefficients for the smoothed gains. */
    private fun computeCoefficients() {
        for (band in 0 until BAND_COUNT) {
            peaking(
                index = band,
                freqHz = EqualizerManager.CENTER_FREQS_HZ[band].toDouble(),
                gainDb = currentGainsDb[band].toDouble()
            )
        }
        lowShelf(
            index = BAND_COUNT,
            freqHz = BASS_SHELF_HZ,
            gainDb = currentBassDb.toDouble()
        )
    }

    private fun peaking(index: Int, freqHz: Double, gainDb: Double) {
        val f = freqHz.coerceIn(10.0, sampleRate * 0.45)
        val a = 10.0.pow(gainDb / 40.0)
        val w = 2.0 * PI * f / sampleRate
        val alpha = sin(w) / (2.0 * Q)
        val cosW = cos(w)
        val b0 = 1.0 + alpha * a
        val b1 = -2.0 * cosW
        val b2 = 1.0 - alpha * a
        val a0 = 1.0 + alpha / a
        val a1 = -2.0 * cosW
        val a2 = 1.0 - alpha / a
        store(index, b0, b1, b2, a0, a1, a2)
    }

    private fun lowShelf(index: Int, freqHz: Double, gainDb: Double) {
        val f = freqHz.coerceIn(10.0, sampleRate * 0.45)
        val a = 10.0.pow(gainDb / 40.0)
        val w = 2.0 * PI * f / sampleRate
        val cosW = cos(w)
        // Shelf slope S = 1.
        val alpha = sin(w) / 2.0 * sqrt(a + 1.0 / a)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val b0 = a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)
        val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)
        val b2 = a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)
        val a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
        val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW)
        val a2 = (a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha
        store(index, b0, b1, b2, a0, a1, a2)
    }

    private fun store(
        index: Int,
        b0: Double, b1: Double, b2: Double,
        a0: Double, a1: Double, a2: Double
    ) {
        val c = index * 5
        coefficients[c] = b0 / a0
        coefficients[c + 1] = b1 / a0
        coefficients[c + 2] = b2 / a0
        coefficients[c + 3] = a1 / a0
        coefficients[c + 4] = a2 / a0
    }

    /**
     * Linear up to 0.7, then a tanh knee approaching 0.95. Slope is
     * continuous at the knee, so boosted peaks saturate gently
     * instead of hard-clipping.
     */
    private fun softClip(x: Double): Double {
        val ax = abs(x)
        if (ax <= 0.7) return x
        val shaped = 0.7 + 0.25 * tanh((ax - 0.7) / 0.25)
        return if (x < 0.0) -shaped else shaped
    }

    private companion object {
        const val BAND_COUNT = EqualizerManager.BAND_COUNT
        const val FILTER_COUNT = BAND_COUNT + 1 // + bass shelf
        const val MAX_CHANNELS = 8
        const val Q = 1.4142135623730951 // sqrt(2), ~1 octave
        const val BASS_SHELF_HZ = 100.0
        const val SNAP_DB = 0.01f
    }
}
