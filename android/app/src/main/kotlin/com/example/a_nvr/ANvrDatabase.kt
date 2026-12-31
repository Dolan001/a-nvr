package com.example.a_nvr

import android.content.Context
import androidx.room.Database
import androidx.room.AutoMigration
import androidx.room.Room
import androidx.room.RoomDatabase

/** Additive recording metadata; v1 camera rows survive the v1-to-v2 migration. */
@Database(entities = [CameraEntity::class, RecorderIntentEntity::class,
    RecordingSessionEntity::class, RecordingSegmentEntity::class, RecordingGapEntity::class,
    RecordingBoundaryEntity::class, RecorderPolicyEntity::class,
    CameraCapabilityEntity::class],
    version = 7, exportSchema = true, autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7)])
internal abstract class ANvrDatabase : RoomDatabase() {
    abstract fun cameras(): CameraDao
    abstract fun recorder(): RecorderDao

    companion object {
        @Volatile private var instance: ANvrDatabase? = null

        fun get(context: Context): ANvrDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext,
                ANvrDatabase::class.java, "a_nvr.db").build().also { instance = it }
        }
    }
}
