package com.waizusora.visual.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class StorageAccessPolicyTest {

    @Test
    fun apiLevelsBelowAndroid11AreUnsupportedWithoutLegacyFallback() {
        assertEquals(
            StorageAccessPolicy.State.UNSUPPORTED_API,
            StorageAccessPolicy.evaluate(apiLevel = 26, hasAllFilesAccess = false),
        )
        assertEquals(
            StorageAccessPolicy.State.UNSUPPORTED_API,
            StorageAccessPolicy.evaluate(apiLevel = 29, hasAllFilesAccess = true),
        )
    }

    @Test
    fun android11AndNewerRequireAllFilesAccessWhenNotGranted() {
        assertEquals(
            StorageAccessPolicy.State.REQUEST_REQUIRED,
            StorageAccessPolicy.evaluate(apiLevel = 30, hasAllFilesAccess = false),
        )
        assertEquals(
            StorageAccessPolicy.State.REQUEST_REQUIRED,
            StorageAccessPolicy.evaluate(apiLevel = 36, hasAllFilesAccess = false),
        )
    }

    @Test
    fun android11AndNewerAreGrantedOnlyWhenAllFilesAccessIsGranted() {
        assertEquals(
            StorageAccessPolicy.State.GRANTED,
            StorageAccessPolicy.evaluate(apiLevel = 30, hasAllFilesAccess = true),
        )
        assertEquals(
            StorageAccessPolicy.State.GRANTED,
            StorageAccessPolicy.evaluate(apiLevel = 36, hasAllFilesAccess = true),
        )
    }

    @Test
    fun rejectsInvalidApiLevel() {
        assertThrows(IllegalArgumentException::class.java) {
            StorageAccessPolicy.evaluate(apiLevel = 0, hasAllFilesAccess = true)
        }
    }
}
