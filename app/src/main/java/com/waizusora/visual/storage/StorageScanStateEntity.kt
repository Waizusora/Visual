package com.waizusora.visual.storage

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.PrimaryKey

/**
 * Latest scan attempt for a volume. A new scan replaces this row only after
 * its own generation token is created; stale attempts cannot finish newer work.
 */
@Entity(
    tableName = "storage_scan_states",
    foreignKeys = [
        ForeignKey(
            entity = StorageVolumeEntity::class,
            parentColumns = ["identityKey"],
            childColumns = ["volumeIdentityKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class StorageScanStateEntity(
    @PrimaryKey
    val volumeIdentityKey: String,
    val scanId: String,
    val status: String,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long?,
    val regularFilesVisited: Int,
    val entriesSkipped: Int,
    val inaccessibleEntries: Int,
    val errorCategory: String?,
) {
    companion object {
        const val RUNNING = "running"
        const val COMPLETED = "completed"
        const val INCOMPLETE = "incomplete"
        const val CANCELLED = "cancelled"
        const val FAILED = "failed"
    }
}
