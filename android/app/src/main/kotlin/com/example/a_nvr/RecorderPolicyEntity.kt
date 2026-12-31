package com.example.a_nvr

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo

/** Camera-scoped limits; absent row retains the earlier Imou test defaults. */
@Entity(tableName = "recorder_policy")
internal data class RecorderPolicyEntity(
    @PrimaryKey val cameraId: String,
    val segmentSeconds: Int,
    val quotaBytes: Long,
    val reserveBytes: Long,
    val retentionDays: Int?,
    val updatedUtc: Long,
    @ColumnInfo(defaultValue = "'CONTINUOUS'") val mode: String = "CONTINUOUS",
)

internal object CaptureModePolicy {
    fun canSave(mode: String): Boolean = mode == "OFF" || mode == "CONTINUOUS"

    fun continuousStartError(mode: String): String? = when (mode) {
        "CONTINUOUS" -> null
        "OFF" -> "POLICY_OFF"
        else -> "EVENT_SOURCE_UNVERIFIED"
    }
}
