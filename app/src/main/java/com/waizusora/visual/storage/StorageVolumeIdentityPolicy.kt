package com.waizusora.visual.storage

import java.io.File
import java.util.Locale

/**
 * Produces volume identities without treating a mount path as durable identity.
 *
 * UUIDs are preferred for non-primary volumes. A path fallback is explicitly
 * marked session-scoped because Android does not expose a durable ID for every
 * volume (for example, some UUID-less removable volumes).
 */
internal object StorageVolumeIdentityPolicy {

    data class Identity(
        val key: String,
        val isPersistent: Boolean,
    )

    fun create(
        isPrimary: Boolean,
        uuid: String?,
        canonicalPath: String,
    ): Identity? {
        if (canonicalPath.isBlank()) return null

        if (isPrimary) return Identity(key = PRIMARY_KEY, isPersistent = true)

        val normalizedUuid = uuid
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.lowercase(Locale.ROOT)

        if (normalizedUuid != null) {
            return Identity(key = "uuid:$normalizedUuid", isPersistent = true)
        }

        val canonical = runCatching { File(canonicalPath).canonicalPath }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: return null

        return Identity(
            key = "session-path:$canonical",
            isPersistent = false,
        )
    }

    private const val PRIMARY_KEY = "primary"
}
