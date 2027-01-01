package com.example.a_nvr

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
internal interface SnapshotDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insert(row: SnapshotEntity)

    @Query("SELECT * FROM snapshot WHERE cameraId = :cameraId AND id = :id LIMIT 1")
    fun find(cameraId: String, id: String): SnapshotEntity?

    @Query("SELECT COUNT(*) FROM snapshot WHERE cameraId = :cameraId " +
        "AND relativePath = :path")
    fun pathCount(cameraId: String, path: String): Int

    @Query("SELECT * FROM snapshot WHERE cameraId = :cameraId " +
        "AND state IN ('READY', 'RECOVERED') " +
        "AND (:beforeUtc IS NULL OR capturedUtc < :beforeUtc OR " +
        "(capturedUtc = :beforeUtc AND id < :beforeId)) " +
        "ORDER BY capturedUtc DESC, id DESC LIMIT :limit")
    fun readyPage(cameraId: String, beforeUtc: Long?, beforeId: String?,
        limit: Int): List<SnapshotEntity>

    @Query("SELECT * FROM snapshot WHERE cameraId = :cameraId " +
        "AND state IN ('READY', 'RECOVERED') AND captureReason = :reason " +
        "AND (:beforeUtc IS NULL OR capturedUtc < :beforeUtc OR " +
        "(capturedUtc = :beforeUtc AND id < :beforeId)) " +
        "ORDER BY capturedUtc DESC, id DESC LIMIT :limit")
    fun readyPageByReason(cameraId: String, reason: String, beforeUtc: Long?,
        beforeId: String?, limit: Int): List<SnapshotEntity>

    @Query("SELECT * FROM snapshot WHERE cameraId = :cameraId " +
        "AND state IN ('READY', 'RECOVERED') " +
        "AND capturedUtc >= :fromUtc AND capturedUtc < :toUtc " +
        "AND (:beforeUtc IS NULL OR capturedUtc < :beforeUtc OR " +
        "(capturedUtc = :beforeUtc AND id < :beforeId)) " +
        "ORDER BY capturedUtc DESC, id DESC LIMIT :limit")
    fun readyPageFiltered(cameraId: String, fromUtc: Long, toUtc: Long,
        beforeUtc: Long?, beforeId: String?, limit: Int): List<SnapshotEntity>

    @Query("SELECT * FROM snapshot WHERE cameraId = :cameraId " +
        "AND state IN ('READY', 'RECOVERED') AND captureReason = :reason " +
        "AND capturedUtc >= :fromUtc AND capturedUtc < :toUtc " +
        "AND (:beforeUtc IS NULL OR capturedUtc < :beforeUtc OR " +
        "(capturedUtc = :beforeUtc AND id < :beforeId)) " +
        "ORDER BY capturedUtc DESC, id DESC LIMIT :limit")
    fun readyPageFilteredByReason(cameraId: String, fromUtc: Long, toUtc: Long,
        reason: String, beforeUtc: Long?, beforeId: String?,
        limit: Int): List<SnapshotEntity>

    @Query("SELECT COUNT(*) FROM snapshot WHERE cameraId = :cameraId " +
        "AND state IN ('READY', 'RECOVERED')")
    fun readyCount(cameraId: String): Int

    @Query("SELECT COUNT(*) FROM snapshot WHERE cameraId = :cameraId " +
        "AND state != 'DELETED'")
    fun remainingRecordCount(cameraId: String): Int

    @Query("SELECT COUNT(*) FROM snapshot WHERE cameraId = :cameraId " +
        "AND state = 'DELETED'")
    fun deletedCount(cameraId: String): Int

    @Query("SELECT * FROM snapshot WHERE cameraId = :cameraId " +
        "AND state IN ('READY', 'RECOVERED') AND pinned = 0 " +
        "ORDER BY capturedUtc ASC, id ASC LIMIT :limit")
    fun oldestReclaimable(cameraId: String, limit: Int): List<SnapshotEntity>

    @Query("SELECT * FROM snapshot WHERE cameraId = :cameraId " +
        "AND state IN ('READY', 'RECOVERED') AND pinned = 0 " +
        "AND capturedUtc < :cutoffUtc " +
        "ORDER BY capturedUtc ASC, id ASC LIMIT :limit")
    fun oldestExpired(cameraId: String, cutoffUtc: Long,
        limit: Int): List<SnapshotEntity>

    @Query("SELECT * FROM snapshot WHERE cameraId = :cameraId AND " +
        "state IN ('WRITING', 'FINALIZING') ORDER BY createdUtc ASC LIMIT :limit")
    fun unsettled(cameraId: String, limit: Int): List<SnapshotEntity>

    @Query("UPDATE snapshot SET state = 'FINALIZING', capturedUtc = :capturedUtc, " +
        "byteSize = :bytes, width = :width, height = :height " +
        "WHERE cameraId = :cameraId AND id = :id AND state = 'WRITING'")
    fun finalizing(cameraId: String, id: String, capturedUtc: Long,
        bytes: Long, width: Int, height: Int): Int

    @Query("UPDATE snapshot SET state = 'READY', relativePath = :path " +
        "WHERE cameraId = :cameraId AND id = :id AND state = 'FINALIZING'")
    fun ready(cameraId: String, id: String, path: String): Int

    @Query("UPDATE snapshot SET state = 'RECOVERED', relativePath = :path " +
        "WHERE cameraId = :cameraId AND id = :id AND state = 'FINALIZING'")
    fun recovered(cameraId: String, id: String, path: String): Int

    @Query("UPDATE snapshot SET state = 'QUARANTINED', errorCode = :code " +
        "WHERE cameraId = :cameraId " +
        "AND id = :id AND state IN ('WRITING', 'FINALIZING')")
    fun quarantine(cameraId: String, id: String, code: String): Int

    @Query("SELECT COALESCE(SUM(byteSize), 0) FROM snapshot WHERE cameraId = :cameraId " +
        "AND state IN ('WRITING', 'FINALIZING', 'READY', 'RECOVERED', 'QUARANTINED', 'DELETING')")
    fun ownedBytes(cameraId: String): Long

    @Query("UPDATE snapshot SET relativePath = :newPath WHERE cameraId = :cameraId " +
        "AND id = :id AND relativePath = :oldPath " +
        "AND state IN ('READY', 'RECOVERED')")
    fun repairPath(cameraId: String, id: String, oldPath: String, newPath: String): Int

    @Query("UPDATE snapshot SET state = 'MISSING', errorCode = 'OWNED_FILE_UNAVAILABLE' " +
        "WHERE cameraId = :cameraId AND id = :id AND state IN ('READY', 'RECOVERED')")
    fun markMissing(cameraId: String, id: String): Int

    @Query("UPDATE snapshot SET pinned = :pinned WHERE cameraId = :cameraId " +
        "AND id = :id AND state IN ('READY', 'RECOVERED')")
    fun setPinned(cameraId: String, id: String, pinned: Boolean): Int

    @Query("UPDATE snapshot SET state = 'DELETING' WHERE cameraId = :cameraId " +
        "AND id = :id AND pinned = 0 AND state IN ('READY', 'RECOVERED')")
    fun markDeleting(cameraId: String, id: String): Int

    @Query("UPDATE snapshot SET state = 'DELETED' WHERE cameraId = :cameraId " +
        "AND id = :id AND state = 'DELETING' AND pinned = 0")
    fun markDeleted(cameraId: String, id: String): Int

    @Query("SELECT * FROM snapshot WHERE cameraId = :cameraId AND " +
        "state = 'DELETING' ORDER BY createdUtc ASC LIMIT :limit")
    fun deleting(cameraId: String, limit: Int): List<SnapshotEntity>
}
