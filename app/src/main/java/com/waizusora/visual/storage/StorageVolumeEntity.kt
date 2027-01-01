package com.waizusora.visual.storage

import androidx.room3.Entity
import androidx.room3.PrimaryKey

/**
 * Durable record of a discovered shared-storage volume.
 *
 * UUID-backed volumes and the primary volume have persistent identities.
 * UUID-less removable volumes remain explicitly session-scoped.
 */
@Entity(tableName = "storage_volumes")
internal data class StorageVolumeEntity(
    @PrimaryKey
    val identityKey: String,
    val canonicalPath: String,
    val uuid: String?,
    val isPrimary: Boolean,
    val isRemovable: Boolean,
    val isPersistentIdentity: Boolean,
    val lastKnownState: String,
    val isAvailable: Boolean,
    val firstSeenAtEpochMillis: Long,
    val lastSeenAtEpochMillis: Long,
    val lastSuccessfulScanAtEpochMillis: Long?,
) {
    companion object {
        fun from(
            descriptor: StorageVolumeDescriptor,
            nowEpochMillis: Long,
            previous: StorageVolumeEntity? = null,
        ): StorageVolumeEntity = StorageVolumeEntity(
            identityKey = descriptor.identityKey,
            canonicalPath = descriptor.canonicalPath,
            uuid = descriptor.uuid,
            isPrimary = descriptor.isPrimary,
            isRemovable = descriptor.isRemovable,
            isPersistentIdentity = descriptor.isPersistentIdentity,
            lastKnownState = descriptor.state,
            isAvailable = descriptor.isReadable,
            firstSeenAtEpochMillis = previous?.firstSeenAtEpochMillis ?: nowEpochMillis,
            lastSeenAtEpochMillis = nowEpochMillis,
            lastSuccessfulScanAtEpochMillis = previous?.lastSuccessfulScanAtEpochMillis,
        )
    }
}
