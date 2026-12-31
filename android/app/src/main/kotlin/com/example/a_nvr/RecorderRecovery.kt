package com.example.a_nvr

import android.system.Os
import android.system.OsConstants
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Bounded, conservative reconciliation before an explicitly restarted camera. */
internal object RecorderRecovery {
    fun reconcile(cameraId: String, filesDir: File, dao: RecorderDao): Boolean {
        repeat(20) {
            val rows = dao.unsettledSegments(cameraId, 100)
            if (rows.isEmpty()) return true
            for (row in rows) {
                if (row.state == "DELETING") {
                    if (!RetentionCoordinator.finishDeleting(cameraId, filesDir, dao, row))
                        return false
                    continue
                }
                val part = ownedPart(cameraId, filesDir, row.relativePath)
                if (part == null) {
                    if (dao.quarantine(cameraId, row.id, row.byteSize, "PATH_INVALID") != 1)
                        return false
                    continue
                }
                if (row.state == "WRITING") {
                    val bytes = if (part.isFile) part.length() else row.byteSize
                    if (dao.quarantine(cameraId, row.id, bytes, "INTERRUPTED_PART") != 1)
                        return false
                    continue
                }
                if (row.state != "FINALIZING") return false
                val final = File(part.path.removeSuffix(".part"))
                if (part.exists() && final.exists()) {
                    if (dao.quarantine(cameraId, row.id, row.byteSize, "DUPLICATE_PATHS") != 1)
                        return false
                    continue
                }
                val candidate = if (final.isFile) final else part
                if (row.durationMs == null || row.durationMs < 25_000 ||
                    row.endUtc == null || row.endUtc < row.startUtc ||
                    !candidate.isFile || candidate.length() != row.byteSize ||
                    !SegmentFirstFrameValidator.check(candidate)) {
                    if (dao.quarantine(cameraId, row.id,
                            if (candidate.isFile) candidate.length() else row.byteSize,
                            "RECOVERY_VALIDATION_FAILED") != 1) return false
                    continue
                }
                try {
                    if (candidate == part)
                        Files.move(part.toPath(), final.toPath(), StandardCopyOption.ATOMIC_MOVE)
                    val fd = Os.open(final.parentFile!!.absolutePath, OsConstants.O_RDONLY, 0)
                    try { Os.fsync(fd) } finally { Os.close(fd) }
                    if (dao.markRecovered(cameraId, row.id, final.relativeTo(filesDir).path) != 1)
                        return false
                } catch (_: Exception) {
                    if (dao.quarantine(cameraId, row.id, row.byteSize,
                            "RECOVERY_FINALIZE_FAILED") != 1) return false
                }
            }
        }
        return dao.unsettledSegments(cameraId, 1).isEmpty()
    }

    private fun ownedPart(cameraId: String, filesDir: File, relativePath: String): File? {
        if (!OwnedMediaPathPolicy.videoPath(cameraId, relativePath, true)) return null
        val root = File(filesDir, "media/v1/$cameraId/video").canonicalFile
        val file = File(filesDir, relativePath).canonicalFile
        return if (file.path.startsWith(root.path + File.separator)) file else null
    }
}
