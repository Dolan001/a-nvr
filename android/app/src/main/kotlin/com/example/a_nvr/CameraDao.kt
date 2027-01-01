package com.example.a_nvr

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
internal interface CameraDao {
    @Query("SELECT * FROM camera_preview WHERE cameraId = :cameraId LIMIT 1")
    fun preview(cameraId: String): CameraPreviewEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun savePreview(preview: CameraPreviewEntity)

    @Query("UPDATE camera_preview SET state = 'VERIFIED_CONCURRENT', checkedUtc = :checkedUtc " +
        "WHERE cameraId = :cameraId AND path = :path AND connectionUpdatedUtc = :connectionUpdatedUtc " +
        "AND state = 'CANDIDATE'")
    fun markPreviewVerified(cameraId: String, path: String,
        connectionUpdatedUtc: Long, checkedUtc: Long): Int

    @Query("DELETE FROM camera_preview WHERE cameraId = :cameraId")
    fun clearPreview(cameraId: String): Int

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
        "WHERE id = :cameraId AND archivedUtc IS NULL")
    fun updateNameAndEnabled(cameraId: String, name: String, enabled: Boolean,
        now: Long): Int

    @Query("UPDATE camera SET host = :host, port = :port, path = :path, " +
        "username = :username, credentialRef = :credentialRef, updatedUtc = :now " +
        "WHERE id = :cameraId AND archivedUtc IS NULL")
    fun updateConnection(cameraId: String, host: String, port: Int, path: String,
        username: String, credentialRef: String, now: Long): Int

    @Query("UPDATE camera SET enabled = 0, archivedUtc = :now, updatedUtc = :now " +
        "WHERE id = :cameraId AND archivedUtc IS NULL")
    fun markArchived(cameraId: String, now: Long): Int

    @Query("UPDATE camera SET host = '', port = 0, path = '', username = '', " +
        "credentialRef = NULL WHERE id = :cameraId AND archivedUtc IS NOT NULL")
    fun clearArchivedConnection(cameraId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insert(camera: CameraEntity)
}
