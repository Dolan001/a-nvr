package com.example.a_nvr

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
internal interface CameraDao {
    @Query("SELECT * FROM camera WHERE id = :cameraId LIMIT 1")
    suspend fun find(cameraId: String): CameraEntity?

    @Query("SELECT * FROM camera ORDER BY createdUtc ASC, id ASC")
    suspend fun list(): List<CameraEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(camera: CameraEntity)
}
