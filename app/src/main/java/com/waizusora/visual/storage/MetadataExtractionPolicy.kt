package com.waizusora.visual.storage

/** Keeps metadata work incremental and retryable without coupling it to scan completion. */
internal object MetadataExtractionPolicy {
    const val EXIF_EXTRACTION_VERSION = 1

    fun shouldEnqueue(
        isNewOrChanged: Boolean,
        state: ImageMetadataStateEntity?,
    ): Boolean = isNewOrChanged ||
        state == null ||
        state.status != ImageMetadataStateEntity.COMPLETE ||
        state.extractionVersion != EXIF_EXTRACTION_VERSION
}
