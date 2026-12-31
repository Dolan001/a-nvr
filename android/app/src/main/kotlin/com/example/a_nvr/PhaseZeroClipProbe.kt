package com.example.a_nvr

import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteBuffer

/** Phase 0 metadata inspection only. Never changes or publishes the .part file. */
internal object PhaseZeroClipProbe {
    fun check(file: File): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            val videoTrack = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME) == "video/avc"
            } ?: return false
            val format = extractor.getTrackFormat(videoTrack)
            if (format.getInteger(MediaFormat.KEY_WIDTH) <= 0 ||
                format.getInteger(MediaFormat.KEY_HEIGHT) <= 0) return false
            extractor.selectTrack(videoTrack)
            val sample = ByteBuffer.allocate(2 * 1024 * 1024)
            val firstSize = extractor.readSampleData(sample, 0)
            val firstTime = extractor.sampleTime
            if (firstSize <= 0 || firstTime < 0 || !extractor.advance()) return false
            sample.clear()
            val secondSize = extractor.readSampleData(sample, 0)
            secondSize > 0 && extractor.sampleTime >= firstTime
        } catch (_: Exception) {
            false
        } finally {
            extractor.release()
        }
    }
}
