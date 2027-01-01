package com.waizusora.visual.storage

/**
 * Immutable snapshot of a mounted shared-storage volume.
 *
 * [identityKey] is durable for the primary volume and UUID-backed volumes.
 * UUID-less non-primary volumes receive a session-scoped path identity.
 */
internal data class StorageVolumeDescriptor(
    val identityKey: String,
    val canonicalPath: String,
    val uuid: String?,
    val isPrimary: Boolean,
    val isRemovable: Boolean,
    val state: String,
    val isPersistentIdentity: Boolean,
) {
    val isReadable: Boolean
        get() = state == STATE_MOUNTED || state == STATE_MOUNTED_READ_ONLY

    companion object {
        const val STATE_MOUNTED = "mounted"
        const val STATE_MOUNTED_READ_ONLY = "mounted_ro"
    }
}
