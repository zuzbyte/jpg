package com.example.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure magic-bytes format detector and formatting utilities.
 * Strictly ignores file extensions for format detection (TZ Section 3).
 */
object FormatSignatureDetector {

    fun detect(header: ByteArray, length: Int = header.size): DetectedFormat {
        if (length < 2) return DetectedFormat.UNKNOWN

        // JPEG: FF D8 FF
        if (length >= 3 && u(header[0]) == 0xFF && u(header[1]) == 0xD8 && u(header[2]) == 0xFF) {
            return DetectedFormat.JPEG
        }

        // PNG / APNG: 89 50 4E 47 0D 0A 1A 0A
        if (length >= 8 &&
            u(header[0]) == 0x89 && header[1] == 'P'.code.toByte() &&
            header[2] == 'N'.code.toByte() && header[3] == 'G'.code.toByte() &&
            u(header[4]) == 0x0D && u(header[5]) == 0x0A &&
            u(header[6]) == 0x1A && u(header[7]) == 0x0A
        ) {
            // Check for acTL chunk (APNG) in the available header bytes
            if (containsAscii(header, length, "acTL")) {
                return DetectedFormat.APNG
            }
            return DetectedFormat.PNG
        }

        // GIF: GIF87a or GIF89a
        if (length >= 6 &&
            header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == '8'.code.toByte() &&
            (header[4] == '7'.code.toByte() || header[4] == '9'.code.toByte()) &&
            header[5] == 'a'.code.toByte()
        ) {
            return DetectedFormat.GIF
        }

        // WebP: RIFF....WEBP
        if (length >= 12 &&
            matchesAscii(header, 0, "RIFF") &&
            matchesAscii(header, 8, "WEBP")
        ) {
            return DetectedFormat.WEBP
        }

        // BMP: BM
        if (header[0] == 'B'.code.toByte() && header[1] == 'M'.code.toByte()) {
            return DetectedFormat.BMP
        }

        // PDF: %PDF-
        if (length >= 5 && matchesAscii(header, 0, "%PDF-")) {
            return DetectedFormat.PDF
        }

        // PSD / PSB: 8BPS
        if (length >= 4 && matchesAscii(header, 0, "8BPS")) {
            return DetectedFormat.PSD
        }

        // ICO (00 00 01 00) & CUR (00 00 02 00)
        if (length >= 6 && u(header[0]) == 0x00 && u(header[1]) == 0x00 && u(header[3]) == 0x00) {
            val count = u(header[4]) or (u(header[5]) shl 8)
            if (count in 1..256) {
                if (u(header[2]) == 0x01) return DetectedFormat.ICO
                if (u(header[2]) == 0x02) return DetectedFormat.CUR
            }
        }

        // ISOBMFF containers: ....ftyp<brand> (HEIC, HEIF, AVIF, CR3, JP2, JXL)
        if (length >= 12 && matchesAscii(header, 4, "ftyp")) {
            val brand = String(header, 8, 4, Charsets.US_ASCII)
            val allBrands = if (length >= 32) {
                String(header, 8, minOf(length - 8, 40), Charsets.US_ASCII)
            } else brand
            return when {
                brand in listOf("heic", "heix", "hevc", "hevx") || allBrands.contains("heic") -> DetectedFormat.HEIC
                brand in listOf("mif1", "msf1", "heif") -> DetectedFormat.HEIF
                brand in listOf("avif", "avis") || allBrands.contains("avif") -> DetectedFormat.AVIF
                brand == "crx " -> DetectedFormat.CR3
                brand == "jp2 " || brand == "jpx " -> DetectedFormat.JP2
                brand == "jxl " -> DetectedFormat.JXL
                else -> DetectedFormat.HEIF
            }
        }

        // JPEG 2000 signature box: 00 00 00 0C 6A 50 20 20
        if (length >= 12 &&
            u(header[0]) == 0x00 && u(header[1]) == 0x00 &&
            u(header[2]) == 0x00 && u(header[3]) == 0x0C &&
            u(header[4]) == 0x6A && u(header[5]) == 0x50 &&
            u(header[6]) == 0x20 && u(header[7]) == 0x20
        ) {
            return DetectedFormat.JP2
        }

        // JPEG XL naked codestream: FF 0A or container 00 00 00 0C 4A 58 4C 20
        if ((u(header[0]) == 0xFF && u(header[1]) == 0x0A) ||
            (length >= 12 && u(header[0]) == 0x00 && u(header[1]) == 0x00 &&
                u(header[2]) == 0x00 && u(header[3]) == 0x0C && matchesAscii(header, 4, "JXL "))
        ) {
            return DetectedFormat.JXL
        }

        // Fujifilm RAF: FUJIFILMCCD-RAW
        if (length >= 15 && matchesAscii(header, 0, "FUJIFILMCCD-RAW")) {
            return DetectedFormat.RAF
        }

        // TIFF & TIFF-based Camera RAW (CR2, RW2, ORF, DNG, NEF, ARW)
        if (length >= 4) {
            val isLittleTiff = header[0] == 'I'.code.toByte() && header[1] == 'I'.code.toByte() &&
                u(header[2]) == 0x2A && u(header[3]) == 0x00
            val isBigTiff = header[0] == 'M'.code.toByte() && header[1] == 'M'.code.toByte() &&
                u(header[2]) == 0x00 && u(header[3]) == 0x2A
            val isOrf = header[0] == 'I'.code.toByte() && header[1] == 'I'.code.toByte() &&
                (u(header[2]) == 0x52 || u(header[2]) == 0x53) && u(header[3]) == 0x4F
            val isRw2 = header[0] == 'I'.code.toByte() && header[1] == 'I'.code.toByte() &&
                u(header[2]) == 0x55 && u(header[3]) == 0x00

            if (isOrf) return DetectedFormat.ORF
            if (isRw2) return DetectedFormat.RW2
            if (isLittleTiff || isBigTiff) {
                // Canon CR2 has "CR\x02\x00" at offset 8
                if (length >= 12 && header[8] == 'C'.code.toByte() && header[9] == 'R'.code.toByte()) {
                    return DetectedFormat.CR2
                }
                if (containsAscii(header, length, "DNG") || containsAscii(header, length, "Adobe")) {
                    return DetectedFormat.DNG
                }
                if (containsAscii(header, length, "NIKON")) return DetectedFormat.NEF
                if (containsAscii(header, length, "SONY")) return DetectedFormat.ARW
                return DetectedFormat.TIFF
            }
        }

        // EXR: 76 2F 31 01
        if (length >= 4 && u(header[0]) == 0x76 && u(header[1]) == 0x2F &&
            u(header[2]) == 0x31 && u(header[3]) == 0x01
        ) {
            return DetectedFormat.EXR
        }

        // Radiance HDR: #?RADIANCE or #?RGBE
        if (length >= 6 && (matchesAscii(header, 0, "#?RADI") || matchesAscii(header, 0, "#?RGBE"))) {
            return DetectedFormat.HDR
        }

        // QOI: qoif
        if (length >= 4 && matchesAscii(header, 0, "qoif")) {
            return DetectedFormat.QOI
        }

        // DDS: DDS 
        if (length >= 4 && matchesAscii(header, 0, "DDS ")) {
            return DetectedFormat.DDS
        }

        // Netpbm (PBM/PGM/PPM): P1..P6 followed by whitespace
        if (length >= 3 && header[0] == 'P'.code.toByte() && header[1] in '1'.code.toByte()..'6'.code.toByte()) {
            val c2 = header[2].toInt().toChar()
            if (c2 == '\n' || c2 == '\r' || c2 == ' ' || c2 == '\t') {
                return when (header[1].toInt().toChar()) {
                    '1', '4' -> DetectedFormat.PBM
                    '2', '5' -> DetectedFormat.PGM
                    '3', '6' -> DetectedFormat.PPM
                    else -> DetectedFormat.UNKNOWN
                }
            }
        }

        // SVG (text XML/SVG with optional UTF-8 BOM)
        val textStart = if (length >= 3 && u(header[0]) == 0xEF && u(header[1]) == 0xBB && u(header[2]) == 0xBF) 3 else 0
        val snippet = String(header, textStart, minOf(length - textStart, 512), Charsets.UTF_8)
            .trimStart()
            .lowercase(Locale.ROOT)
        if (snippet.startsWith("<svg") ||
            (snippet.startsWith("<?xml") && snippet.contains("<svg")) ||
            (snippet.startsWith("<!doctype svg"))
        ) {
            return DetectedFormat.SVG
        }

        // TGA heuristic (no fixed magic in header, check valid imageType, colorMapType, dimensions, bpp)
        if (length >= 18) {
            val colorMapType = u(header[1])
            val imageType = u(header[2])
            val width = u(header[12]) or (u(header[13]) shl 8)
            val height = u(header[14]) or (u(header[15]) shl 8)
            val pixelDepth = u(header[16])
            val validType = imageType in listOf(2, 3, 10, 11)
            val validDepth = pixelDepth in listOf(8, 24, 32)
            if (colorMapType == 0 && validType && validDepth && width in 1..16384 && height in 1..16384) {
                return DetectedFormat.TGA
            }
        }

        return DetectedFormat.UNKNOWN
    }

