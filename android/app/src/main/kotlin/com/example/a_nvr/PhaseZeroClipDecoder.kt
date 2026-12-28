package com.example.a_nvr

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import java.io.File
import java.io.FileInputStream

/** One-shot, bounded device decoder check. Ordinary recording never uses this. */
internal object PhaseZeroClipDecoder {
    private const val MAX_FILE_BYTES = 64L * 1024 * 1024
    private const val MAX_SAMPLES = 5_000
    private const val MAX_CHECK_MS = 20_000L
    private const val MIN_SPAN_US = 25_000_000L

    fun check(file: File): String {
        if (!file.isFile || file.length() !in 1..MAX_FILE_BYTES) return "DECODE_FAILED"
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var started = false
        return try {
            FileInputStream(file).use { input ->
                extractor.setDataSource(input.fd)
                val track = (0 until extractor.trackCount).firstOrNull { index ->
                    extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME) == "video/avc"
                } ?: return "DECODE_FAILED"
                val format = extractor.getTrackFormat(track)
                extractor.selectTrack(track)
                val decoder = MediaCodec.createDecoderByType("video/avc")
                codec = decoder
                decoder.configure(format, null, null, 0)
                decoder.start()
                started = true

                val deadline = SystemClock.elapsedRealtime() + MAX_CHECK_MS
                val info = MediaCodec.BufferInfo()
                var inputEnded = false
                var outputEnded = false
                var samples = 0
                var decodedFrames = 0
                var firstTime = -1L
                var lastTime = -1L
                while (!outputEnded && SystemClock.elapsedRealtime() < deadline) {
                    if (!inputEnded) {
                        val index = decoder.dequeueInputBuffer(20_000)
                        if (index >= 0) {
                            val buffer = decoder.getInputBuffer(index) ?: return "DECODE_FAILED"
                            buffer.clear()
                            val sampleSize = extractor.sampleSize
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(index, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputEnded = true
                            } else {
                                if (sampleSize > buffer.remaining() || samples >= MAX_SAMPLES)
                                    return "DECODE_FAILED"
                                val time = extractor.sampleTime
                                val size = extractor.readSampleData(buffer, 0)
                                if (time < 0 || size <= 0) return "DECODE_FAILED"
                                decoder.queueInputBuffer(index, 0, size, time, 0)
                                if (firstTime < 0) firstTime = time
                                lastTime = time
                                samples++
                                extractor.advance()
                            }
                        }
                    }
                    val outputIndex = decoder.dequeueOutputBuffer(info, 20_000)
                    if (outputIndex >= 0) {
                        if (info.size > 0) decodedFrames++
                        outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        decoder.releaseOutputBuffer(outputIndex, false)
                    }
                }
                when {
                    !outputEnded || decodedFrames < 2 -> "DECODE_FAILED"
                    lastTime - firstTime < MIN_SPAN_US -> "DECODE_SHORT"
                    else -> "DECODE_OK"
                }
            }
        } catch (_: Exception) {
            "DECODE_FAILED"
        } finally {
            if (started) try { codec?.stop() } catch (_: Exception) { }
            try { codec?.release() } catch (_: Exception) { }
            extractor.release()
        }
    }
}
