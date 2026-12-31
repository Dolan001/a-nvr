package com.example.a_nvr

import java.io.File
import java.io.FileInputStream
import java.io.OutputStream

/** Bounded streaming copy of one immutable, metadata-verified private segment. */
internal object RecordingExportCopier {
    fun copy(source: File, destination: OutputStream, expectedBytes: Long,
        cancelled: () -> Boolean): Boolean {
        if (expectedBytes <= 0 || !source.isFile || source.length() != expectedBytes)
            return false
        var copied = 0L
        FileInputStream(source).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                if (cancelled()) return false
                val count = input.read(buffer)
                if (count < 0) break
                copied += count
                if (copied > expectedBytes) return false
                destination.write(buffer, 0, count)
            }
        }
        destination.flush()
        return !cancelled() && copied == expectedBytes
    }
}
