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
    val snapshotIntervalSeconds: Int? = null,
    @ColumnInfo(defaultValue = "1") val videoEnabled: Boolean = true,
    @ColumnInfo(defaultValue = "0") val imageEnabled: Boolean = false,
)

internal object CaptureModePolicy {
    fun interruptedVideoOutput(intent: RecorderIntentEntity): Boolean =
        intent.lastDurableEndUtc != null ||
        intent.state in setOf("WRITING_UNVERIFIED", "RECORDING")

    fun canSave(mode: String): Boolean = mode == "OFF" || mode == "CONTINUOUS"

    fun continuousStartError(mode: String): String? = when (mode) {
        "CONTINUOUS" -> null
        "OFF" -> "POLICY_OFF"
        else -> "EVENT_RECORDING_UNAVAILABLE"
    }

    fun continuousStartError(policy: RecorderPolicyEntity?): String? {
        val configured = policy ?: return null
        continuousStartError(configured.mode)?.let { return it }
        if (!SnapshotIntervalPolicy.valid(configured.snapshotIntervalSeconds))
            return "INVALID_IMAGE_INTERVAL"
        if (!configured.videoEnabled &&
            (!configured.imageEnabled || configured.snapshotIntervalSeconds == null))
            return "NO_AUTOMATIC_OUTPUT"
        return null
    }
}

internal object SnapshotIntervalPolicy {
    fun valid(seconds: Int?): Boolean = seconds == null ||
        seconds in setOf(10, 30, 60, 300)
}
