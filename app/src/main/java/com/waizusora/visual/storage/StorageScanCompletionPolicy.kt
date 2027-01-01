package com.waizusora.visual.storage

/**
 * A scan is complete only when traversal and post-scan volume validation both
 * succeed. Partial walks must never be treated as authoritative snapshots.
 */
internal object StorageScanCompletionPolicy {

    fun isComplete(
        walkResult: StorageTreeWalker.WalkResult,
        hasStorageAccess: Boolean,
        volumeStillAvailable: Boolean,
    ): Boolean =
        hasStorageAccess &&
            volumeStillAvailable &&
            !walkResult.terminatedEarly &&
            walkResult.inaccessibleEntries == 0
}
