package com.waizusora.visual.storage

import java.io.RandomAccessFile
import java.nio.file.Path
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking

/**
 * Bounded batch writer used by the synchronous NIO tree visitor.
 * At most BATCH_SIZE images/folders are retained in memory before a Room transaction.
 */
internal class StorageImageIndexWriter(
    private val repository: StorageVolumeRepository,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val images = ArrayList<ImageEntity>(BATCH_SIZE)
    private val folders = LinkedHashMap<String, FolderEntity>()

    fun accept(volume: StorageVolumeDescriptor, path: Path, relativePath: String, scanId: String) {
        val format = ImageFormatDetector.detect(path) ?: return
        val attributes = runCatching { java.nio.file.Files.readAttributes(path, java.nio.file.attribute.BasicFileAttributes::class.java) }.getOrNull() ?: return
        if (!attributes.isRegularFile || attributes.size() <= 0L) return

        val normalized = relativePath.replace('\\', '/').trimStart('/')
        if (normalized.isBlank()) return
        val parent = normalized.substringBeforeLast('/', "")
        val fileName = normalized.substringAfterLast('/')
        val seenAt = now()
        val folderId = stableId(volume.identityKey, parent)
        val imageId = stableId(volume.identityKey, normalized)
        val folderPaths = ArrayList<String>()
        var current = parent
        while (current.isNotEmpty()) {
            folderPaths += current
            current = current.substringBeforeLast('/', "")
        }
        folderPaths.reverse()
        folderPaths.forEach { folderPath ->
            val parentPath = folderPath.substringBeforeLast('/', "").ifEmpty { null }
            val id = stableId(volume.identityKey, folderPath)
            folders[id] = FolderEntity(
                identityKey = id,
                volumeIdentityKey = volume.identityKey,
                relativePath = folderPath,
                name = folderPath.substringAfterLast('/'),
                parentRelativePath = parentPath,
                scanGeneration = scanId,
                lastSeenAtEpochMillis = seenAt,
            )
        }
        // The volume root is represented as the parent of top-level image files.
        if (parent.isEmpty()) {
            folders[folderId] = FolderEntity(folderId, volume.identityKey, "", "", null, scanId, seenAt)
        }
        images += ImageEntity(
            identityKey = imageId,
            volumeIdentityKey = volume.identityKey,
            folderIdentityKey = folderId,
            relativePath = normalized,
            displayName = fileName,
            format = format.name,
            byteSize = attributes.size(),
            modifiedAtEpochMillis = attributes.lastModifiedTime().toMillis(),
            sampledFingerprint = fingerprint(path, attributes.size()),
            scanGeneration = scanId,
            firstSeenAtEpochMillis = seenAt,
            lastSeenAtEpochMillis = seenAt,
            width = null,
            height = null,
        )
        if (images.size >= BATCH_SIZE) flush()
    }

    fun flush() {
        if (images.isEmpty() && folders.isEmpty()) return
        val imageBatch = images.toList()
        val folderBatch = folders.values.toList()
        runBlocking { repository.upsertImageBatch(imageBatch, folderBatch) }
        images.clear()
        folders.clear()
    }

    private fun fingerprint(path: Path, size: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(size.toString().toByteArray(Charsets.UTF_8))
        RandomAccessFile(path.toFile(), "r").use { file ->
            val sampleSize = minOf(SAMPLE_BYTES.toLong(), size).toInt()
            val buffer = ByteArray(sampleSize)
            file.readFully(buffer)
            digest.update(buffer)
            if (size > SAMPLE_BYTES) {
                file.seek((size - SAMPLE_BYTES).coerceAtLeast(0L))
                val tail = ByteArray(SAMPLE_BYTES)
                file.readFully(tail)
                digest.update(tail)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun stableId(volume: String, path: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest("$volume\u0000$path".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val BATCH_SIZE = 128
        private const val SAMPLE_BYTES = 8 * 1024
    }
}
