package com.dparadox.hibiki.player

import android.content.Context
import android.media.AudioManager
import androidx.media3.common.C
import com.dparadox.hibiki.data.VisualizerSettingsStore
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Shared visualizer levels (0f..1f per bar). Fed by [FftAudioProcessor]
 * tapping the player's own PCM stream, so no RECORD_AUDIO permission
 * is needed.
 */
object VisualizerBus {
    const val BAR_COUNT = 36
    private val _levels = MutableStateFlow(FloatArray(BAR_COUNT))
    val levels: StateFlow<FloatArray> = _levels

    /**
     * Visible surfaces currently consuming levels (in-app wave
     * while its activity is started, lock-screen wave, floating
     * overlay while attached). The FFT tap only analyses while at
     * least one surface is visible; music playing with the screen
     * off / app backgrounded / no overlay must not burn CPU on a
     * wave nobody can see. The Settings preview is synthetic and
     * never registers.
     */
    private val surfaceCount =
        java.util.concurrent.atomic.AtomicInteger(0)

    fun acquireSurface() {
        surfaceCount.incrementAndGet()
    }

    fun releaseSurface() {
        surfaceCount.updateAndGet { (it - 1).coerceAtLeast(0) }
    }

    fun hasSurface(): Boolean = surfaceCount.get() > 0

    fun publish(values: FloatArray) {
        _levels.value = values
    }

    fun clear() {
        _levels.value = FloatArray(BAR_COUNT)
    }
}

/**
 * Pass-through audio processor that analyses PCM samples (16-bit or
 * float, matching whatever the DSP EQ processor ahead of it outputs)
 * with a small DFT and publishes smoothed bar levels to
 * [VisualizerBus]. Audio is forwarded unchanged.
 */
@UnstableApi
class FftAudioProcessor(context: Context) : BaseAudioProcessor() {

