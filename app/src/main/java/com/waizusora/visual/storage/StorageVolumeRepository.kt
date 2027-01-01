package com.waizusora.visual.storage

/** Persistence boundary for storage-volume snapshots and scan generations. */
internal class StorageVolumeRepository(private val dao: StorageIndexDao) {

    suspend fun synchronizeDiscovery(result: StorageVolumeDiscovery.Result, nowEpochMillis: Long): Boolean {
        if (
            result.status != StorageVolumeDiscovery.Status.READY &&
            result.status != StorageVolumeDiscovery.Status.NO_READABLE_VOLUMES
        ) return false
        dao.applyDiscoverySnapshot(result.volumes.map { StorageVolumeEntity.from(it, nowEpochMillis) })
        return true
    }

    suspend fun beginScan(volume: StorageVolumeDescriptor, scanId: String, startedAtEpochMillis: Long) {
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

    suspend fun markUnavailable(identityKey: String, nowEpochMillis: Long, reason: String = "unavailable") {
        dao.updateVolumeAvailability(identityKey, false, reason, nowEpochMillis)
    }

    suspend fun getVolumes(): List<StorageVolumeEntity> = dao.getVolumes()

    suspend fun upsertImageBatch(
        images: List<ImageEntity>,
        folders: List<FolderEntity>,
    ): List<ImageEntity> = dao.upsertImageBatch(images, folders)

    suspend fun pruneStaleImageIndex(volumeIdentityKey: String, scanGeneration: String) {
        dao.pruneStaleImageIndex(volumeIdentityKey, scanGeneration)
    }

    suspend fun updateImageDimensions(imageIdentityKey: String, width: Int, height: Int) {
        require(width > 0 && height > 0) { "Image dimensions must be positive" }
        check(dao.updateImageDimensions(imageIdentityKey, width, height) == 1) {
            "Image index entry does not exist"
        }
    }

    suspend fun replaceMetadataSource(
        imageIdentityKey: String,
        source: String,
        fields: Map<String, String>,
        status: String,
        extractionVersion: Int,
        extractedAtEpochMillis: Long,
        errorCategory: String? = null,
    ) {
        require(status in setOf(
            ImageMetadataStateEntity.COMPLETE,
            ImageMetadataStateEntity.PARTIAL,
            ImageMetadataStateEntity.UNSUPPORTED,
            ImageMetadataStateEntity.FAILED,
        ))
        val rows = ImageMetadataMapper.fromFields(
            imageIdentityKey, source, fields, extractionVersion, extractedAtEpochMillis,
        )
        dao.replaceMetadataSource(
            imageIdentityKey,
            source,
            rows,
            ImageMetadataStateEntity(
                imageIdentityKey, source, status, extractionVersion, extractedAtEpochMillis, errorCategory,
            ),
        )
    }

    suspend fun recordMetadataFailure(
        imageIdentityKey: String,
        source: String,
        extractionVersion: Int,
        extractedAtEpochMillis: Long,
        errorCategory: String,
    ) {
        dao.recordMetadataFailure(
            ImageMetadataStateEntity(
                imageIdentityKey = imageIdentityKey,
                source = source,
                status = ImageMetadataStateEntity.FAILED,
                extractionVersion = extractionVersion,
                extractedAtEpochMillis = extractedAtEpochMillis,
                errorCategory = errorCategory,
            ),
        )
    }
}
