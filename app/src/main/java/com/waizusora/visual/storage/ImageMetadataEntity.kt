package com.waizusora.visual.storage

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * One source-qualified metadata value. Keeping source in the primary key preserves
 * conflicting EXIF/XMP/IPTC values instead of silently choosing one.
 */
@Entity(
    tableName = "image_metadata",
    primaryKeys = ["imageIdentityKey", "source", "fieldKey"],
    foreignKeys = [
        ForeignKey(
            entity = ImageEntity::class,
            parentColumns = ["identityKey"],
            childColumns = ["imageIdentityKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("imageIdentityKey"),
        Index(value = ["source", "fieldKey"]),
    ],
)
internal data class ImageMetadataEntity(
    val imageIdentityKey: String,
    val source: String,
    val fieldKey: String,
    val value: String,
    val valueType: String,
    val extractionVersion: Int,
    val extractedAtEpochMillis: Long,
) {
    companion object {
        const val SOURCE_EXIF = "EXIF"
        const val SOURCE_XMP = "XMP"
        const val SOURCE_IPTC_IIM = "IPTC_IIM"
        const val SOURCE_ICC = "ICC"
        const val SOURCE_RAW = "RAW"
        const val SOURCE_DERIVED = "DERIVED"

        const val VALUE_TEXT = "TEXT"
        const val VALUE_INTEGER = "INTEGER"
        const val VALUE_DECIMAL = "DECIMAL"
        const val VALUE_RATIONAL = "RATIONAL"
        const val VALUE_BINARY_REFERENCE = "BINARY_REFERENCE"

        val SUPPORTED_SOURCES = setOf(
            SOURCE_EXIF,
            SOURCE_XMP,
            SOURCE_IPTC_IIM,
            SOURCE_ICC,
            SOURCE_RAW,
            SOURCE_DERIVED,
        )
    }
}

/** Records extraction state even when an image contains no metadata tags. */
@Entity(
    tableName = "image_metadata_states",
    primaryKeys = ["imageIdentityKey", "source"],
    foreignKeys = [
        ForeignKey(
            entity = ImageEntity::class,
            parentColumns = ["identityKey"],
            childColumns = ["imageIdentityKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class ImageMetadataStateEntity(
    val imageIdentityKey: String,
    val source: String,
    val status: String,
    val extractionVersion: Int,
    val extractedAtEpochMillis: Long,
    val errorCategory: String?,
) {
    companion object {
        const val COMPLETE = "COMPLETE"
        const val PARTIAL = "PARTIAL"
        const val UNSUPPORTED = "UNSUPPORTED"
        const val FAILED = "FAILED"
        const val STALE = "STALE"
    }
}
