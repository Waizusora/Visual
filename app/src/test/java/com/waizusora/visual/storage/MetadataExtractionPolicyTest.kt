package com.waizusora.visual.storage

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataExtractionPolicyTest {

    @Test
    fun unchangedImageWithCurrentCompleteMetadataIsNotQueued() {
        val state = state(ImageMetadataStateEntity.COMPLETE, MetadataExtractionPolicy.EXIF_EXTRACTION_VERSION)
        assertFalse(MetadataExtractionPolicy.shouldEnqueue(isNewOrChanged = false, state = state))
    }

    @Test
    fun newOrChangedImageIsQueuedEvenWhenPreviousMetadataWasComplete() {
        val state = state(ImageMetadataStateEntity.COMPLETE, MetadataExtractionPolicy.EXIF_EXTRACTION_VERSION)
        assertTrue(MetadataExtractionPolicy.shouldEnqueue(isNewOrChanged = true, state = state))
    }

    @Test
    fun missingFailedStaleAndOutdatedMetadataAreQueued() {
        assertTrue(MetadataExtractionPolicy.shouldEnqueue(false, null))
        assertTrue(MetadataExtractionPolicy.shouldEnqueue(false, state(ImageMetadataStateEntity.FAILED, 1)))
        assertTrue(MetadataExtractionPolicy.shouldEnqueue(false, state(ImageMetadataStateEntity.STALE, 1)))
        assertTrue(MetadataExtractionPolicy.shouldEnqueue(false, state(ImageMetadataStateEntity.COMPLETE, 0)))
    }

    private fun state(status: String, version: Int) = ImageMetadataStateEntity(
        imageIdentityKey = "image",
        source = ImageMetadataEntity.SOURCE_EXIF,
        status = status,
        extractionVersion = version,
        extractedAtEpochMillis = 1L,
        errorCategory = null,
    )
}
