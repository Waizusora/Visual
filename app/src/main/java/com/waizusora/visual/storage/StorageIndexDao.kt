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
    suspend fun applyDiscoverySnapshot(incomingVolumes: List<StorageVolumeEntity>) {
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
    suspend fun beginScan(volume: StorageVolumeEntity, state: StorageScanStateEntity) {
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

    /** Finishes only the matching generation; an older scan cannot overwrite a newer one. */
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

    @Query("SELECT * FROM image_files WHERE identityKey = :identityKey LIMIT 1")
    suspend fun getImage(identityKey: String): ImageEntity?

    @Query("UPDATE image_files SET width = :width, height = :height WHERE identityKey = :imageIdentityKey")
    suspend fun updateImageDimensions(imageIdentityKey: String, width: Int, height: Int): Int

    @Upsert
    suspend fun upsertImage(image: ImageEntity)

    @Upsert
    suspend fun upsertFolder(folder: FolderEntity)

    @Query(
        """
        SELECT * FROM image_files
        WHERE volumeIdentityKey = :volumeIdentityKey
          AND byteSize = :byteSize
          AND format = :format
          AND sampledFingerprint = :fingerprint
          AND scanGeneration != :scanGeneration
        """,
    )
    suspend fun findMoveCandidates(
        volumeIdentityKey: String,
        byteSize: Long,
        format: String,
        fingerprint: String,
        scanGeneration: String,
    ): List<ImageEntity>

    @Query("DELETE FROM image_files WHERE volumeIdentityKey = :volumeIdentityKey AND scanGeneration != :scanGeneration")
    suspend fun deleteStaleImages(volumeIdentityKey: String, scanGeneration: String): Int

    @Query("DELETE FROM image_folders WHERE volumeIdentityKey = :volumeIdentityKey AND scanGeneration != :scanGeneration")
    suspend fun deleteStaleFolders(volumeIdentityKey: String, scanGeneration: String): Int

    @Transaction
    suspend fun upsertImageBatch(
        images: List<ImageEntity>,
        folders: List<FolderEntity>,
    ): List<ImageEntity> {
        folders.forEach { upsertFolder(it) }
        val extractionCandidates = ArrayList<ImageEntity>()
        for (incoming in images) {
            val existing = getImage(incoming.identityKey)
            val changed = existing == null ||
                existing.byteSize != incoming.byteSize ||
                existing.modifiedAtEpochMillis != incoming.modifiedAtEpochMillis ||
                existing.format != incoming.format
            val state = getMetadataState(incoming.identityKey, ImageMetadataEntity.SOURCE_EXIF)
            val shouldExtract = MetadataExtractionPolicy.shouldEnqueue(changed, state)

            val moveCandidate = if (existing == null) {
                findMoveCandidates(
                    volumeIdentityKey = incoming.volumeIdentityKey,
                    byteSize = incoming.byteSize,
                    format = incoming.format,
                    fingerprint = incoming.sampledFingerprint,
                    scanGeneration = incoming.scanGeneration,
                ).singleOrNull()
            } else {
                null
            }
            val preserved = when {
                existing != null && !changed -> incoming.copy(
                    firstSeenAtEpochMillis = existing.firstSeenAtEpochMillis,
                    width = existing.width,
                    height = existing.height,
                )
                existing != null -> incoming.copy(firstSeenAtEpochMillis = existing.firstSeenAtEpochMillis)
                moveCandidate != null -> incoming.copy(firstSeenAtEpochMillis = moveCandidate.firstSeenAtEpochMillis)
                else -> incoming
            }
            upsertImage(preserved)

            if (shouldExtract) {
                if (changed && state != null) {
                    upsertMetadataState(
                        state.copy(
                            status = ImageMetadataStateEntity.STALE,
                            errorCategory = "file_changed",
                        ),
                    )
                }
                extractionCandidates += preserved
            }
        }
        return extractionCandidates
    }

    @Transaction
    suspend fun pruneStaleImageIndex(volumeIdentityKey: String, scanGeneration: String) {
        val activeScan = getScanState(volumeIdentityKey)
        if (activeScan?.scanId != scanGeneration || activeScan.status != StorageScanStateEntity.RUNNING) return
        deleteStaleImages(volumeIdentityKey, scanGeneration)
        deleteStaleFolders(volumeIdentityKey, scanGeneration)
    }

    @Query("SELECT * FROM storage_scan_states WHERE volumeIdentityKey = :identityKey LIMIT 1")
    suspend fun getScanState(volumeIdentityKey: String): StorageScanStateEntity?

    @Query("SELECT * FROM image_metadata WHERE imageIdentityKey = :imageIdentityKey AND source = :source ORDER BY fieldKey")
    suspend fun getMetadataSource(imageIdentityKey: String, source: String): List<ImageMetadataEntity>

    @Query("SELECT * FROM image_metadata_states WHERE imageIdentityKey = :imageIdentityKey AND source = :source LIMIT 1")
    suspend fun getMetadataState(imageIdentityKey: String, source: String): ImageMetadataStateEntity?

    @Query("DELETE FROM image_metadata WHERE imageIdentityKey = :imageIdentityKey AND source = :source")
    suspend fun deleteMetadataSource(imageIdentityKey: String, source: String): Int

    @Upsert
    suspend fun upsertMetadataValues(values: List<ImageMetadataEntity>)

    @Upsert
    suspend fun upsertMetadataState(state: ImageMetadataStateEntity)

    @Transaction
    suspend fun replaceMetadataSource(
        imageIdentityKey: String,
        source: String,
        values: List<ImageMetadataEntity>,
        state: ImageMetadataStateEntity,
    ) {
        deleteMetadataSource(imageIdentityKey, source)
        if (values.isNotEmpty()) upsertMetadataValues(values)
        upsertMetadataState(state)
    }

    @Transaction
    suspend fun recordMetadataFailure(state: ImageMetadataStateEntity) {
        upsertMetadataState(state)
    }
}
