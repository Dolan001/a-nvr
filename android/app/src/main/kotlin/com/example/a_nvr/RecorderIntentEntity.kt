package com.example.a_nvr

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Durable user intent is separate from the current service/process state. */
@Entity(tableName = "recorder_intent")
internal data class RecorderIntentEntity(
    @PrimaryKey val cameraId: String,
    val desired: Boolean,
    val mode: String,
    val state: String,
    val activeSessionId: String?,
    val lastCheckpointUtc: Long?,
    val lastDurableEndUtc: Long?,
    val lastErrorCode: String?,
    val updatedUtc: Long,
)
