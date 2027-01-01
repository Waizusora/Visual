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
        FolderEntity::class,
        ImageEntity::class,
        ImageMetadataEntity::class,
        ImageMetadataStateEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
internal abstract class VisualDatabase : RoomDatabase() {

    abstract fun storageIndexDao(): StorageIndexDao

    companion object {
        private val MIGRATION_1_2 = StorageIndexMigration.MIGRATION_1_2
        private val MIGRATION_2_3 = ImageMetadataMigration.MIGRATION_2_3
        @Volatile
        private var instance: VisualDatabase? = null

        fun getInstance(context: Context): VisualDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder<VisualDatabase>(
                    context.applicationContext,
                    "visual-index.db",
                ).setDriver(AndroidSQLiteDriver())
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build().also { instance = it }
            }
    }
}
