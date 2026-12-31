package com.example.a_nvr

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "recording_gap", indices = [Index(value = ["cameraId", "startUtc"])])
internal data class RecordingGapEntity(
    @PrimaryKey val id: String,
    val cameraId: String,
    val sessionId: String,
    val startUtc: Long,
    val endUtc: Long?,
    val reason: String,
    val certainty: String,
)
