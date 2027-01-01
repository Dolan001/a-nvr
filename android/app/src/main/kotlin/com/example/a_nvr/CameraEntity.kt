package com.example.a_nvr

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Camera metadata only. The device password lives in CameraCredentialStore. */
@Entity(tableName = "camera")
internal data class CameraEntity(
    @PrimaryKey val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val path: String,
    val username: String,
    val credentialRef: String?,
    val profile: String,
    val audioEnabled: Boolean,
    val createdUtc: Long,
    val updatedUtc: Long,
    val enabled: Boolean,
    val archivedUtc: Long? = null,
)
