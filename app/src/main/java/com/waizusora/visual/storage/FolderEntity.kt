package com.waizusora.visual.storage

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "image_folders",
    foreignKeys = [
        ForeignKey(
            entity = StorageVolumeEntity::class,
            parentColumns = ["identityKey"],
            childColumns = ["volumeIdentityKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("volumeIdentityKey"), Index(value = ["volumeIdentityKey", "relativePath"], unique = true), Index("scanGeneration")],
)
internal data class FolderEntity(
    @PrimaryKey val identityKey: String,
    val volumeIdentityKey: String,
    val relativePath: String,
    val name: String,
    val parentRelativePath: String?,
    val scanGeneration: String,
    val lastSeenAtEpochMillis: Long,
)