    private fun u(b: Byte): Int = b.toInt() and 0xFF

    private fun matchesAscii(buf: ByteArray, offset: Int, text: String): Boolean {
        if (offset + text.length > buf.size) return false
        for (i in text.indices) {
            if (buf[offset + i] != text[i].code.toByte()) return false
        }
        return true
    }

    private fun containsAscii(buf: ByteArray, length: Int, text: String): Boolean {
        val needle = text.toByteArray(Charsets.US_ASCII)
        val limit = minOf(buf.size, length) - needle.size
        if (limit < 0) return false
        outer@ for (i in 0..limit) {
            for (j in needle.indices) {
                if (buf[i + j] != needle[j]) continue@outer
            }
            return true
        }
        return false
    }

    /**
     * Parses a 1-based page range specification like "1-3,5,7-8" into sorted 0-based indices.
     */
    fun parsePageRange(spec: String, totalPages: Int): List<Int> {
        if (totalPages <= 0) return emptyList()
        val result = linkedSetOf<Int>()
        val parts = spec.split(",", ";", " ").map { it.trim() }.filter { it.isNotEmpty() }
        for (part in parts) {
            if (part.contains("-")) {
                val bounds = part.split("-").mapNotNull { it.trim().toIntOrNull() }
                if (bounds.size == 2) {
                    val start = minOf(bounds[0], bounds[1]).coerceIn(1, totalPages)
                    val end = maxOf(bounds[0], bounds[1]).coerceIn(1, totalPages)
                    for (p in start..end) result.add(p - 1)
                }
            } else {
                part.toIntOrNull()?.let { p ->
                    if (p in 1..totalPages) result.add(p - 1)
                }
            }
        }
        return if (result.isEmpty()) listOf(0) else result.sorted()
    }

