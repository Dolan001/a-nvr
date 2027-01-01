package com.example.a_nvr

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo

@Entity(tableName = "snapshot", indices = [
    Index(value = ["relativePath"], unique = true),
    Index(value = ["cameraId", "capturedUtc", "id"]),
])
internal data class SnapshotEntity(
    @PrimaryKey val id: String,
    val cameraId: String,
    val sessionId: String?,
    val relativePath: String,
    val state: String,
    val capturedUtc: Long,
    val byteSize: Long,
    val width: Int,
    val height: Int,
    val pinned: Boolean,
    val source: String,
    val createdUtc: Long,
    val errorCode: String?,
    @ColumnInfo(defaultValue = "'UNKNOWN'") val captureReason: String = "UNKNOWN",
)
