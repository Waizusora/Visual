package com.waizusora.visual.storage

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/** Explicit additive schema migration. Existing volume and scan rows remain untouched. */
internal object StorageIndexMigration {
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `image_folders` (
                    `identityKey` TEXT NOT NULL,
                    `volumeIdentityKey` TEXT NOT NULL,
                    `relativePath` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `parentRelativePath` TEXT,
                    `scanGeneration` TEXT NOT NULL,
                    `lastSeenAtEpochMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`identityKey`),
                    FOREIGN KEY(`volumeIdentityKey`) REFERENCES `storage_volumes`(`identityKey`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_image_folders_volumeIdentityKey` ON `image_folders` (`volumeIdentityKey`)")
            connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_image_folders_volumeIdentityKey_relativePath` ON `image_folders` (`volumeIdentityKey`, `relativePath`)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_image_folders_scanGeneration` ON `image_folders` (`scanGeneration`)")
            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `image_files` (
                    `identityKey` TEXT NOT NULL,
                    `volumeIdentityKey` TEXT NOT NULL,
                    `folderIdentityKey` TEXT NOT NULL,
                    `relativePath` TEXT NOT NULL,
                    `displayName` TEXT NOT NULL,
                    `format` TEXT NOT NULL,
                    `byteSize` INTEGER NOT NULL,
                    `modifiedAtEpochMillis` INTEGER NOT NULL,
                    `sampledFingerprint` TEXT NOT NULL,
                    `scanGeneration` TEXT NOT NULL,
                    `firstSeenAtEpochMillis` INTEGER NOT NULL,
                    `lastSeenAtEpochMillis` INTEGER NOT NULL,
                    `width` INTEGER,
                    `height` INTEGER,
                    PRIMARY KEY(`identityKey`),
                    FOREIGN KEY(`volumeIdentityKey`) REFERENCES `storage_volumes`(`identityKey`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`folderIdentityKey`) REFERENCES `image_folders`(`identityKey`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_image_files_volumeIdentityKey` ON `image_files` (`volumeIdentityKey`)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_image_files_folderIdentityKey` ON `image_files` (`folderIdentityKey`)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_image_files_scanGeneration` ON `image_files` (`scanGeneration`)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_image_files_volumeIdentityKey_byteSize_format_sampledFingerprint` ON `image_files` (`volumeIdentityKey`, `byteSize`, `format`, `sampledFingerprint`)")
        }
    }
}
