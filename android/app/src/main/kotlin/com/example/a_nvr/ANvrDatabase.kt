package com.example.a_nvr

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** Initial Room schema. Add explicit migrations as media/session tables land. */
@Database(entities = [CameraEntity::class], version = 1, exportSchema = true)
internal abstract class ANvrDatabase : RoomDatabase() {
    abstract fun cameras(): CameraDao

    companion object {
        @Volatile private var instance: ANvrDatabase? = null

        fun get(context: Context): ANvrDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext,
                ANvrDatabase::class.java, "a_nvr.db").build().also { instance = it }
        }
    }
}
