package com.example.a_nvr

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A real decoded first frame, scoped to one saved camera connection. */
@Entity(tableName = "camera_capability")
internal data class CameraCapabilityEntity(
    @PrimaryKey val cameraId: String,
    val checkedUtc: Long,
    val connectionUpdatedUtc: Long,
    val videoCodec: String,
    val width: Int,
    val height: Int,
    val estimatedBitrate: Int?,
    val mainOk: Boolean,
)
