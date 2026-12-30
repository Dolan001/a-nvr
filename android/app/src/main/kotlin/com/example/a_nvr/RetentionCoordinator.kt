package com.example.a_nvr

import android.system.Os
import android.system.OsConstants
import java.io.File
import java.nio.file.Files

/** Reclaims only exact, unpinned READY media under a camera-scoped quota. */
internal object RetentionCoordinator {
    private const val MARGIN_BYTES = 64L * 1024 * 1024

    fun enforce(cameraId: String, filesDir: File, dao: RecorderDao,
        quotaBytes: Long, protectedSegmentId: String?, retentionDays: Int? = null,
        nowUtc: Long = System.currentTimeMillis(), cancelled: () -> Boolean): Boolean {
        val target = quotaBytes - MARGIN_BYTES
        val cutoff = retentionDays?.let { nowUtc - it * 86_400_000L }
        repeat(200) {
            if (cancelled()) return false
            val belowQuota = dao.ownedBytes(cameraId) <= target
            val candidates = if (!belowQuota) dao.oldestReclaimable(cameraId, 50)
                else if (cutoff != null) dao.oldestExpired(cameraId, cutoff, 50)
                else emptyList()
            if (belowQuota && candidates.isEmpty()) return true
            var reclaimed = false
            for (row in candidates) {
                if (cancelled()) return false
                if (row.id == protectedSegmentId) continue
                val file = ownedReadyFile(cameraId, filesDir, row.relativePath) ?: return false
                if (!file.isFile) {
                    if (dao.markMissing(cameraId, row.id) != 1) return false
                    reclaimed = true
                    break
                }
                val claimed = synchronized(MediaLeaseRegistry.LOCK) {
                    if (MediaLeaseRegistry.leased(row.id)) false
                    else dao.markDeleting(cameraId, row.id) == 1
                }
                if (!claimed) continue
                if (!finishDeleting(cameraId, filesDir, dao, row.copy(state = "DELETING")))
                    return false
                reclaimed = true
                break
            }
            if (!reclaimed) return belowQuota
        }
        return dao.ownedBytes(cameraId) <= target
    }

    fun finishDeleting(cameraId: String, filesDir: File, dao: RecorderDao,
        row: RecordingSegmentEntity): Boolean {
        if (row.state != "DELETING" || row.pinned ||
            MediaLeaseRegistry.leased(row.id)) return false
        val file = ownedReadyFile(cameraId, filesDir, row.relativePath) ?: return false
        return try {
            Files.deleteIfExists(file.toPath())
            val fd = Os.open(file.parentFile!!.absolutePath, OsConstants.O_RDONLY, 0)
            try { Os.fsync(fd) } finally { Os.close(fd) }
            dao.markDeleted(cameraId, row.id) == 1
        } catch (_: Exception) { false }
    }

    private fun ownedReadyFile(cameraId: String, filesDir: File,
        relativePath: String): File? {
        if (!OwnedMediaPathPolicy.videoPath(cameraId, relativePath, false)) return null
        val raw = File(filesDir, relativePath)
        if (Files.isSymbolicLink(raw.toPath())) return null
        val root = File(filesDir, "media/v1/$cameraId/video").canonicalFile
        val file = raw.canonicalFile
        return if (file.path.startsWith(root.path + File.separator)) file else null
    }
}
