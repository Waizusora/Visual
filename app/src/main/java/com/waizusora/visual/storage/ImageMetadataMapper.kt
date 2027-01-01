package com.waizusora.visual.storage

/**
 * Converts parser output into source-qualified rows. It deliberately does not
 * merge values from different sources: callers can resolve conflicts at display time.
 */
internal object ImageMetadataMapper {
    fun fromFields(
        imageIdentityKey: String,
        source: String,
        fields: Map<String, String>,
        extractionVersion: Int,
        extractedAtEpochMillis: Long,
    ): List<ImageMetadataEntity> {
        require(imageIdentityKey.isNotBlank()) { "Image identity must not be blank" }
        require(source in ImageMetadataEntity.SUPPORTED_SOURCES) { "Unknown metadata source" }
        require(extractionVersion > 0) { "Extraction version must be positive" }

        return fields.entries
            .filter { it.key.isNotBlank() }
            .sortedBy { it.key }
            .map { (key, value) ->
                ImageMetadataEntity(
                    imageIdentityKey = imageIdentityKey,
                    source = source,
                    fieldKey = key,
                    value = value,
                    valueType = ImageMetadataEntity.VALUE_TEXT,
                    extractionVersion = extractionVersion,
                    extractedAtEpochMillis = extractedAtEpochMillis,
                )
            }
    }
}
