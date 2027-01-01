package com.waizusora.visual.storage

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver

@Database(
    entities = [
        StorageVolumeEntity::class,
        StorageScanStateEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
internal abstract class VisualDatabase : RoomDatabase() {

    abstract fun storageIndexDao(): StorageIndexDao

    companion object {
        @Volatile
        private var instance: VisualDatabase? = null

        fun getInstance(context: Context): VisualDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder<VisualDatabase>(
                    context.applicationContext,
                    "visual-index.db",
                ).setDriver(AndroidSQLiteDriver()).build().also { instance = it }
            }
    }
}
