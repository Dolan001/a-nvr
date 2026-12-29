package com.example.a_nvr

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
internal interface CameraDao {
    @Query("SELECT * FROM camera WHERE id = :cameraId LIMIT 1")
    fun find(cameraId: String): CameraEntity?

    @Query("SELECT * FROM camera ORDER BY createdUtc ASC, id ASC")
    fun list(): List<CameraEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insert(camera: CameraEntity)
}
