package com.example.a_nvr

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
internal interface MediaCleanupOperationDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insert(row: MediaCleanupOperationEntity)

    @Query("SELECT * FROM media_cleanup_operation WHERE id = :id AND cameraId = :cameraId LIMIT 1")
    fun find(cameraId: String, id: String): MediaCleanupOperationEntity?

    @Query("SELECT * FROM media_cleanup_operation WHERE cameraId = :cameraId " +
        "AND state IN ('PENDING', 'RUNNING', 'PAUSED', 'BLOCKED') " +
        "ORDER BY createdUtc DESC LIMIT 1")
    fun open(cameraId: String): MediaCleanupOperationEntity?

    @Query("SELECT * FROM media_cleanup_operation WHERE state IN ('PENDING', 'RUNNING') " +
        "ORDER BY createdUtc ASC LIMIT :limit")
    fun interrupted(limit: Int): List<MediaCleanupOperationEntity>

    @Query("UPDATE media_cleanup_operation SET state = :state, updatedUtc = :now, " +
        "deletedVideo = :deletedVideo, deletedImages = :deletedImages, " +
        "remainingVideo = :remainingVideo, remainingImages = :remainingImages, " +
        "remainingFiles = :remainingFiles, unknownFiles = :unknownFiles, " +
        "inventoryTruncated = :inventoryTruncated, lastErrorCode = :errorCode " +
        "WHERE id = :id AND cameraId = :cameraId")
    fun update(cameraId: String, id: String, state: String, now: Long,
        deletedVideo: Int, deletedImages: Int, remainingVideo: Int,
        remainingImages: Int, remainingFiles: Int, unknownFiles: Int,
        inventoryTruncated: Boolean, errorCode: String?): Int
}
