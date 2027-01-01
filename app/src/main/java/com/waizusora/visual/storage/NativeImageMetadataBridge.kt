package com.waizusora.visual.storage

import android.os.ParcelFileDescriptor
import org.json.JSONObject

internal data class NativeImageMetadata(
    val width: Int,
    val height: Int,
    val exifAvailable: Boolean,
    val exifFields: Map<String, String>,
)

/**
 * JNI boundary for metadata-only operations.
 *
 * Kotlin duplicates the caller's descriptor and transfers the duplicate to Rust.
 * The original descriptor remains owned by the caller. Rust closes the duplicate.
 */
internal object NativeImageMetadataBridge {

    init {
        System.loadLibrary("visual_image_engine")
    }

    @JvmStatic
    private external fun nativeExtractMetadata(ownedFileDescriptor: Int): String

    fun extract(sourceFileDescriptor: Int): NativeImageMetadata {
        require(sourceFileDescriptor >= 0) { "Source file descriptor must be valid" }

        val json = ParcelFileDescriptor.dup(sourceFileDescriptor).use { duplicate ->
            nativeExtractMetadata(duplicate.detachFd())
        }
        val payload = JSONObject(json)
        check(!payload.has("error")) {
            "Native metadata extraction failed: ${payload.optString("error")}"
        }

        val fieldsJson = payload.optJSONObject("exifFields") ?: JSONObject()
        val fields = buildMap {
            val keys = fieldsJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                put(key, fieldsJson.optString(key, ""))
            }
        }

        val width = payload.getInt("width")
        val height = payload.getInt("height")
        require(width > 0 && height > 0) { "Native metadata returned invalid dimensions" }

        return NativeImageMetadata(
            width = width,
            height = height,
            exifAvailable = payload.optBoolean("exifAvailable", false),
            exifFields = fields,
        )
    }
}
