package com.waizusora.visual.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ImageMetadataMapperTest {

    @Test
    fun retainsUnknownExifTagsAndEmptyValues() {
        val rows = ImageMetadataMapper.fromFields(
            imageIdentityKey = "image-1",
            source = ImageMetadataEntity.SOURCE_EXIF,
            fields = mapOf("Make" to "Camera Co.", "MakerNote.UnknownTag" to "", "Custom.0xC7A1" to "opaque"),
            extractionVersion = 1,
            extractedAtEpochMillis = 123L,
        )

        assertEquals(3, rows.size)
        assertEquals("opaque", rows.single { it.fieldKey == "Custom.0xC7A1" }.value)
        assertEquals("", rows.single { it.fieldKey == "MakerNote.UnknownTag" }.value)
        assertEquals(123L, rows.first().extractedAtEpochMillis)
    }

    @Test
    fun keepsConflictingValuesFromDifferentSourcesAsSeparateRows() {
        val exif = ImageMetadataMapper.fromFields(
            "image-1",
            ImageMetadataEntity.SOURCE_EXIF,
            mapOf("Description" to "EXIF description"),
            1,
            100L,
        )
        val xmp = ImageMetadataMapper.fromFields(
            "image-1",
            ImageMetadataEntity.SOURCE_XMP,
            mapOf("Description" to "XMP description"),
            1,
            101L,
        )

        assertEquals("EXIF", exif.single().source)
        assertEquals("XMP", xmp.single().source)
        assertEquals("EXIF description", exif.single().value)
        assertEquals("XMP description", xmp.single().value)
    }

    @Test
    fun rejectsUnknownSourceAndBlankImageIdentity() {
        assertThrows(IllegalArgumentException::class.java) {
            ImageMetadataMapper.fromFields("image-1", "UNKNOWN", emptyMap(), 1, 1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            ImageMetadataMapper.fromFields(" ", ImageMetadataEntity.SOURCE_EXIF, emptyMap(), 1, 1L)
        }
    }
}
