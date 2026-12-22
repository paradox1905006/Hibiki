package com.dparadox.hibiki.player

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
class FftAudioProcessor : BaseAudioProcessor() {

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
        val now = System.currentTimeMillis()
        if (now - lastPublishMs < 45) return // ~22 fps, slow and smooth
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
        // Log-spaced frequency bands from ~40 Hz to ~12 kHz.
        val minFreq = 40.0
        val maxFreq = min(12000.0, sampleRate / 2.0)
        for (bar in 0 until bars) {
            val f0 = minFreq * Math.pow(maxFreq / minFreq, bar.toDouble() / bars)
            val f1 = minFreq * Math.pow(maxFreq / minFreq, (bar + 1).toDouble() / bars)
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
            val magnitude = sqrt(max(0.0, power)) / frames
            // Soft log scaling so quiet parts still move a little.
            val level = (ln(1.0 + magnitude * 220.0) / ln(221.0)).toFloat()
            result[bar] = level.coerceIn(0f, 1f)
        }

        // Slow attack/release smoothing: calm wave, not jittery.
        // User speed setting scales both rates (bounce speed).
        val speed = VisualizerSettingsStore.settings.value.speed
        val attack = (0.55f * speed).coerceIn(0.05f, 0.95f)
        val release = (0.18f * speed).coerceIn(0.02f, 0.8f)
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
