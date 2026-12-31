package com.example.a_nvr

import android.system.Os
import android.system.OsConstants
import java.io.File
import java.nio.file.Files

/** Reclaims only exact, unpinned READY media under a camera-scoped quota. */
internal object RetentionCoordinator {
    private const val MARGIN_BYTES = 64L * 1024 * 1024
    private data class Candidate(val utc: Long,
        val video: RecordingSegmentEntity? = null,
        val image: SnapshotEntity? = null)

    fun enforce(cameraId: String, filesDir: File, dao: RecorderDao,
        quotaBytes: Long, protectedSegmentId: String?, retentionDays: Int? = null,
        nowUtc: Long = System.currentTimeMillis(), snapshotDao: SnapshotDao? = null,
        cancelled: () -> Boolean): Boolean {
        val target = quotaBytes - MARGIN_BYTES
        val cutoff = retentionDays?.let { nowUtc - it * 86_400_000L }
        repeat(200) {
            if (cancelled()) return false
            val belowQuota = dao.ownedBytes(cameraId) +
                (snapshotDao?.ownedBytes(cameraId) ?: 0) <= target
            val videos = if (!belowQuota) dao.oldestReclaimable(cameraId, 50)
                else if (cutoff != null) dao.oldestExpired(cameraId, cutoff, 50)
                else emptyList()
            val images = if (!belowQuota) snapshotDao?.oldestReclaimable(cameraId, 50)
                else if (cutoff != null) snapshotDao?.oldestExpired(cameraId, cutoff, 50)
                else null
            val candidates = (videos.map { Candidate(it.startUtc, video = it) } +
                (images ?: emptyList()).map { Candidate(it.capturedUtc, image = it) })
                .sortedBy { it.utc }
            if (belowQuota && candidates.isEmpty()) return true
            var reclaimed = false
            for (candidate in candidates) {
                if (cancelled()) return false
                val video = candidate.video
                val image = candidate.image
                if (video != null) {
                    if (video.id == protectedSegmentId) continue
                    val file = ownedReadyFile(cameraId, filesDir,
                        video.relativePath) ?: return false
                    if (!file.isFile) {
                        if (dao.markMissing(cameraId, video.id) != 1) return false
                        reclaimed = true
                        break
                    }
                    val claimed = synchronized(MediaLeaseRegistry.LOCK) {
                        if (MediaLeaseRegistry.leased(video.id)) false
                        else dao.markDeleting(cameraId, video.id) == 1
                    }
                    if (!claimed) continue
                    if (!finishDeleting(cameraId, filesDir, dao,
                            video.copy(state = "DELETING"))) return false
                } else if (image != null && snapshotDao != null) {
                    val file = SnapshotRecovery.owned(cameraId, filesDir,
                        image.relativePath, false) ?: return false
                    if (!file.isFile) {
                        if (snapshotDao.markMissing(cameraId, image.id) != 1) return false
                        reclaimed = true
                        break
                    }
                    val claimed = synchronized(MediaLeaseRegistry.LOCK) {
                        if (MediaLeaseRegistry.leased(image.id)) false
                        else snapshotDao.markDeleting(cameraId, image.id) == 1
                    }
                    if (!claimed) continue
                    if (!SnapshotRecovery.finishDeleting(cameraId, filesDir,
                            snapshotDao, image.copy(state = "DELETING"))) return false
                } else continue
                reclaimed = true
                break
            }
            if (!reclaimed) return belowQuota
        }
        return dao.ownedBytes(cameraId) +
            (snapshotDao?.ownedBytes(cameraId) ?: 0) <= target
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
