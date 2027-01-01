package com.waizusora.visual.storage

import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

/**
 * Walks one already-authorized storage root without following symbolic links.
 *
 * The caller remains responsible for permission checks, volume discovery, file-signature
 * inspection, and deciding which regular files are supported images.
 */
internal object StorageTreeWalker {

    data class WalkResult(
        val regularFilesVisited: Int,
        val entriesSkipped: Int,
        val inaccessibleEntries: Int,
        val terminatedEarly: Boolean = false,
    )

    fun walk(
        root: Path,
        onRegularFile: (absolutePath: Path, relativePath: String) -> Unit,
        shouldContinue: () -> Boolean = { true },
    ): WalkResult {
        val normalizedRoot = root.toAbsolutePath().normalize()
        require(
            !Files.isSymbolicLink(normalizedRoot) &&
                Files.isDirectory(normalizedRoot, LinkOption.NOFOLLOW_LINKS),
        ) { "Storage root must be an existing, non-symbolic-link directory" }

        var visited = 0
        var skipped = 0
        var inaccessible = 0
        var terminatedEarly = false

        fun canContinue(): Boolean {
            if (shouldContinue()) return true
            terminatedEarly = true
            return false
        }

        Files.walkFileTree(
            normalizedRoot,
            emptySet(),
            Int.MAX_VALUE,
            object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(
                    dir: Path,
                    attrs: BasicFileAttributes,
                ): FileVisitResult {
                    if (!canContinue()) return FileVisitResult.TERMINATE
                    if (dir == normalizedRoot) return FileVisitResult.CONTINUE

                    val relative = normalizedRoot.relativize(dir).toString()
                    val hidden = isHiddenSafely(dir)
                    if (!StorageScanPolicy.shouldIncludeEntry(relative, hidden, attrs.isSymbolicLink)) {
                        skipped++
                        return FileVisitResult.SKIP_SUBTREE
                    }
                    return FileVisitResult.CONTINUE
                }

                override fun visitFile(
                    file: Path,
                    attrs: BasicFileAttributes,
                ): FileVisitResult {
                    if (!canContinue()) return FileVisitResult.TERMINATE
                    val relative = normalizedRoot.relativize(file).toString()
                    val hidden = isHiddenSafely(file)
                    if (!attrs.isRegularFile ||
                        !StorageScanPolicy.shouldIncludeEntry(relative, hidden, attrs.isSymbolicLink)
                    ) {
                        skipped++
                        return FileVisitResult.CONTINUE
                    }

                    visited++
                    onRegularFile(file, relative)
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                    inaccessible++
                    return FileVisitResult.CONTINUE
                }

                override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                    if (exc != null) inaccessible++
                    return FileVisitResult.CONTINUE
                }
            },
        )

        return WalkResult(
            regularFilesVisited = visited,
            entriesSkipped = skipped,
            inaccessibleEntries = inaccessible,
            terminatedEarly = terminatedEarly,
        )
    }

    private fun isHiddenSafely(path: Path): Boolean =
        try {
            Files.isHidden(path)
        } catch (_: IOException) {
            // Fail closed: an entry whose hidden status cannot be determined is excluded.
            true
        }
}
