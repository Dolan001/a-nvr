package com.example.a_nvr

import java.io.File
import java.util.UUID

/** Durable owner-confirmed cleanup; each activation is bounded and resumable. */
internal object ArchivedMediaOperation {
    private val lock = Any()
    private const val MAX_BATCHES = 10

    fun begin(database: ANvrDatabase, cameraId: String): String? = synchronized(lock) {
        val camera = database.cameras().find(cameraId) ?: return null
        if (camera.archivedUtc == null || camera.enabled) return null
        val dao = database.mediaCleanup()
        val existing = dao.open(cameraId)
        if (existing != null) return existing.id
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val baselineVideo = database.recorder().deletedCount(cameraId)
        val baselineImages = database.snapshots().deletedCount(cameraId)
        dao.insert(MediaCleanupOperationEntity(id, cameraId, "PENDING", now, now,
            baselineVideo, baselineImages, 0, 0, 0, 0, 0, 0, false, null))
        id
    }

    fun run(database: ANvrDatabase, filesDir: File, cameraId: String,
        operationId: String): MediaCleanupOperationEntity? = synchronized(lock) {
        val dao = database.mediaCleanup()
        var row = dao.find(cameraId, operationId) ?: return null
        if (row.state == "COMPLETED") return row
        for (batch in 0 until MAX_BATCHES) {
            if (dao.update(cameraId, operationId, "RUNNING", System.currentTimeMillis(),
                    row.deletedVideo, row.deletedImages, row.remainingVideo,
                    row.remainingImages, row.remainingFiles, row.unknownFiles,
                    row.inventoryTruncated, null) != 1) return null
            val outcome = ArchivedMediaCleanup.run(database, filesDir, cameraId)
            val inventory = ArchivedMediaInventory.scan(filesDir, cameraId,
                database.recorder(), database.snapshots())
            val video = (database.recorder().deletedCount(cameraId) -
                row.baselineDeletedVideo).coerceAtLeast(0)
            val images = (database.snapshots().deletedCount(cameraId) -
                row.baselineDeletedImages).coerceAtLeast(0)
            val remainingVideo = outcome?.remainingVideo ?: row.remainingVideo
            val remainingImages = outcome?.remainingImages ?: row.remainingImages
            val progress = outcome != null &&
                (outcome.deletedVideo > 0 || outcome.deletedImages > 0)
            val complete = outcome != null && remainingVideo == 0 &&
                remainingImages == 0 && inventory.files == 0 && !inventory.truncated
            val state = when {
                complete -> "COMPLETED"
                outcome == null || !progress -> "BLOCKED"
                batch == MAX_BATCHES - 1 -> "PAUSED"
                else -> "RUNNING"
            }
            val code = when {
                outcome == null -> "CLEANUP_UNAVAILABLE"
                inventory.truncated -> "INVENTORY_LIMIT"
                state == "BLOCKED" -> "PROTECTED_OR_UNKNOWN_MEDIA"
                else -> null
            }
            if (dao.update(cameraId, operationId, state, System.currentTimeMillis(),
                    video, images, remainingVideo, remainingImages,
                    inventory.files, inventory.unknown, inventory.truncated, code) != 1)
                return null
            row = dao.find(cameraId, operationId) ?: return null
            if (state != "RUNNING") return row
        }
        row
    }

    fun resumeInterrupted(database: ANvrDatabase, filesDir: File) {
        for (row in database.mediaCleanup().interrupted(10)) {
            try { run(database, filesDir, row.cameraId, row.id) }
            catch (_: Exception) { recordFailure(database, row.cameraId, row.id) }
        }
    }

    fun recordFailure(database: ANvrDatabase, cameraId: String, operationId: String) {
        val dao = database.mediaCleanup()
        val row = dao.find(cameraId, operationId) ?: return
        dao.update(cameraId, operationId, "BLOCKED", System.currentTimeMillis(),
            row.deletedVideo, row.deletedImages, row.remainingVideo,
            row.remainingImages, row.remainingFiles, row.unknownFiles,
            row.inventoryTruncated, "CLEANUP_FAILED")
    }
}
