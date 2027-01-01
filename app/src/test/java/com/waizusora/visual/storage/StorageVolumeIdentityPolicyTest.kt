package com.waizusora.visual.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageVolumeIdentityPolicyTest {

    @Test
    fun primaryVolumeUsesStablePrimaryIdentity() {
        val identity = StorageVolumeIdentityPolicy.create(
            isPrimary = true,
            uuid = null,
            canonicalPath = "/storage/emulated/0",
        )

        assertEquals("primary", identity?.key)
        assertTrue(identity?.isPersistent == true)
    }

    @Test
    fun uuidBackedVolumeUsesNormalizedUuid() {
        val identity = StorageVolumeIdentityPolicy.create(
            isPrimary = false,
            uuid = "ABCD-1234",
            canonicalPath = "/storage/ABCD-1234",
        )

        assertEquals("uuid:abcd-1234", identity?.key)
        assertTrue(identity?.isPersistent == true)
    }

    @Test
    fun uuidlessVolumeUsesExplicitlySessionScopedPathIdentity() {
        val identity = StorageVolumeIdentityPolicy.create(
            isPrimary = false,
            uuid = null,
            canonicalPath = "/storage/1234-5678",
        )

        assertEquals("session-path:/storage/1234-5678", identity?.key)
        assertFalse(identity?.isPersistent == true)
    }

    @Test
    fun blankPathCannotProduceIdentity() {
        assertNull(
            StorageVolumeIdentityPolicy.create(
                isPrimary = false,
                uuid = "ABCD",
                canonicalPath = " ",
            ),
        )
    }
}
