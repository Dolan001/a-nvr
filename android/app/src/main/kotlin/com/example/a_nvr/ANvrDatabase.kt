package com.example.a_nvr

import android.content.Context
import androidx.room.Database
import androidx.room.AutoMigration
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Additive recording metadata; v1 camera rows survive the v1-to-v2 migration. */
@Database(entities = [CameraEntity::class, RecorderIntentEntity::class,
    RecordingSessionEntity::class, RecordingSegmentEntity::class, RecordingGapEntity::class,
    RecordingBoundaryEntity::class, RecorderPolicyEntity::class,
    CameraCapabilityEntity::class, CameraPreviewEntity::class,
    SnapshotEntity::class, MediaCleanupOperationEntity::class],
    version = 14, exportSchema = true, autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9)])
internal abstract class ANvrDatabase : RoomDatabase() {
    abstract fun cameras(): CameraDao
    abstract fun recorder(): RecorderDao
    abstract fun snapshots(): SnapshotDao
    abstract fun mediaCleanup(): MediaCleanupOperationDao

    companion object {
        @Volatile private var instance: ANvrDatabase? = null
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recorder_policy ADD COLUMN videoEnabled " +
                    "INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE recorder_policy ADD COLUMN imageEnabled " +
                    "INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE recorder_policy SET imageEnabled = 1 " +
                    "WHERE snapshotIntervalSeconds IS NOT NULL")
            }
        }
        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE snapshot ADD COLUMN captureReason " +
                    "TEXT NOT NULL DEFAULT 'UNKNOWN'")
                db.execSQL("UPDATE snapshot SET captureReason = 'MANUAL' " +
                    "WHERE source = 'LIVE_RTSP'")
            }
        }
        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS camera_preview (" +
                    "cameraId TEXT NOT NULL PRIMARY KEY, path TEXT NOT NULL, " +
                    "connectionUpdatedUtc INTEGER NOT NULL, state TEXT NOT NULL, " +
                    "checkedUtc INTEGER)")
            }
        }
        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE camera ADD COLUMN archivedUtc INTEGER")
            }
        }
        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS media_cleanup_operation (" +
                    "id TEXT NOT NULL PRIMARY KEY, cameraId TEXT NOT NULL, " +
                    "state TEXT NOT NULL, createdUtc INTEGER NOT NULL, " +
                    "updatedUtc INTEGER NOT NULL, baselineDeletedVideo INTEGER NOT NULL, " +
                    "baselineDeletedImages INTEGER NOT NULL, deletedVideo INTEGER NOT NULL, " +
                    "deletedImages INTEGER NOT NULL, remainingVideo INTEGER NOT NULL, " +
                    "remainingImages INTEGER NOT NULL, remainingFiles INTEGER NOT NULL, " +
                    "unknownFiles INTEGER NOT NULL, inventoryTruncated INTEGER NOT NULL, " +
                    "lastErrorCode TEXT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_media_cleanup_operation_cameraId_state " +
                    "ON media_cleanup_operation (cameraId, state)")
            }
        }

        fun get(context: Context): ANvrDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext,
                ANvrDatabase::class.java, "a_nvr.db")
                .addMigrations(MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12,
                    MIGRATION_12_13, MIGRATION_13_14)
                .build().also { instance = it }
        }
    }
}
