package com.waizusora.visual.storage

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/** Additive migration; image, folder, volume and scan rows are retained. */
internal object ImageMetadataMigration {
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `image_metadata` (
                    `imageIdentityKey` TEXT NOT NULL,
                    `source` TEXT NOT NULL,
                    `fieldKey` TEXT NOT NULL,
                    `value` TEXT NOT NULL,
                    `valueType` TEXT NOT NULL,
                    `extractionVersion` INTEGER NOT NULL,
                    `extractedAtEpochMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`imageIdentityKey`, `source`, `fieldKey`),
                    FOREIGN KEY(`imageIdentityKey`) REFERENCES `image_files`(`identityKey`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_image_metadata_imageIdentityKey` ON `image_metadata` (`imageIdentityKey`)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_image_metadata_source_fieldKey` ON `image_metadata` (`source`, `fieldKey`)")
            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `image_metadata_states` (
                    `imageIdentityKey` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `extractionVersion` INTEGER NOT NULL,
                    `extractedAtEpochMillis` INTEGER NOT NULL,
                    `errorCategory` TEXT,
                    PRIMARY KEY(`imageIdentityKey`),
                    FOREIGN KEY(`imageIdentityKey`) REFERENCES `image_files`(`identityKey`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_image_metadata_states_imageIdentityKey` ON `image_metadata_states` (`imageIdentityKey`)")
        }
    }
}
