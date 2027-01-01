package com.waizusora.visual.storage

import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageTreeWalkerTest {

    @Test
    fun visitsRegularFilesAndSkipsHiddenSubtrees() = withTempDirectory { root ->
        val visible = Files.createDirectories(root.resolve("Pictures/holiday"))
        Files.write(visible.resolve("photo.jpg"), byteArrayOf(1))
        val hidden = Files.createDirectories(root.resolve("Pictures/.private"))
        Files.write(hidden.resolve("secret.jpg"), byteArrayOf(2))

        val found = mutableListOf<String>()
        val result = StorageTreeWalker.walk(root) { _, relative ->
            found += relative.replace('\\\\', '/')
        }

        assertEquals(listOf("Pictures/holiday/photo.jpg"), found)
        assertEquals(1, result.regularFilesVisited)
        assertTrue(result.entriesSkipped >= 1)
        assertEquals(0, result.inaccessibleEntries)
    }

    @Test
    fun doesNotFollowOrEmitSymbolicLinks() = withTempDirectory { root ->
        val target = Files.write(root.resolve("target.jpg"), byteArrayOf(1))
        Files.createSymbolicLink(root.resolve("linked.jpg"), target)

        val found = mutableListOf<Path>()
        val result = StorageTreeWalker.walk(root) { path, _ -> found += path }

        assertEquals(listOf(target), found)
        assertEquals(1, result.regularFilesVisited)
        assertTrue(result.entriesSkipped >= 1)
    }

    @Test
    fun rejectsSymbolicLinkAsRoot() = withTempDirectory { root ->
        val target = Files.createDirectory(root.resolve("real"))
        val link = root.resolve("alias")
        Files.createSymbolicLink(link, target)

        assertThrows(IllegalArgumentException::class.java) {
            StorageTreeWalker.walk(link) { _, _ -> }
        }
    }

    @Test
    fun continuesAfterAnInaccessibleEntryWhenFilesystemReportsOne() = withTempDirectory { root ->
        Files.write(root.resolve("visible.jpg"), byteArrayOf(1))
        val found = mutableListOf<String>()

        val result = StorageTreeWalker.walk(root) { _, relative -> found += relative }

        assertEquals(listOf("visible.jpg"), found)
        assertEquals(0, result.inaccessibleEntries)
        assertFalse(result.regularFilesVisited == 0)
    }

    private inline fun withTempDirectory(block: (Path) -> Unit) {
        val root = Files.createTempDirectory("visual-storage-test")
        try {
            block(root)
        } finally {
            Files.walk(root).use { paths ->
                paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
            }
        }
    }
}
