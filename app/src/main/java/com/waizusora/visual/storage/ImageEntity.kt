package com.waizusora.visual.storage

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "image_files",
    foreignKeys = [
        ForeignKey(
            entity = StorageVolumeEntity::class,
            parentColumns = ["identityKey"],
            childColumns = ["volumeIdentityKey"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["identityKey"],
            childColumns = ["folderIdentityKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("volumeIdentityKey"),
        Index("folderIdentityKey"),
        Index("scanGeneration"),
        Index(value = ["volumeIdentityKey", "byteSize", "format", "sampledFingerprint"]),
    ],
)
internal data class ImageEntity(
    @PrimaryKey val identityKey: String,
    val volumeIdentityKey: String,
    val folderIdentityKey: String,
    val relativePath: String,
    val displayName: String,
    val format: String,
    val byteSize: Long,
    val modifiedAtEpochMillis: Long,
    val sampledFingerprint: String,
    val scanGeneration: String,
    val firstSeenAtEpochMillis: Long,
    val lastSeenAtEpochMillis: Long,
    val width: Int?,
    val height: Int?,
)
