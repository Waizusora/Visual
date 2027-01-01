package com.waizusora.visual.storage

import android.content.Context
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Process-scoped bounded worker queue. Queue overflow is intentionally non-fatal:
 * unprocessed rows remain incomplete and are reconsidered on the next storage scan.
 */
internal class MetadataExtractionQueue private constructor(
    private val context: Context,
    private val repository: StorageVolumeRepository,
) {
    private data class Work(
        val volume: StorageVolumeDescriptor,
        val image: ImageEntity,
    )

    private val channel = Channel<Work>(capacity = QUEUE_CAPACITY)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val extractor = ImageMetadataNativeExtractor(repository)

    init {
        repeat(WORKER_COUNT) {
            scope.launch {
                for (work in channel) process(work)
            }
        }
    }

    fun enqueue(volume: StorageVolumeDescriptor, images: List<ImageEntity>) {
        images.forEach { image -> channel.trySend(Work(volume, image)) }
    }

    private suspend fun process(work: Work) {
        if (!AllFilesAccessManager.hasAccess()) return
        if (!StorageVolumeDiscovery.isStillAvailable(context, work.volume)) return

        val root = Path.of(work.volume.canonicalPath).toAbsolutePath().normalize()
        val path = root.resolve(work.image.relativePath).normalize()
        if (!path.startsWith(root) || Files.isSymbolicLink(path)) return

        try {
            val attributes = Files.readAttributes(
                path,
                java.nio.file.attribute.BasicFileAttributes::class.java,
                LinkOption.NOFOLLOW_LINKS,
            )
            if (!attributes.isRegularFile ||
                attributes.size() != work.image.byteSize ||
                attributes.lastModifiedTime().toMillis() != work.image.modifiedAtEpochMillis
            ) return

            FileInputStream(path.toFile()).use { input ->
                if (!AllFilesAccessManager.hasAccess() ||
                    !StorageVolumeDiscovery.isStillAvailable(context, work.volume)
                ) return
                extractor.extractAndPersist(work.image.identityKey, input.fd)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Failure state is persisted by the extractor; inaccessible/removed files
            // are left retryable on the next scan without affecting scan completion.
        }
    }

    companion object {
        private const val QUEUE_CAPACITY = 256
        private const val WORKER_COUNT = 2

        @Volatile
        private var instance: MetadataExtractionQueue? = null

        fun getInstance(context: Context, repository: StorageVolumeRepository): MetadataExtractionQueue =
            instance ?: synchronized(this) {
                instance ?: MetadataExtractionQueue(context.applicationContext, repository).also {
                    instance = it
                }
            }
    }
}
