package com.example.a_nvr

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Durable, owner-confirmed cleanup intent. A camera row stays archived for audit. */
@Entity(tableName = "media_cleanup_operation", indices = [Index(value = ["cameraId", "state"])])
internal data class MediaCleanupOperationEntity(
    @PrimaryKey val id: String,
    val cameraId: String,
    val state: String,
    val createdUtc: Long,
    val updatedUtc: Long,
    val baselineDeletedVideo: Int,
    val baselineDeletedImages: Int,
    val deletedVideo: Int,
    val deletedImages: Int,
    val remainingVideo: Int,
    val remainingImages: Int,
    val remainingFiles: Int,
    val unknownFiles: Int,
    val inventoryTruncated: Boolean,
    val lastErrorCode: String?,
)
