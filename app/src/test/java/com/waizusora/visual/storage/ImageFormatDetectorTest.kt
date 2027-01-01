package com.waizusora.visual.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageFormatDetectorTest {
    @Test fun detectsCommonRasterSignaturesWithoutExtensions() {
        assertEquals(ImageFormatDetector.Format.JPEG, ImageFormatDetector.detect(byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0)))
        assertEquals(ImageFormatDetector.Format.PNG, ImageFormatDetector.detect(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)))
        assertEquals(ImageFormatDetector.Format.GIF, ImageFormatDetector.detect("GIF89a".toByteArray()))
        assertEquals(ImageFormatDetector.Format.WEBP, ImageFormatDetector.detect("RIFF0000WEBP".toByteArray()))
        assertEquals(ImageFormatDetector.Format.BMP, ImageFormatDetector.detect("BM".toByteArray()))
        assertEquals(ImageFormatDetector.Format.TIFF, ImageFormatDetector.detect(byteArrayOf(0x49, 0x49, 0x2a, 0)))
    }

    @Test fun detectsModernAndVectorFormats() {
        assertEquals(ImageFormatDetector.Format.AVIF, ImageFormatDetector.detect("0000ftypavif".toByteArray()))
        assertEquals(ImageFormatDetector.Format.HEIF, ImageFormatDetector.detect("0000ftypheic".toByteArray()))
        assertEquals(ImageFormatDetector.Format.JPEG_XL, ImageFormatDetector.detect(byteArrayOf(0xff.toByte(), 0x0a)))
        assertEquals(ImageFormatDetector.Format.SVG, ImageFormatDetector.detect("<?xml version=\"1.0\"?><svg viewBox=\"0 0 1 1\">".toByteArray()))
    }

    @Test fun rejectsUnknownAndTruncatedHeaders() {
        assertNull(ImageFormatDetector.detect(byteArrayOf()))
        assertNull(ImageFormatDetector.detect("not an image".toByteArray()))
        assertNull(ImageFormatDetector.detect("RIFF".toByteArray()))
    }
}
