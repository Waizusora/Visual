package com.waizusora.visual.storage

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert

@Dao
internal interface StorageIndexDao {

    @Query("SELECT * FROM storage_volumes WHERE identityKey = :identityKey LIMIT 1")
    suspend fun getVolume(identityKey: String): StorageVolumeEntity?

    @Query("SELECT * FROM storage_volumes ORDER BY isPrimary DESC, canonicalPath ASC")
    suspend fun getVolumes(): List<StorageVolumeEntity>

    @Upsert
    suspend fun upsertVolume(volume: StorageVolumeEntity)

    @Query("UPDATE storage_volumes SET isAvailable = 0, lastKnownState = 'unavailable' WHERE isAvailable = 1")
    suspend fun markAllVolumesUnavailable(): Int

    @Upsert
    suspend fun upsertScanState(state: StorageScanStateEntity)

    @Query("SELECT * FROM storage_scan_states WHERE volumeIdentityKey = :identityKey LIMIT 1")
    suspend fun getScanState(identityKey: String): StorageScanStateEntity?

    @Query(
        """
        UPDATE storage_scan_states
        SET status = :status,
            finishedAtEpochMillis = :finishedAtEpochMillis,
            regularFilesVisited = :regularFilesVisited,
            entriesSkipped = :entriesSkipped,
            inaccessibleEntries = :inaccessibleEntries,
            errorCategory = :errorCategory
        WHERE volumeIdentityKey = :identityKey AND scanId = :scanId
        """,
    )
    suspend fun finishScanRow(
        identityKey: String,
        scanId: String,
        status: String,
        finishedAtEpochMillis: Long,
        regularFilesVisited: Int,
        entriesSkipped: Int,
        inaccessibleEntries: Int,
        errorCategory: String?,
    ): Int

    @Query(
        """
        UPDATE storage_volumes
        SET isAvailable = :available,
            lastKnownState = :state,
            lastSeenAtEpochMillis = :seenAtEpochMillis
        WHERE identityKey = :identityKey
        """,
    )
    suspend fun updateVolumeAvailability(
        identityKey: String,
        available: Boolean,
        state: String,
        seenAtEpochMillis: Long,
    ): Int

    @Query(
        """
        UPDATE storage_volumes
        SET lastSuccessfulScanAtEpochMillis = :completedAtEpochMillis,
            isAvailable = 1,
            lastKnownState = :state,
            lastSeenAtEpochMillis = :completedAtEpochMillis
        WHERE identityKey = :identityKey
        """,
    )
    suspend fun recordSuccessfulScan(
        identityKey: String,
        state: String,
        completedAtEpochMillis: Long,
    ): Int

    @Transaction
    suspend fun applyDiscoverySnapshot(
        incomingVolumes: List<StorageVolumeEntity>,
    ) {
        markAllVolumesUnavailable()
        for (incoming in incomingVolumes) {
            val previous = getVolume(incoming.identityKey)
            upsertVolume(
                incoming.copy(
                    firstSeenAtEpochMillis = previous?.firstSeenAtEpochMillis
                        ?: incoming.firstSeenAtEpochMillis,
                    lastSuccessfulScanAtEpochMillis = previous?.lastSuccessfulScanAtEpochMillis,
                ),
            )
        }
    }

    @Transaction
    suspend fun beginScan(
        volume: StorageVolumeEntity,
        state: StorageScanStateEntity,
    ) {
        val previous = getVolume(volume.identityKey)
        upsertVolume(
            volume.copy(
                firstSeenAtEpochMillis = previous?.firstSeenAtEpochMillis
                    ?: volume.firstSeenAtEpochMillis,
                lastSuccessfulScanAtEpochMillis = previous?.lastSuccessfulScanAtEpochMillis,
            ),
        )
        upsertScanState(state)
    }

    /**
     * Finishes only the matching generation. An older scan cannot overwrite
     * the status or successful timestamp of a newer scan for the same volume.
     */
    @Transaction
    suspend fun finishScan(
        identityKey: String,
        scanId: String,
        status: String,
        finishedAtEpochMillis: Long,
        regularFilesVisited: Int,
        entriesSkipped: Int,
        inaccessibleEntries: Int,
        errorCategory: String?,
        volumeState: String,
    ): Boolean {
        val updated = finishScanRow(
            identityKey = identityKey,
            scanId = scanId,
            status = status,
            finishedAtEpochMillis = finishedAtEpochMillis,
            regularFilesVisited = regularFilesVisited,
            entriesSkipped = entriesSkipped,
            inaccessibleEntries = inaccessibleEntries,
            errorCategory = errorCategory,
        )
        if (updated == 0) return false
        if (status == StorageScanStateEntity.COMPLETED) {
            recordSuccessfulScan(identityKey, volumeState, finishedAtEpochMillis)
        }
        return true
    }
}
