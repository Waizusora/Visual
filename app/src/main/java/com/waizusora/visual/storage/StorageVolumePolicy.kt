package com.waizusora.visual.storage

/**
 * Pure policy for deciding whether a discovered storage volume can be scanned.
 */
internal object StorageVolumePolicy {

    fun isReadableMountedVolume(
        state: String,
        directoryExists: Boolean,
        isDirectory: Boolean,
        canRead: Boolean,
    ): Boolean =
        state in READABLE_STATES &&
            directoryExists &&
            isDirectory &&
            canRead

    fun isSameVolume(
        expected: StorageVolumeDescriptor,
        current: StorageVolumeDescriptor,
    ): Boolean =
        expected.identityKey == current.identityKey &&
            expected.canonicalPath == current.canonicalPath &&
            current.isReadable

    private val READABLE_STATES = setOf(
        "mounted",
        "mounted_ro",
    )
}
