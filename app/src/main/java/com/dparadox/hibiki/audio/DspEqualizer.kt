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
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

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
 * Chain per channel (allEQ's DynamicsEngine chain, adapted to
 * the PCM pipeline - see README credits; allEQ itself runs it
 * in Android DynamicsProcessing on the audio session, but
 * session effects were inaudible on the user's phone, so the
 * same curve and limiter run here where they are guaranteed
 * audible):
 *   10 peaking biquads (RBJ cookbook, Q = sqrt(2) ~= one octave)
 *   at 31/62/125/250/500/1k/2k/4k/8k/16k Hz carrying the
 *   effective gains from EqualizerManager (user curve + allEQ
 *   bass shelf with its +15 dB ceiling + vocal preservation)
 *   -> stereo mid/side widening for the virtualizer (side gain
 *      1.0..1.9, mid/center untouched; stereo only)
 *   -> preset preamp (allEQ's input gain) + loudness gain,
 *      with NO extra headroom compensation, exactly like
 *      allEQ's DPE path
 *   -> lookahead brickwall limiter with allEQ's parameters
 *      (threshold -1.5 dBFS, ratio 15:1, attack 1.5 ms,
 *      release 35 ms), stereo-linked.
 *
 * The old chain stacked a separate +12.5 dB bass shelf on top
 * of the bands, compensated only -0.25 * maxBoost, and caught
 * the result with a tanh soft clipper: Bankai X's low end hit
 * the clipper ~+11 dB over full scale, so it saturated
 * constantly and tore vocals and bass. A limiter instead
 * turns the whole signal down cleanly for the peak, which is
 * why the same preset sounds clean in allEQ.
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
    private var targetLoudnessDb = 0f
    private var targetPreAmpDb = 0f
    private var targetVirtualizer = 0f
    private var seenVersion = -1L

    // Smoothed (currently audible) values, ramped toward targets.
    private val currentGainsDb = FloatArray(BAND_COUNT)
    private var currentLoudnessDb = 0f
    private var currentPreAmpDb = 0f
    private var currentVirtualizer = 0f

    // One frame of samples, reused; mid/side widening needs both
    // stereo channels of a frame before either is written out.
    private val frameSamples = DoubleArray(MAX_CHANNELS)

    // Lookahead limiter state: a short delay ring (attack time)
    // so gain reduction is already in place when a peak exits,
    // plus the smoothed stereo-linked limiter gain.
    private val delayRing = DoubleArray(MAX_LOOKAHEAD_FRAMES * MAX_CHANNELS)
    private var delayWrite = 0
    private var lookaheadFrames = 66
    private var limiterGain = 1.0
    private val desiredRing = DoubleArray(MAX_LOOKAHEAD_FRAMES) { 1.0 }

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
        lookaheadFrames = (sampleRate * LIMITER_ATTACK_MS / 1000.0)
            .roundToInt().coerceIn(1, MAX_LOOKAHEAD_FRAMES)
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

        if (settled && isFlat(targetGainsDb, targetLoudnessDb) &&
            abs(targetPreAmpDb) < SNAP_DB && targetVirtualizer < 0.001f
        ) {
            // Bit-exact passthrough: flat EQ must not touch the audio.
            // Clear state once so a later boost starts from silence.
            if (filterState.any { it != 0.0 }) filterState.fill(0.0)
            clearLimiter()
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val filtersActive = !isFlat(currentGainsDb, 0f)
        if (filtersActive && coefficientsDirty) {
            computeCoefficients()
            coefficientsDirty = false
        }

        // allEQ gain staging: preamp is the input gain and there
        // is no makeup/headroom compensation in its DPE path -
        // the limiter below is the only ceiling. Loudness (a
        // Hibiki extra) rides into the same limiter.
        val totalGainDb = currentPreAmpDb + currentLoudnessDb
        val gain = 10.0.pow(totalGainDb / 20.0)
        // Virtualizer side gain: preset strengths (0.1..0.4) give a
        // gentle 1.06..1.30 widening; manual full strength reaches
        // 1.9, which is unmistakably wider. Center (mid) is never
        // touched, so vocals stay put and only the stereo edges
        // move outward.
        val sideGain = 1.0 + 0.9 * currentVirtualizer.toDouble().pow(1.2)
        // Limiter envelope coefficients for this sample rate.
        val attackCoeff = exp(-3.0 / (sampleRate * LIMITER_ATTACK_MS / 1000.0))
        val releaseCoeff = exp(-1.0 / (sampleRate * LIMITER_RELEASE_MS / 1000.0))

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
                applyLimiter(gain, attackCoeff, releaseCoeff)
                for (ch in 0 until channelCount) {
                    output.putFloat(frameSamples[ch].toFloat())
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
                applyLimiter(gain, attackCoeff, releaseCoeff)
                for (ch in 0 until channelCount) {
                    output.putShort(
                        (frameSamples[ch] * 32768.0).roundToInt()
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
        clearLimiter()
    }

    override fun onReset() {
        filterState.fill(0.0)
        clearLimiter()
        coefficientsDirty = true
        seenVersion = -1L
    }

    private fun clearLimiter() {
        delayRing.fill(0.0)
        desiredRing.fill(1.0)
        limiterGain = 1.0
        delayWrite = 0
    }

    /**
     * allEQ's brickwall limiter (DynamicsEngine.buildLimiter:
     * threshold -1.5 dBFS, ratio 15:1, attack 1.5 ms, release
     * 35 ms), stereo-linked with a 1.5 ms lookahead delay so
     * the gain is already reduced when the peak comes out.
     * Scales [frameSamples] by [gain], pushes the frame into
     * the delay ring and writes the delayed, limited frame back
     * into [frameSamples]. A final +/-0.98 ceiling catches any
     * residual overshoot; it should essentially never engage.
     */
    private fun applyLimiter(
        gain: Double,
        attackCoeff: Double,
        releaseCoeff: Double
    ) {
        var peak = 0.0
        for (ch in 0 until channelCount) {
            frameSamples[ch] *= gain
            val a = abs(frameSamples[ch])
            if (a > peak) peak = a
        }
        val ratioGain = if (peak <= LIMITER_THRESHOLD) 1.0 else {
            (LIMITER_THRESHOLD +
                (peak - LIMITER_THRESHOLD) / LIMITER_RATIO) / peak
        }
        val desired = if (peak > 0.0) {
            minOf(ratioGain, CEILING / peak)
        } else 1.0
        desiredRing[delayWrite] = desired
        var windowTarget = 1.0
        for (k in 0..lookaheadFrames) {
            val d = desiredRing[
                (delayWrite - k).mod(MAX_LOOKAHEAD_FRAMES)
            ]
            if (d < windowTarget) windowTarget = d
        }
        val coeff = if (windowTarget < limiterGain) {
            attackCoeff
        } else releaseCoeff
        limiterGain = windowTarget +
            (limiterGain - windowTarget) * coeff

        val base = delayWrite * MAX_CHANNELS
        val readIndex =
            (delayWrite - lookaheadFrames).mod(MAX_LOOKAHEAD_FRAMES)
        val readBase = readIndex * MAX_CHANNELS
        for (ch in 0 until channelCount) {
            val delayed = delayRing[readBase + ch]
            delayRing[base + ch] = frameSamples[ch]
            frameSamples[ch] =
                (delayed * limiterGain).coerceIn(-CEILING, CEILING)
        }
        delayWrite = (delayWrite + 1).mod(MAX_LOOKAHEAD_FRAMES)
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
            currentLoudnessDb = targetLoudnessDb
            currentPreAmpDb = targetPreAmpDb
            currentVirtualizer = targetVirtualizer
            return true
        }
        return false
    }

    private fun isFlat(gainsDb: FloatArray, loudnessDb: Float): Boolean {
        if (abs(loudnessDb) >= SNAP_DB) return false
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

    private companion object {
        const val BAND_COUNT = EqualizerManager.BAND_COUNT
        const val FILTER_COUNT = BAND_COUNT
        const val MAX_CHANNELS = 8
        const val Q = 1.4142135623730951 // sqrt(2), ~1 octave
        const val SNAP_DB = 0.01f
        // allEQ DynamicsEngine limiter parameters, same to same.
        const val LIMITER_THRESHOLD_DB = -1.5
        val LIMITER_THRESHOLD = 10.0.pow(LIMITER_THRESHOLD_DB / 20.0)
        const val LIMITER_RATIO = 15.0
        const val LIMITER_ATTACK_MS = 1.5
        const val LIMITER_RELEASE_MS = 35.0
        const val CEILING = 0.98
        // 1.5 ms at 192 kHz is 288 frames; headroom included.
        const val MAX_LOOKAHEAD_FRAMES = 512
    }
}
