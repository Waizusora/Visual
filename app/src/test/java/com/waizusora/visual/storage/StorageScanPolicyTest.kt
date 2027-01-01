package com.waizusora.visual.storage

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageScanPolicyTest {

    @Test
    fun includesOrdinaryFilesAndDirectories() {
        assertTrue(entry("Pictures", directory = true))
        assertTrue(entry("Pictures/holiday/photo.jpg"))
    }

    @Test
    fun excludesHiddenEntriesAndHiddenAncestors() {
        assertFalse(entry(".private", directory = true))
        assertFalse(entry(".private/photo.jpg"))
        assertFalse(entry("Pictures/.thumbnails/photo.jpg"))
        assertFalse(entry("Pictures/hidden.jpg", hidden = true))
    }

    @Test
    fun excludesAndroidDataAndObbSubtrees() {
        assertFalse(entry("Android/data", directory = true))
        assertFalse(entry("Android/data/com.example/cache/file.jpg"))
        assertFalse(entry("Android/obb", directory = true))
        assertFalse(entry("Android/obb/com.example/main.obb"))
    }

    @Test
    fun includesAndroidMedia() {
        assertTrue(entry("Android/media", directory = true))
        assertTrue(entry("Android/media/com.example/album/photo.jpg"))
    }

    @Test
    fun excludesSymbolicLinks() {
        assertFalse(entry("Pictures/linked-folder", directory = true, symbolicLink = true))
        assertFalse(entry("Pictures/linked.jpg", symbolicLink = true))
    }

    @Test
    fun rejectsAbsoluteAndTraversalPaths() {
        assertFalse(entry("/Pictures/photo.jpg"))
        assertFalse(entry("C:/Pictures/photo.jpg"))
        assertFalse(entry("Pictures/../private/photo.jpg"))
        assertFalse(entry("Pictures/./photo.jpg"))
    }

    @Test
    fun acceptsWindowsSeparatorsAsRelativeSeparators() {
        assertTrue(entry("Pictures\\holiday\\photo.jpg"))
    }

    private fun entry(
        path: String,
        directory: Boolean = false,
        hidden: Boolean = false,
        symbolicLink: Boolean = false,
    ): Boolean = StorageScanPolicy.shouldIncludeEntry(
        relativePath = path,
        isDirectory = directory,
        isHidden = hidden,
        isSymbolicLink = symbolicLink,
    )
}
