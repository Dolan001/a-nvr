package com.example.a_nvr

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import java.io.File
import java.io.FileInputStream

/** Decodes only the opening GOP after a segment closes; recording stays packet-copy. */
internal object SegmentFirstFrameValidator {
    private const val MAX_FILE_BYTES = 768L * 1024 * 1024
    private const val MAX_SAMPLES = 120
    private const val MAX_SAMPLE_BYTES = 8L * 1024 * 1024
    private const val DEADLINE_MS = 5_000L

    fun check(file: File): Boolean {
        if (!file.isFile || file.length() !in 1..MAX_FILE_BYTES) return false
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var started = false
        return try {
            FileInputStream(file).use { input ->
                extractor.setDataSource(input.fd)
                val track = (0 until extractor.trackCount).firstOrNull { index ->
                    extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME) == "video/avc"
                } ?: return false
                val format = extractor.getTrackFormat(track)
                if (format.getInteger(MediaFormat.KEY_WIDTH) <= 0 ||
                    format.getInteger(MediaFormat.KEY_HEIGHT) <= 0) return false
                extractor.selectTrack(track)
                if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC == 0) return false
                val codec = MediaCodec.createDecoderByType("video/avc")
                decoder = codec
                codec.configure(format, null, null, 0)
                codec.start()
                started = true
                val deadline = SystemClock.elapsedRealtime() + DEADLINE_MS
                val info = MediaCodec.BufferInfo()
                var samples = 0
                var bytes = 0L
                while (SystemClock.elapsedRealtime() < deadline && samples < MAX_SAMPLES) {
                    val inputIndex = codec.dequeueInputBuffer(20_000)
                    if (inputIndex >= 0) {
                        val buffer = codec.getInputBuffer(inputIndex) ?: return false
                        buffer.clear()
                        val sampleSize = extractor.sampleSize
                        if (sampleSize <= 0 || sampleSize > buffer.remaining() ||
                            bytes + sampleSize > MAX_SAMPLE_BYTES) return false
                        val sampleTime = extractor.sampleTime
                        if (sampleTime < 0) return false
                        val copied = extractor.readSampleData(buffer, 0)
                        if (copied != sampleSize.toInt()) return false
                        codec.queueInputBuffer(inputIndex, 0, copied, sampleTime, 0)
                        bytes += copied
                        samples++
                        extractor.advance()
                    }
                    val outputIndex = codec.dequeueOutputBuffer(info, 20_000)
                    if (outputIndex >= 0) {
                        val decoded = info.size > 0
                        codec.releaseOutputBuffer(outputIndex, false)
                        if (decoded) return true
                    }
                }
                false
            }
        } catch (_: Exception) {
            false
        } finally {
            if (started) try { decoder?.stop() } catch (_: Exception) { }
            try { decoder?.release() } catch (_: Exception) { }
            extractor.release()
        }
    }
}
