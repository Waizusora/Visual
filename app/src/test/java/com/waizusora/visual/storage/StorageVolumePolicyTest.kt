package com.waizusora.visual.storage

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageVolumePolicyTest {

    @Test
    fun acceptsMountedAndMountedReadOnlyVolumes() {
        assertTrue(readable("mounted"))
        assertTrue(readable("mounted_ro"))
    }

    @Test
    fun rejectsUnmountedAndUnavailableVolumes() {
        assertFalse(readable("unmounted"))
        assertFalse(readable("checking"))
        assertFalse(readable("bad_removal"))
        assertFalse(readable("removed"))
    }

    @Test
    fun rejectsMissingNonDirectoryAndUnreadableRoots() {
        assertFalse(readable("mounted", exists = false))
        assertFalse(readable("mounted", directory = false))
        assertFalse(readable("mounted", canRead = false))
    }

    @Test
    fun volumeSnapshotMustStillMatchIdentityAndMountPath() {
        val expected = descriptor("uuid:card-a", "/storage/card-a")
        assertTrue(StorageVolumePolicy.isSameVolume(expected, descriptor("uuid:card-a", "/storage/card-a")))
        assertFalse(StorageVolumePolicy.isSameVolume(expected, descriptor("uuid:card-b", "/storage/card-b")))
        assertFalse(StorageVolumePolicy.isSameVolume(expected, descriptor("uuid:card-a", "/storage/other")))
        assertFalse(
            StorageVolumePolicy.isSameVolume(
                expected,
                descriptor("uuid:card-a", "/storage/card-a", state = "removed"),
            ),
        )
    }

    private fun readable(
        state: String,
        exists: Boolean = true,
        directory: Boolean = true,
        canRead: Boolean = true,
    ) = StorageVolumePolicy.isReadableMountedVolume(state, exists, directory, canRead)

    private fun descriptor(
        identity: String,
        path: String,
        state: String = "mounted",
    ) = StorageVolumeDescriptor(
        identityKey = identity,
        canonicalPath = path,
        uuid = null,
        isPrimary = false,
        isRemovable = true,
        state = state,
        isPersistentIdentity = true,
    )
}
