package com.example.a_nvr

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo

@Entity(tableName = "recording_segment", indices = [
    Index(value = ["relativePath"], unique = true),
    Index(value = ["cameraId", "startUtc", "id"]),
    Index(value = ["state", "pinned", "startUtc"]),
])
internal data class RecordingSegmentEntity(
    @PrimaryKey val id: String,
    val cameraId: String,
    val sessionId: String,
    val relativePath: String,
    val state: String,
    val startUtc: Long,
    val endUtc: Long?,
    val durationMs: Long?,
    val byteSize: Long,
    val videoCodec: String,
    @ColumnInfo(defaultValue = "'LIVE_RTSP'") val origin: String,
    @ColumnInfo(defaultValue = "'UNCERTAIN'") val captureTimeCertainty: String,
    val pinned: Boolean,
    val createdUtc: Long,
    val recoveryNote: String?,
)
