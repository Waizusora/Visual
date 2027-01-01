package com.waizusora.visual.storage

import android.content.Context
import java.nio.file.Path
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Coordinates volume discovery, persistent indexing, and independent metadata workers. */
internal class StorageScanCoordinator(
    context: Context,
    private val repository: StorageVolumeRepository,
    private val nowEpochMillis: () -> Long = System::currentTimeMillis,
) {
    private val appContext = context.applicationContext
    private val scanMutex = PROCESS_SCAN_MUTEX
    private val metadataQueue = MetadataExtractionQueue.getInstance(appContext, repository)

    enum class OutcomeStatus { COMPLETED, INCOMPLETE, UNAVAILABLE, FAILED, CANCELLED }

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
                return@withContext BatchResult(discovery.status, emptyList())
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
                        volume.identityKey,
                        nowEpochMillis(),
                        if (accessBeforeScan) "unavailable" else "permission_required",
                    )
                    outcomes += VolumeOutcome(
                        volume.identityKey, OutcomeStatus.UNAVAILABLE, 0, 0, 0,
                    )
                    continue
                }

                val scanId = UUID.randomUUID().toString()
                repository.beginScan(volume, scanId, nowEpochMillis())
                var walkResult = emptyWalkResult()
                var emittedFiles = 0
                val imageIndexer = StorageImageIndexWriter(
                    repository = repository,
                    now = nowEpochMillis,
                    onMetadataCandidates = { candidates -> metadataQueue.enqueue(volume, candidates) },
                )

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
                        walkResult, accessStillGranted, volumeStillAvailable,
                    )
                    val status = if (completed) StorageScanStateEntity.COMPLETED else StorageScanStateEntity.INCOMPLETE
                    val errorCategory = when {
                        completed -> null
                        !accessStillGranted -> "permission_revoked"
                        !volumeStillAvailable -> "volume_unavailable"
                        walkResult.inaccessibleEntries > 0 -> "inaccessible_entries"
                        else -> "traversal_terminated"
                    }
                    if (completed) repository.pruneStaleImageIndex(volume.identityKey, scanId)
                    repository.finishScan(
                        volume, scanId, status, nowEpochMillis(), walkResult, errorCategory,
                    )
                    if (!accessStillGranted) {
                        repository.markUnavailable(volume.identityKey, nowEpochMillis(), "permission_required")
                    } else if (!volumeStillAvailable) {
                        repository.markUnavailable(volume.identityKey, nowEpochMillis())
                    }
                    outcomes += VolumeOutcome(
                        volume.identityKey,
                        if (completed) OutcomeStatus.COMPLETED else OutcomeStatus.INCOMPLETE,
                        walkResult.regularFilesVisited,
                        walkResult.entriesSkipped,
                        walkResult.inaccessibleEntries,
                    )
                } catch (cancelled: CancellationException) {
                    runCatching { imageIndexer.flush() }
                    finishWithoutCancellation(
                        volume, scanId, StorageScanStateEntity.CANCELLED,
                        walkResult.copy(regularFilesVisited = maxOf(walkResult.regularFilesVisited, emittedFiles)),
                        "cancelled",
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
                        volume,
                        scanId,
                        if (volumeStillAvailable) StorageScanStateEntity.FAILED else StorageScanStateEntity.INCOMPLETE,
                        failedWalk,
                        if (!accessStillGranted) "permission_revoked"
                        else if (!volumeStillAvailable) "volume_unavailable"
                        else "filesystem_or_callback_error",
                    )
                    if (!accessStillGranted) {
                        repository.markUnavailable(volume.identityKey, nowEpochMillis(), "permission_required")
                    } else if (!volumeStillAvailable) {
                        repository.markUnavailable(volume.identityKey, nowEpochMillis())
                    }
                    outcomes += VolumeOutcome(
                        volume.identityKey,
                        if (volumeStillAvailable) OutcomeStatus.FAILED else OutcomeStatus.UNAVAILABLE,
                        failedWalk.regularFilesVisited,
                        failedWalk.entriesSkipped,
                        failedWalk.inaccessibleEntries,
                    )
                }
            }
            BatchResult(discovery.status, outcomes)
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
                repository.finishScan(volume, scanId, status, nowEpochMillis(), walkResult, errorCategory)
            }
        }
    }

    companion object {
        private val PROCESS_SCAN_MUTEX = Mutex()

        fun create(context: Context): StorageScanCoordinator {
            val database = VisualDatabase.getInstance(context)
            return StorageScanCoordinator(
                context,
                StorageVolumeRepository(database.storageIndexDao()),
            )
        }
    }

    private fun emptyWalkResult() = StorageTreeWalker.WalkResult(0, 0, 0, false)
}
