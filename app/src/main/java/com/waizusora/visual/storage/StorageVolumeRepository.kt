package com.waizusora.visual.storage

/**
 * Persistence boundary for storage-volume snapshots and scan generations.
 */
internal class StorageVolumeRepository(
    private val dao: StorageIndexDao,
) {

    /**
     * Applies only a complete discovery snapshot. Permission errors and platform
     * discovery failures must not mark previously indexed volumes as missing.
     */
    suspend fun synchronizeDiscovery(
        result: StorageVolumeDiscovery.Result,
        nowEpochMillis: Long,
    ): Boolean {
        if (
            result.status != StorageVolumeDiscovery.Status.READY &&
            result.status != StorageVolumeDiscovery.Status.NO_READABLE_VOLUMES
        ) {
            return false
        }

        dao.applyDiscoverySnapshot(
            result.volumes.map { StorageVolumeEntity.from(it, nowEpochMillis) },
        )
        return true
    }

    suspend fun beginScan(
        volume: StorageVolumeDescriptor,
        scanId: String,
        startedAtEpochMillis: Long,
    ) {
        dao.beginScan(
            volume = StorageVolumeEntity.from(volume, startedAtEpochMillis),
            state = StorageScanStateEntity(
                volumeIdentityKey = volume.identityKey,
                scanId = scanId,
                status = StorageScanStateEntity.RUNNING,
                startedAtEpochMillis = startedAtEpochMillis,
                finishedAtEpochMillis = null,
                regularFilesVisited = 0,
                entriesSkipped = 0,
                inaccessibleEntries = 0,
                errorCategory = null,
            ),
        )
    }

    suspend fun finishScan(
        volume: StorageVolumeDescriptor,
        scanId: String,
        status: String,
        finishedAtEpochMillis: Long,
        walkResult: StorageTreeWalker.WalkResult,
        errorCategory: String? = null,
    ): Boolean = dao.finishScan(
        identityKey = volume.identityKey,
        scanId = scanId,
        status = status,
        finishedAtEpochMillis = finishedAtEpochMillis,
        regularFilesVisited = walkResult.regularFilesVisited,
        entriesSkipped = walkResult.entriesSkipped,
        inaccessibleEntries = walkResult.inaccessibleEntries,
        errorCategory = errorCategory,
        volumeState = volume.state,
    )

    suspend fun markUnavailable(
        identityKey: String,
        nowEpochMillis: Long,
        reason: String = "unavailable",
    ) {
        dao.updateVolumeAvailability(
            identityKey = identityKey,
            available = false,
            state = reason,
            seenAtEpochMillis = nowEpochMillis,
        )
    }

    suspend fun getVolumes(): List<StorageVolumeEntity> = dao.getVolumes()

    suspend fun upsertImageBatch(images: List<ImageEntity>, folders: List<FolderEntity>) {
        dao.upsertImageBatch(images, folders)
    }

    suspend fun pruneStaleImageIndex(volumeIdentityKey: String, scanGeneration: String) {
        dao.pruneStaleImageIndex(volumeIdentityKey, scanGeneration)
    }
}
