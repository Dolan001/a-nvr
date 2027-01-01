package com.example.a_nvr

import java.io.File

/** Bounded, repeatable cleanup of known unpinned media owned by an archived camera. */
internal object ArchivedMediaCleanup {
    private const val MAX_PER_KIND = 20
    data class Result(val deletedVideo: Int, val deletedImages: Int,
        val remainingVideo: Int, val remainingImages: Int, val eligibleCleared: Boolean)

    fun run(database: ANvrDatabase, filesDir: File, cameraId: String): Result? {
        val camera = database.cameras().find(cameraId) ?: return null
        if (camera.archivedUtc == null || camera.enabled) return null
        if (ContinuousRecordingService.activeCameraId.get() != null ||
            ContinuousRecordingService.activeSnapshotId.get() != null ||
            SnapshotCaptureService.activeImageId.get() != null ||
            PhaseZeroStatePolicy.isTransient(PhaseZeroRecordingService.reconciledState()))
            return null
        val videos = database.recorder()
        val images = database.snapshots()
        if (!SnapshotRecovery.repairReadyPaths(cameraId, filesDir, images)) return null
        var deletedVideo = 0
        var deletedImages = 0
        for (row in videos.deleting(cameraId, MAX_PER_KIND)) {
            if (!RetentionCoordinator.finishDeleting(cameraId, filesDir, videos, row))
                return result(videos, images, cameraId, deletedVideo, deletedImages)
            deletedVideo++
        }
        for (row in images.deleting(cameraId, MAX_PER_KIND)) {
            if (!SnapshotRecovery.finishDeleting(cameraId, filesDir, images, row))
                return result(videos, images, cameraId, deletedVideo, deletedImages)
            deletedImages++
        }
        if (deletedVideo < MAX_PER_KIND) {
            for (row in videos.oldestReclaimable(cameraId,
                    MAX_PER_KIND - deletedVideo)) {
                val claimed = synchronized(MediaLeaseRegistry.LOCK) {
                    !MediaLeaseRegistry.leased(row.id) &&
                        videos.markDeleting(cameraId, row.id) == 1
                }
                if (!claimed) continue
                if (!RetentionCoordinator.finishDeleting(cameraId, filesDir, videos,
                        row.copy(state = "DELETING")))
                    return result(videos, images, cameraId, deletedVideo, deletedImages)
                deletedVideo++
            }
        }
        if (deletedImages < MAX_PER_KIND) {
            for (row in images.oldestReclaimable(cameraId,
                    MAX_PER_KIND - deletedImages)) {
                val claimed = synchronized(MediaLeaseRegistry.LOCK) {
                    !MediaLeaseRegistry.leased(row.id) &&
                        images.markDeleting(cameraId, row.id) == 1
                }
                if (!claimed) continue
                if (!SnapshotRecovery.finishDeleting(cameraId, filesDir, images,
                        row.copy(state = "DELETING")))
                    return result(videos, images, cameraId, deletedVideo, deletedImages)
                deletedImages++
            }
        }
        return result(videos, images, cameraId, deletedVideo, deletedImages)
    }

    private fun result(videos: RecorderDao, images: SnapshotDao, cameraId: String,
        deletedVideo: Int, deletedImages: Int): Result {
        val remainingVideo = videos.remainingRecordCount(cameraId)
        val remainingImages = images.remainingRecordCount(cameraId)
        return Result(deletedVideo, deletedImages, remainingVideo, remainingImages,
            remainingVideo == 0 && remainingImages == 0)
    }
}
