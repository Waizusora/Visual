package com.waizusora.visual.storage

/**
 * Pure path policy for shared-storage traversal.
 *
 * Filesystem access, permission checks, and symlink detection remain the scanner's
 * responsibility. This class only decides whether an already-inspected entry is
 * eligible for traversal/indexing.
 */
internal object StorageScanPolicy {

    fun shouldIncludeEntry(
        relativePath: String,
        isDirectory: Boolean,
        isHidden: Boolean,
        isSymbolicLink: Boolean,
    ): Boolean {
        if (isHidden || isSymbolicLink || relativePath.isBlank()) return false

        val normalized = relativePath.replace('\\', '/')
        if (normalized.startsWith('/') || WINDOWS_DRIVE_PREFIX.containsMatchIn(normalized)) {
            return false
        }

        val segments = normalized.split('/')
        if (segments.any { it.isBlank() || it == "." || it == ".." || it.startsWith('.') }) {
            return false
        }

        // Android/data and Android/obb are excluded, including every descendant.
        if (
            segments.size >= 2 &&
            segments[0] == "Android" &&
            segments[1] in PROTECTED_ANDROID_DIRECTORIES
        ) {
            return false
        }

        // Android/media is intentionally not excluded.
        return isDirectory || segments.isNotEmpty()
    }

    private val WINDOWS_DRIVE_PREFIX = Regex("^[A-Za-z]:")
    private val PROTECTED_ANDROID_DIRECTORIES = setOf("data", "obb")
}
