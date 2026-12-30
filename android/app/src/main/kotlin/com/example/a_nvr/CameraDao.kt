package com.example.a_nvr

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
internal interface CameraDao {
    @Query("SELECT * FROM camera_capability WHERE cameraId = :cameraId LIMIT 1")
    fun capability(cameraId: String): CameraCapabilityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun saveCapability(capability: CameraCapabilityEntity)

    @Query("DELETE FROM camera_capability WHERE cameraId = :cameraId")
    fun clearCapability(cameraId: String): Int

    @Query("SELECT * FROM camera WHERE id = :cameraId LIMIT 1")
    fun find(cameraId: String): CameraEntity?

    @Query("SELECT * FROM camera ORDER BY createdUtc ASC, id ASC")
    fun list(): List<CameraEntity>

    @Query("UPDATE camera SET name = :name, enabled = :enabled, updatedUtc = :now " +
        "WHERE id = :cameraId")
    fun updateNameAndEnabled(cameraId: String, name: String, enabled: Boolean,
        now: Long): Int

    @Query("UPDATE camera SET host = :host, port = :port, path = :path, " +
        "username = :username, credentialRef = :credentialRef, updatedUtc = :now " +
        "WHERE id = :cameraId")
    fun updateConnection(cameraId: String, host: String, port: Int, path: String,
        username: String, credentialRef: String, now: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insert(camera: CameraEntity)
}
