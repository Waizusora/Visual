package com.waizusora.visual.storage

import java.io.FileDescriptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Runs native EXIF extraction off the scan thread and persists source-qualified results. */
internal class ImageMetadataNativeExtractor(
    private val repository: StorageVolumeRepository,
    private val nowEpochMillis: () -> Long = System::currentTimeMillis,
) {
    suspend fun extractAndPersist(
        imageIdentityKey: String,
        sourceFileDescriptor: FileDescriptor,
    ): NativeImageMetadata = withContext(Dispatchers.IO) {
        val extractedAt = nowEpochMillis()
        try {
            val metadata = NativeImageMetadataBridge.extract(sourceFileDescriptor)
            repository.updateImageDimensions(imageIdentityKey, metadata.width, metadata.height)
            repository.replaceMetadataSource(
                imageIdentityKey = imageIdentityKey,
                source = ImageMetadataEntity.SOURCE_EXIF,
                fields = metadata.exifFields,
                status = ImageMetadataStateEntity.COMPLETE,
                extractionVersion = MetadataExtractionPolicy.EXIF_EXTRACTION_VERSION,
                extractedAtEpochMillis = extractedAt,
            )
            metadata
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            repository.recordMetadataFailure(
                imageIdentityKey = imageIdentityKey,
                source = ImageMetadataEntity.SOURCE_EXIF,
                extractionVersion = MetadataExtractionPolicy.EXIF_EXTRACTION_VERSION,
                extractedAtEpochMillis = extractedAt,
                errorCategory = error::class.java.simpleName.ifBlank { "metadata_extraction_failed" },
            )
            throw error
        }
    }
}
