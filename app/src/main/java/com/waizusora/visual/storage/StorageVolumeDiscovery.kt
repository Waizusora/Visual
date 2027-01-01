package com.waizusora.visual.storage

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import java.io.File

/**
 * Discovers currently readable shared-storage volumes through StorageManager.
 *
 * Discovery is permission-gated and returns immutable snapshots. Call
 * [isStillAvailable] immediately before starting work and revalidate again
 * when opening a file, because removable volumes can disappear at any time.
 */
internal object StorageVolumeDiscovery {

    enum class Status {
        ACCESS_REQUIRED,
        READY,
        NO_READABLE_VOLUMES,
    }

    data class Result(
        val status: Status,
        val volumes: List<StorageVolumeDescriptor>,
        val unavailableVolumeCount: Int,
    )

    fun discover(context: Context): Result {
        if (!AllFilesAccessManager.hasAccess()) {
            return Result(
                status = Status.ACCESS_REQUIRED,
                volumes = emptyList(),
                unavailableVolumeCount = 0,
            )
        }

        val storageManager = context.getSystemService(StorageManager::class.java)
            ?: return Result(
                status = Status.NO_READABLE_VOLUMES,
                volumes = emptyList(),
                unavailableVolumeCount = 0,
            )

        var unavailable = 0
        val descriptors = storageManager.storageVolumes.mapNotNull { volume ->
            runCatching { describe(context, volume) }
                .getOrNull()
                .also { if (it == null) unavailable++ }
        }.distinctBy { it.identityKey to it.canonicalPath }

        return Result(
            status = if (descriptors.isEmpty()) {
                Status.NO_READABLE_VOLUMES
            } else {
                Status.READY
            },
            volumes = descriptors,
            unavailableVolumeCount = unavailable,
        )
    }

    /**
     * Re-discovers current volumes rather than trusting a stale StorageVolume
     * instance or a previously valid mount path.
     */
    fun isStillAvailable(
        context: Context,
        expected: StorageVolumeDescriptor,
    ): Boolean {
        val current = discover(context)
        return current.volumes.any { StorageVolumePolicy.isSameVolume(expected, it) }
    }

    private fun describe(
        context: Context,
        volume: StorageVolume,
    ): StorageVolumeDescriptor? {
        val directory = volume.directory ?: return null
        val canonicalPath = directory.canonicalPath
        val state = volume.state

        if (
            !StorageVolumePolicy.isReadableMountedVolume(
                state = state,
                directoryExists = directory.exists(),
                isDirectory = directory.isDirectory,
                canRead = directory.canRead(),
            )
        ) {
            return null
        }

        // Reject a symlink mount root; traversal must begin at a real directory.
        if (File(canonicalPath).canonicalFile != directory.absoluteFile.normalizePath()) {
            return null
        }

        val identity = StorageVolumeIdentityPolicy.create(
            isPrimary = volume.isPrimary,
            uuid = volume.uuid,
            canonicalPath = canonicalPath,
        ) ?: return null

        return StorageVolumeDescriptor(
            identityKey = identity.key,
            canonicalPath = canonicalPath,
            uuid = volume.uuid,
            isPrimary = volume.isPrimary,
            isRemovable = volume.isRemovable,
            state = state,
            isPersistentIdentity = identity.isPersistent,
        )
    }

    private fun File.normalizePath(): File =
        runCatching { canonicalFile }.getOrDefault(absoluteFile)
}
