package com.example.a_nvr

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Source timestamp evidence at a same-connection segment rotation. */
@Entity(tableName = "recording_boundary", indices = [
    Index(value = ["cameraId", "sessionId", "recordedUtc"]),
])
internal data class RecordingBoundaryEntity(
    @PrimaryKey val id: String,
    val cameraId: String,
    val sessionId: String,
    val previousSegmentId: String,
    val nextSegmentId: String,
    val sourceDtsDeltaUs: Long?,
    val decision: String,
    val recordedUtc: Long,
)
