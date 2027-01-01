package com.waizusora.visual.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageVolumeEntityTest {

    @Test
    fun mappingPreservesFirstSeenAndLastSuccessfulScan() {
        val previous = StorageVolumeEntity(
            identityKey = "uuid:card",
            canonicalPath = "/storage/old",
            uuid = "card",
            isPrimary = false,
            isRemovable = true,
            isPersistentIdentity = true,
            lastKnownState = "mounted",
            isAvailable = true,
            firstSeenAtEpochMillis = 100L,
            lastSeenAtEpochMillis = 200L,
            lastSuccessfulScanAtEpochMillis = 150L,
        )
        val updated = StorageVolumeEntity.from(
            descriptor = descriptor(path = "/storage/new"),
            nowEpochMillis = 300L,
            previous = previous,
        )

        assertEquals(100L, updated.firstSeenAtEpochMillis)
        assertEquals(300L, updated.lastSeenAtEpochMillis)
        assertEquals(150L, updated.lastSuccessfulScanAtEpochMillis)
        assertEquals("/storage/new", updated.canonicalPath)
    }

    @Test
    fun newVolumeStartsWithNoSuccessfulScanTimestamp() {
        val entity = StorageVolumeEntity.from(
            descriptor = descriptor(),
            nowEpochMillis = 500L,
        )

        assertEquals(500L, entity.firstSeenAtEpochMillis)
        assertEquals(500L, entity.lastSeenAtEpochMillis)
        assertTrue(entity.lastSuccessfulScanAtEpochMillis == null)
    }

    private fun descriptor(path: String = "/storage/card") = StorageVolumeDescriptor(
        identityKey = "uuid:card",
        canonicalPath = path,
        uuid = "card",
        isPrimary = false,
        isRemovable = true,
        state = "mounted",
        isPersistentIdentity = true,
    )
}
