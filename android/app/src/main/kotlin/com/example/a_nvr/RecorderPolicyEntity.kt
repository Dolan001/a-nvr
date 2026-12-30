package com.example.a_nvr

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Camera-scoped limits; absent row retains the earlier Imou test defaults. */
@Entity(tableName = "recorder_policy")
internal data class RecorderPolicyEntity(
    @PrimaryKey val cameraId: String,
    val segmentSeconds: Int,
    val quotaBytes: Long,
    val reserveBytes: Long,
    val retentionDays: Int?,
    val updatedUtc: Long,
)
