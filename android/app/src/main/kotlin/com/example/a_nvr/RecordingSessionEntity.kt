package com.example.a_nvr

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "recording_session", indices = [Index(value = ["cameraId", "startedUtc"])])
internal data class RecordingSessionEntity(
    @PrimaryKey val id: String,
    val cameraId: String,
    val state: String,
    val startedUtc: Long,
    val endedUtc: Long?,
    val lastCheckpointUtc: Long?,
    val lastDurableEndUtc: Long?,
    val errorCode: String?,
)