    // PCM is tapped before AudioTrack/system volume is applied, so
    // bar height must be scaled by the actual output volume or the
    // wave looks identical at whisper and full volume. STREAM_MUSIC
    // also reflects Bluetooth absolute volume on most devices.
    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE)
            as? AudioManager
    private var volumeScale = 1f
    private var lastVolumeCheckMs = 0L

    private fun currentVolumeScale(now: Long): Float {
        if (now - lastVolumeCheckMs >= 250L) {
            lastVolumeCheckMs = now
            val am = audioManager
            if (am != null) {
                val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val vol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                val frac = if (maxVol > 0) vol.toFloat() / maxVol else 1f
                // Keep a healthy floor so bars stay clearly
                // visible at low/mid volume instead of shrinking
                // to a barely-seen ripple; mute still gives 0.
                volumeScale = if (vol <= 0) 0f else 0.45f + 0.55f * frac.coerceIn(0f, 1f)
            }
        }
        return volumeScale
    }

    private var sampleRate = 44100
    private var channelCount = 2
    private var encoding = C.ENCODING_PCM_16BIT
    private var lastPublishMs = 0L
    private val smoothed = FloatArray(VisualizerBus.BAR_COUNT)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        sampleRate = inputAudioFormat.sampleRate
        channelCount = max(1, inputAudioFormat.channelCount)
        encoding = inputAudioFormat.encoding
        return if (encoding == C.ENCODING_PCM_16BIT ||
            encoding == C.ENCODING_PCM_FLOAT
        ) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        // Analyse a copy so playback bytes stay untouched.
        val copy = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        analyse(copy)
        val output = replaceOutputBuffer(remaining)
        output.put(inputBuffer)
        output.flip()
    }

    override fun onQueueEndOfStream() {
        VisualizerBus.clear()
    }

    override fun onFlush() {
        smoothed.fill(0f)
        VisualizerBus.clear()
    }

    override fun onReset() {
        smoothed.fill(0f)
        VisualizerBus.clear()
    }

    private fun analyse(buffer: ByteBuffer) {
        // Master off, or no visible surface (screen off, app
        // backgrounded, no floating overlay, no lock wave): skip
        // the DFT entirely instead of burning CPU on the playback
        // thread for a wave nobody can see.
        if (!com.dparadox.hibiki.data.VisualizerSettingsStore
                .settings.value.enabled ||
            !VisualizerBus.hasSurface()
        ) {
            if (smoothed.any { it != 0f }) {
                smoothed.fill(0f)
                VisualizerBus.clear()
            }
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastPublishMs < 33) return // ~30 fps, beat jumps stay snappy
        lastPublishMs = now

        val frameSize = 1024
        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val bytesPerFrame = channelCount * bytesPerSample
        val availableFrames = buffer.remaining() / bytesPerFrame
        if (availableFrames < 128) return
        val frames = min(frameSize, availableFrames)
        val startFrame = max(0, availableFrames - frames)
        buffer.position(buffer.position() + startFrame * bytesPerFrame)

        val samples = FloatArray(frames)
        for (i in 0 until frames) {
            var sum = 0f
            for (ch in 0 until channelCount) {
                if (buffer.remaining() >= bytesPerSample) {
                    sum += if (encoding == C.ENCODING_PCM_FLOAT) {
                        buffer.float
                    } else {
                        buffer.short.toFloat() / 32768f
                    }
                }
            }
            // Hann window to reduce spectral leakage.
            val window = 0.5f - 0.5f * cos(2.0 * PI * i / max(1, frames - 1)).toFloat()
            samples[i] = (sum / channelCount) * window
        }

        val bars = VisualizerBus.BAR_COUNT
        val result = FloatArray(bars)
        // Symmetric frequency mapping: bass in the centre, moving
        // outward through mids/vocals to treble at both corners,
        // mirrored left/right. The old left=bass -> right=treble
        // layout meant only the left side ever jumped, because
        // music energy lives in the bass. Now a bass hit kicks the
        // centre, vocals move the middle ring, and pitch/treble
        // sparkles at both edges - both sides always move.
        val half = bars / 2
        val minFreq = 40.0
        val maxFreq = min(12000.0, sampleRate / 2.0)
        val bandLevels = FloatArray(half)
        for (band in 0 until half) {
            // band 0 = bass centre, band half-1 = treble corners.
            val f0 = minFreq * Math.pow(maxFreq / minFreq, band.toDouble() / half)
            val f1 = minFreq * Math.pow(maxFreq / minFreq, (band + 1).toDouble() / half)
            val freq = sqrt(f0 * f1)
            // Goertzel recurrence: same magnitude as a DFT bin, but no
            // per-sample trig, so the audio thread stays light.
            val omega = 2.0 * PI * freq / sampleRate
            val coeff = 2.0 * cos(omega)
            var s1 = 0.0
            var s2 = 0.0
            for (sample in samples) {
                val s0 = sample + coeff * s1 - s2
                s2 = s1
                s1 = s0
            }
            val power = s1 * s1 + s2 * s2 - coeff * s1 * s2
            var magnitude = sqrt(max(0.0, power)) / frames
            // Spectral tilt compensation: raw treble magnitude is
            // far below bass in real music, so without this boost
            // the corners would barely move. Weight grows with
            // frequency, capped so hiss does not pin the corners.
            val tilt = min(6.0, Math.pow(freq / 120.0, 0.45))
            magnitude *= tilt
            // Strong log scaling + gamma lift: typical music
            // magnitudes (~0.03-0.15 after tilt) must land in the
            // upper half of the bar height so beats visibly jump
            // instead of a small ripple near the bottom. The old
            // 220x curve put normal beats around 0.3 of full
            // height before volume scaling shrank them further.
            val logged = ln(1.0 + magnitude * 900.0) / ln(901.0)
            val level = Math.pow(logged.coerceIn(0.0, 1.0), 0.62).toFloat()
            bandLevels[band] = level.coerceIn(0f, 1f)
        }
        // Mirror the half-spectrum around the centre. Slight
        // neighbour blending keeps it a smooth wave, not steps.
        val volScale = currentVolumeScale(now)
        if (volScale == 0f) {
            smoothed.fill(0f)
            VisualizerBus.clear()
            return
        }
        for (i in 0 until bars) {
            val distFromCentre = kotlin.math.abs(i - (bars - 1) / 2.0)
            // dist 0.5 (centre pair) -> bass, max dist -> treble.
            // Map centre pair near bass and corners to treble with
            // fractional positions so neighbour blending is real
            // (previously always exact integers, blend was dead).
            val bandPos =
                distFromCentre / (half - 0.5) * (half - 1)
            val lo = bandPos.toInt().coerceIn(0, half - 1)
            val hi = min(half - 1, lo + 1)
            val frac = (bandPos - lo).toFloat().coerceIn(0f, 1f)
            val blended = bandLevels[lo] * (1f - frac) + bandLevels[hi] * frac
            result[i] = (blended * volScale).coerceIn(0f, 1f)
        }

        // Slow attack/release smoothing: calm wave, not jittery.
        // User speed setting scales both rates (bounce speed).
        val speed = VisualizerSettingsStore.settings.value.speed
        val attack = (0.92f * speed).coerceIn(0.05f, 0.99f)
        val release = (0.24f * speed).coerceIn(0.02f, 0.85f)
        for (i in result.indices) {
            val target = result[i]
            smoothed[i] = if (target > smoothed[i]) {
                smoothed[i] + (target - smoothed[i]) * attack
            } else {
                smoothed[i] + (target - smoothed[i]) * release
            }
        }
        VisualizerBus.publish(smoothed.copyOf())
    }
}