    fun buildOutputFilename(
        template: String,
        originalFileName: String,
        detectedFormat: DetectedFormat,
        counter: Int,
        width: Int,
        height: Int,
        quality: Int,
        pageIndexOneBased: Int? = null,
        extension: String = ".jpg"
    ): String {
        val dotIdx = originalFileName.lastIndexOf('.')
        val baseName = if (dotIdx > 0) originalFileName.substring(0, dotIdx) else originalFileName
        val ext = if (dotIdx > 0 && dotIdx < originalFileName.length - 1) {
            originalFileName.substring(dotIdx + 1).lowercase(Locale.ROOT)
        } else {
            detectedFormat.displayName.lowercase(Locale.ROOT)
        }
        val dateStr = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val effectiveTemplate = template.ifBlank { "{name}" }
        var rendered = effectiveTemplate
            .replace("{name}", baseName)
            .replace("{ext}", ext)
            .replace("{n}", String.format(Locale.US, "%03d", counter))
            .replace("{date}", dateStr)
            .replace("{width}", width.toString())
            .replace("{height}", height.toString())
            .replace("{quality}", quality.toString())

        // Sanitize illegal filename characters while preserving Unicode/Cyrillic/Emoji
        rendered = rendered.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        if (rendered.isEmpty()) rendered = "image_$counter"

        val pageSuffix = pageIndexOneBased?.let { String.format(Locale.US, "_p%03d", it) } ?: ""
        val cleanExt = if (extension.startsWith(".")) extension else ".$extension"
        return "$rendered$pageSuffix$cleanExt"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "—"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    fun formatDuration(ms: Long): String {
        if (ms < 1000L) return "${ms} ms"
        val sec = ms / 1000.0
        return if (sec < 60.0) {
            String.format(Locale.US, "%.1f s", sec)
        } else {
            val mins = (ms / 60000L)
            val remSec = (ms % 60000L) / 1000L
            "${mins}m ${remSec}s"
        }
    }
}
