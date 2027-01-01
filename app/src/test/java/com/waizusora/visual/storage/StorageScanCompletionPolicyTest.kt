package com.waizusora.visual.storage

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageScanCompletionPolicyTest {

    @Test
    fun completeOnlyWhenWalkAndPostScanChecksSucceed() {
        assertTrue(
            StorageScanCompletionPolicy.isComplete(
                walkResult = result(),
                hasStorageAccess = true,
                volumeStillAvailable = true,
            ),
        )
    }

    @Test
    fun permissionRevocationMakesScanIncomplete() {
        assertFalse(
            StorageScanCompletionPolicy.isComplete(
                result(),
                hasStorageAccess = false,
                volumeStillAvailable = true,
            ),
        )
    }

    @Test
    fun volumeRemovalMakesScanIncomplete() {
        assertFalse(
            StorageScanCompletionPolicy.isComplete(
                result(),
                hasStorageAccess = true,
                volumeStillAvailable = false,
            ),
        )
    }

    @Test
    fun inaccessibleEntriesAndEarlyTerminationMakeScanIncomplete() {
        assertFalse(
            StorageScanCompletionPolicy.isComplete(
                result(inaccessible = 1),
                hasStorageAccess = true,
                volumeStillAvailable = true,
            ),
        )
        assertFalse(
            StorageScanCompletionPolicy.isComplete(
                result(terminated = true),
                hasStorageAccess = true,
                volumeStillAvailable = true,
            ),
        )
    }

    private fun result(
        inaccessible: Int = 0,
        terminated: Boolean = false,
    ) = StorageTreeWalker.WalkResult(
        regularFilesVisited = 4,
        entriesSkipped = 0,
        inaccessibleEntries = inaccessible,
        terminatedEarly = terminated,
    )
}
