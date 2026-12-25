package com.dparadox.hibiki.player

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Decode a song to PCM16 and write it frame-reversed as a WAV in
 * cache. No FFmpeg / extra library, so APK size does not grow;
 * only a temporary cache file (deleted on next reverse / restore).
 * Raw PCM is streamed to disk and reversed in blocks, so long
 * songs do not need the whole track in RAM.
 */
object ReverseAudio {
    fun makeReversedWav(context: Context, uri: Uri, key: String): File {
        val dir = File(context.cacheDir, "reverse").apply { mkdirs() }
        dir.listFiles()?.forEach { if (it.name.startsWith("hibiki_reverse_")) it.delete() }
        val raw = File(dir, "hibiki_reverse_raw.pcm")
        val out = File(dir, "hibiki_reverse_$key.wav")
        var sampleRate = 44100
        var channels = 2
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    track = i; format = f; break
                }
            }
            require(track >= 0 && format != null) { "No audio track" }
            extractor.selectTrack(track)
            sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            FileOutputStream(raw).use { rawOut ->
                while (!outputDone) {
                    if (!inputDone) {
                        val inIndex = codec.dequeueInputBuffer(10_000)
                        if (inIndex >= 0) {
                            val buf = codec.getInputBuffer(inIndex)!!
                            val size = extractor.readSampleData(buf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIndex, 0, size,
                                    extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                    if (outIndex >= 0) {
                        if (info.size > 0) {
                            val buf = codec.getOutputBuffer(outIndex)!!
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            val encoding = try {
                                codec.outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            } catch (e: Exception) { AudioFormat.ENCODING_PCM_16BIT }
                            writeAsPcm16(buf, encoding, rawOut)
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                        }
                    } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = codec.outputFormat
                        if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                                .coerceIn(1, 2)
                        }
                    }
                }
            }
        } finally {
            try { codec?.stop() } catch (e: Exception) { }
            try { codec?.release() } catch (e: Exception) { }
            extractor.release()
        }
        val frameSize = channels * 2
        val totalBytes = raw.length() - (raw.length() % frameSize)
        require(totalBytes > 0) { "Decoded audio was empty" }
        FileOutputStream(out).use { wav ->
            wav.write(wavHeader(totalBytes, sampleRate, channels))
            RandomAccessFile(raw, "r").use { raf ->
                val blockFrames = 8192
                var remainingFrames = totalBytes / frameSize
                val block = ByteArray(blockFrames * frameSize)
                while (remainingFrames > 0) {
                    val frames = minOf(blockFrames.toLong(), remainingFrames).toInt()
                    val startFrame = remainingFrames - frames
                    raf.seek(startFrame * frameSize)
                    raf.readFully(block, 0, frames * frameSize)
                    // Reverse frame order, keep channel order in frame.
                    for (i in frames - 1 downTo 0) {
                        wav.write(block, i * frameSize, frameSize)
                    }
                    remainingFrames -= frames
                }
            }
        }
        raw.delete()
        return out
    }

    private fun writeAsPcm16(buf: ByteBuffer, encoding: Int, out: FileOutputStream) {
        when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val fb = buf.order(ByteOrder.nativeOrder()).asFloatBuffer()
                val bytes = ByteArray(fb.remaining() * 2)
                var o = 0
                while (fb.hasRemaining()) {
                    val v = (fb.get().coerceIn(-1f, 1f) * 32767f).toInt()
                    bytes[o++] = (v and 0xff).toByte()
                    bytes[o++] = ((v shr 8) and 0xff).toByte()
                }
                out.write(bytes)
            }
            AudioFormat.ENCODING_PCM_8BIT -> {
                val bytes = ByteArray(buf.remaining() * 2)
                var o = 0
                while (buf.hasRemaining()) {
                    val v = ((buf.get().toInt() and 0xff) - 128) shl 8
                    bytes[o++] = (v and 0xff).toByte()
                    bytes[o++] = ((v shr 8) and 0xff).toByte()
                }
                out.write(bytes)
            }
            else -> {
                val bytes = ByteArray(buf.remaining())
                buf.get(bytes)
                out.write(bytes)
            }
        }
    }

    private fun wavHeader(dataSize: Long, sampleRate: Int, channels: Int): ByteArray {
        val byteRate = sampleRate * channels * 2
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()); h.putInt((36 + dataSize).toInt())
        h.put("WAVE".toByteArray()); h.put("fmt ".toByteArray())
        h.putInt(16); h.putShort(1); h.putShort(channels.toShort())
        h.putInt(sampleRate); h.putInt(byteRate)
        h.putShort((channels * 2).toShort()); h.putShort(16)
        h.put("data".toByteArray()); h.putInt(dataSize.toInt())
        return h.array()
    }
}
