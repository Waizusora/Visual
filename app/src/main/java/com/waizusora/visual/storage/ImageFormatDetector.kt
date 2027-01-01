package com.waizusora.visual.storage

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption

/** Bounded header-only image type detection. File extensions are never consulted. */
internal object ImageFormatDetector {
    enum class Format {
        JPEG, PNG, GIF, WEBP, BMP, TIFF, HEIF, AVIF, JPEG_XL, SVG, PHOTOSHOP, ICO, FUJIFILM_RAW, OLYMPUS_RAW, PANASONIC_RAW, CANON_RAW
    }

    fun detect(path: Path): Format? {
        val header = ByteArray(4096)
        val count = Files.newByteChannel(path, StandardOpenOption.READ).use { channel ->
            val buffer = java.nio.ByteBuffer.wrap(header)
            var total = 0
            while (buffer.hasRemaining()) {
                val read = channel.read(buffer)
                if (read <= 0) break
                total += read
            }
            total
        }
        if (count <= 0) return null
        return detect(header.copyOf(count))
    }

    fun detect(header: ByteArray): Format? {
        fun ascii(offset: Int, length: Int): String? {
            if (offset < 0 || offset + length > header.size) return null
            return header.copyOfRange(offset, offset + length).toString(Charsets.US_ASCII)
        }
        fun starts(vararg bytes: Int): Boolean =
            header.size >= bytes.size && bytes.indices.all { (header[it].toInt() and 0xff) == bytes[it] }

        if (starts(0xff, 0xd8, 0xff)) return Format.JPEG
        if (starts(0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)) return Format.PNG
        if (ascii(0, 6) in setOf("GIF87a", "GIF89a")) return Format.GIF
        if (ascii(0, 4) == "RIFF" && ascii(8, 4) == "WEBP") return Format.WEBP
        if (ascii(0, 2) == "BM") return Format.BMP
        if (starts(0x00, 0x00, 0x01, 0x00)) return Format.ICO
        if (starts(0x8b, 0x50, 0x53)) return Format.PHOTOSHOP
        if (ascii(0, 16) == "FUJIFILMCCD-RAW ") return Format.FUJIFILM_RAW
        if (ascii(0, 4) in setOf("IIRO", "MMOR")) return Format.OLYMPUS_RAW
        if (ascii(0, 4) == "IIU\u0000") return Format.PANASONIC_RAW
        if (header.size >= 12 && ascii(0, 2) in setOf("II", "MM") && ascii(8, 4) == "CR\u0002\u0000") return Format.CANON_RAW
        if (ascii(4, 4) == "ftyp") {
            val brand = ascii(8, 4)
            if (brand == "crx ") return Format.CANON_RAW
            if (brand in setOf("avif", "avis")) return Format.AVIF
            if (brand in setOf("heic", "heix", "hevc", "hevx", "mif1", "msf1")) return Format.HEIF
        }
        if (starts(0xff, 0x0a)) return Format.JPEG_XL
        if (starts(0x00, 0x00, 0x00, 0x0c) && ascii(4, 4) == "JXL ") return Format.JPEG_XL

        var svgPrefix = header.toString(Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        while (true) {
            svgPrefix = when {
                svgPrefix.startsWith("<?xml", ignoreCase = true) -> svgPrefix.substringAfter("?>", "")
                svgPrefix.startsWith("<!--") -> svgPrefix.substringAfter("-->", "")
                else -> break
            }.trimStart()
        }
        if (svgPrefix.startsWith("<svg", ignoreCase = true)) return Format.SVG

        if (starts(0x49, 0x49, 0x2a, 0x00) || starts(0x4d, 0x4d, 0x00, 0x2a)) return Format.TIFF
        return null
    }
}
