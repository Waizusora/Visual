package com.waizusora.visual.storage

import android.content.Context
import java.nio.file.Path
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Coordinates volume discovery, Room persistence, and filesystem traversal.
 *
 * Regular files are inspected by the bounded image index writer before the optional
 * observer callback. Only recognized image signatures are persisted.
 */
internal class StorageScanCoordinator(
    context: Context,
    private val repository: StorageVolumeRepository,
    private val nowEpochMillis: () -> Long = System::currentTimeMillis,
) {
    private val appContext = context.applicationContext
    private val scanMutex = PROCESS_SCAN_MUTEX

    enum class OutcomeStatus {
        COMPLETED,
        INCOMPLETE,
        UNAVAILABLE,
        FAILED,
        CANCELLED,
    }

    data class VolumeOutcome(
        val identityKey: String,
        val status: OutcomeStatus,
        val regularFilesVisited: Int,
        val entriesSkipped: Int,
        val inaccessibleEntries: Int,
    )

    data class BatchResult(
        val discoveryStatus: StorageVolumeDiscovery.Status,
        val outcomes: List<VolumeOutcome>,
    )

    suspend fun scan(
        onRegularFile: (volume: StorageVolumeDescriptor, absolutePath: Path, relativePath: String) -> Unit = { _, _, _ -> },
    ): BatchResult = scanMutex.withLock {
        withContext(Dispatchers.IO) {
        val discovery = StorageVolumeDiscovery.discover(appContext)
        repository.synchronizeDiscovery(discovery, nowEpochMillis())

        if (discovery.status != StorageVolumeDiscovery.Status.READY) {
            return@withContext BatchResult(
                discoveryStatus = discovery.status,
                outcomes = emptyList(),
            )
        }

        val scanJob = currentCoroutineContext()[Job]
        val outcomes = mutableListOf<VolumeOutcome>()

        for (volume in discovery.volumes) {
            currentCoroutineContext().ensureActive()

            val accessBeforeScan = AllFilesAccessManager.hasAccess()
            val availableBeforeScan = accessBeforeScan &&
                StorageVolumeDiscovery.isStillAvailable(appContext, volume)
            if (!availableBeforeScan) {
                repository.markUnavailable(
                    identityKey = volume.identityKey,
                    nowEpochMillis = nowEpochMillis(),
                    reason = if (accessBeforeScan) "unavailable" else "permission_required",
                )
                outcomes += VolumeOutcome(
                    identityKey = volume.identityKey,
                    status = OutcomeStatus.UNAVAILABLE,
                    regularFilesVisited = 0,
                    entriesSkipped = 0,
                    inaccessibleEntries = 0,
                )
                continue
            }

            val scanId = UUID.randomUUID().toString()
            val startedAt = nowEpochMillis()
            repository.beginScan(volume, scanId, startedAt)

            var walkResult = emptyWalkResult()
            var emittedFiles = 0
            val imageIndexer = StorageImageIndexWriter(repository, nowEpochMillis)

            try {
                val root = Path.of(volume.canonicalPath)
                walkResult = StorageTreeWalker.walk(
                    root = root,
                    onRegularFile = { absolutePath, relativePath ->
                        emittedFiles++
                        imageIndexer.accept(volume, absolutePath, relativePath, scanId)
                        onRegularFile(volume, absolutePath, relativePath)
                    },
                    shouldContinue = {
                        scanJob?.isActive != false &&
                            AllFilesAccessManager.hasAccess() &&
                            root.toFile().isDirectory &&
                            root.toFile().canRead()
                    },
                )

                imageIndexer.flush()
                currentCoroutineContext().ensureActive()
                val accessStillGranted = AllFilesAccessManager.hasAccess()
                val volumeStillAvailable = accessStillGranted &&
                    StorageVolumeDiscovery.isStillAvailable(appContext, volume)
                val completed = StorageScanCompletionPolicy.isComplete(
                    walkResult = walkResult,
                    hasStorageAccess = accessStillGranted,
                    volumeStillAvailable = volumeStillAvailable,
                )
                val status = if (completed) {
                    StorageScanStateEntity.COMPLETED
                } else {
                    StorageScanStateEntity.INCOMPLETE
                }
                val errorCategory = when {
                    completed -> null
                    !accessStillGranted -> "permission_revoked"
                    !volumeStillAvailable -> "volume_unavailable"
                    walkResult.inaccessibleEntries > 0 -> "inaccessible_entries"
                    else -> "traversal_terminated"
                }

                if (completed) {
                    repository.pruneStaleImageIndex(volume.identityKey, scanId)
                }
                repository.finishScan(
                    volume = volume,
                    scanId = scanId,
                    status = status,
                    finishedAtEpochMillis = nowEpochMillis(),
                    walkResult = walkResult,
                    errorCategory = errorCategory,
                )
                if (!accessStillGranted) {
                    repository.markUnavailable(
                        identityKey = volume.identityKey,
                        nowEpochMillis = nowEpochMillis(),
                        reason = "permission_required",
                    )
                } else if (!volumeStillAvailable) {
                    repository.markUnavailable(volume.identityKey, nowEpochMillis())
                }

                outcomes += VolumeOutcome(
                    identityKey = volume.identityKey,
                    status = if (completed) OutcomeStatus.COMPLETED else OutcomeStatus.INCOMPLETE,
                    regularFilesVisited = walkResult.regularFilesVisited,
                    entriesSkipped = walkResult.entriesSkipped,
                    inaccessibleEntries = walkResult.inaccessibleEntries,
                )
            } catch (cancelled: CancellationException) {
                runCatching { imageIndexer.flush() }
                finishWithoutCancellation(
                    volume = volume,
                    scanId = scanId,
                    status = StorageScanStateEntity.CANCELLED,
                    walkResult = walkResult.copy(
                        regularFilesVisited = maxOf(walkResult.regularFilesVisited, emittedFiles),
                    ),
                    errorCategory = "cancelled",
                )
                throw cancelled
            } catch (_: Exception) {
                runCatching { imageIndexer.flush() }
                val accessStillGranted = AllFilesAccessManager.hasAccess()
                val volumeStillAvailable = accessStillGranted &&
                    StorageVolumeDiscovery.isStillAvailable(appContext, volume)
                val failedWalk = walkResult.copy(
                    regularFilesVisited = maxOf(walkResult.regularFilesVisited, emittedFiles),
                )
                finishWithoutCancellation(
                    volume = volume,
                    scanId = scanId,
                    status = if (volumeStillAvailable) {
                        StorageScanStateEntity.FAILED
                    } else {
                        StorageScanStateEntity.INCOMPLETE
                    },
                    walkResult = failedWalk,
                    errorCategory = when {
                        !accessStillGranted -> "permission_revoked"
                        !volumeStillAvailable -> "volume_unavailable"
                        else -> "filesystem_or_callback_error"
                    },
                )
                if (!accessStillGranted) {
                    repository.markUnavailable(
                        identityKey = volume.identityKey,
                        nowEpochMillis = nowEpochMillis(),
                        reason = "permission_required",
                    )
                } else if (!volumeStillAvailable) {
                    repository.markUnavailable(volume.identityKey, nowEpochMillis())
                }
                outcomes += VolumeOutcome(
                    identityKey = volume.identityKey,
                    status = if (volumeStillAvailable) OutcomeStatus.FAILED else OutcomeStatus.UNAVAILABLE,
                    regularFilesVisited = failedWalk.regularFilesVisited,
                    entriesSkipped = failedWalk.entriesSkipped,
                    inaccessibleEntries = failedWalk.inaccessibleEntries,
                )
            }
        }

        BatchResult(
            discoveryStatus = discovery.status,
            outcomes = outcomes,
        )
        }
    }

    private suspend fun finishWithoutCancellation(
        volume: StorageVolumeDescriptor,
        scanId: String,
        status: String,
        walkResult: StorageTreeWalker.WalkResult,
        errorCategory: String,
    ) {
        withContext(NonCancellable) {
            runCatching {
                repository.finishScan(
                    volume = volume,
                    scanId = scanId,
                    status = status,
                    finishedAtEpochMillis = nowEpochMillis(),
                    walkResult = walkResult,
                    errorCategory = errorCategory,
                )
            }
        }
    }

    companion object {
        private val PROCESS_SCAN_MUTEX = Mutex()

        fun create(context: Context): StorageScanCoordinator {
            val database = VisualDatabase.getInstance(context)
            return StorageScanCoordinator(
                context = context,
                repository = StorageVolumeRepository(database.storageIndexDao()),
            )
        }
    }

    private fun emptyWalkResult() = StorageTreeWalker.WalkResult(
        regularFilesVisited = 0,
        entriesSkipped = 0,
        inaccessibleEntries = 0,
        terminatedEarly = false,
    )
}
