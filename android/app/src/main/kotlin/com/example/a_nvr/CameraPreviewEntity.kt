package com.example.a_nvr

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A separate, camera-scoped RTSP preview path; no credentials or host copy. */
@Entity(tableName = "camera_preview")
internal data class CameraPreviewEntity(
    @PrimaryKey val cameraId: String,
    val path: String,
    val connectionUpdatedUtc: Long,
    val state: String,
    val checkedUtc: Long?,
)
