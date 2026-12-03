package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.caverock.androidsvg.SVG
import com.caverock.androidsvg.SVGExternalFileResolver
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class PasswordProtectedPdfException : Exception("PDF is password-protected")

/**
 * Specialized offline decoders for SVG (sandboxed), multi-page PDF, ICO/CUR (largest entry),
 * Netpbm (PPM/PGM/PBM), TGA, and PSD flattened composites.
 */
object CustomFormatDecoders {

    private val strictNoExternalResolver = object : SVGExternalFileResolver() {
        override fun resolveImage(filename: String?): Bitmap? = null
        override fun resolveFont(fontFamily: String?, fontWeight: Int, fontStyle: String?): android.graphics.Typeface? = null
        override fun isFormatSupported(mimeType: String?): Boolean = false
    }

    /**
     * Sandboxed SVG rasterizer: strips <script> tags and blocks all external URL/file:// fetches (TZ 6.4).
     */
    fun decodeSvg(input: InputStream, dpi: Int, bgColor: Int, maxDim: Int = 8192): Bitmap? {
        val rawSvg = input.readBytes().toString(Charsets.UTF_8)
        val sanitized = rawSvg
            .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("xlink:href\\s*=\\s*\"(https?:|file:)[^\"]*\"", RegexOption.IGNORE_CASE), "")
            .replace(Regex("href\\s*=\\s*\"(https?:|file:)[^\"]*\"", RegexOption.IGNORE_CASE), "")

        SVG.registerExternalFileResolver(strictNoExternalResolver)
        val svg = SVG.getFromString(sanitized)
        svg.renderDPI = dpi.coerceIn(72, 600).toFloat()

        val scale = dpi.coerceIn(72, 600) / 96f
        val docW = svg.documentWidth.takeIf { it > 0f } ?: svg.documentViewBox?.width() ?: 1024f
        val docH = svg.documentHeight.takeIf { it > 0f } ?: svg.documentViewBox?.height() ?: 1024f
        var outW = (docW * scale).roundToInt().coerceAtLeast(1)
        var outH = (docH * scale).roundToInt().coerceAtLeast(1)

        if (max(outW, outH) > maxDim) {
            val ratio = maxDim.toFloat() / max(outW, outH).toFloat()
            outW = (outW * ratio).roundToInt().coerceAtLeast(1)
            outH = (outH * ratio).roundToInt().coerceAtLeast(1)
        }

        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(bgColor)
        svg.setDocumentWidth(outW.toFloat())
        svg.setDocumentHeight(outH.toFloat())
        svg.renderToCanvas(canvas)
        return bitmap
    }

    /**
     * Multi-page PDF renderer via Android PdfRenderer with configurable DPI and page selection (TZ 4.7, 4.8).
     */
    fun decodePdfPages(
        context: Context,
        uri: Uri,
        settings: ConversionSettings,
        previewFirstOnly: Boolean = false
    ): List<Pair<Int, Bitmap>> {
        val pfd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("Cannot open PDF descriptor")

        return pfd.use { descriptor ->
            val renderer = try {
                PdfRenderer(descriptor)
            } catch (se: SecurityException) {
                throw PasswordProtectedPdfException()
            }
            renderer.use { pdf ->
                val count = pdf.pageCount
                if (count <= 0) return emptyList()

                val pageIndices = if (previewFirstOnly) {
                    listOf(0)
                } else {
                    when (settings.multiFrameMode) {
                        MultiFrameMode.FIRST_ONLY -> listOf(0)
                        MultiFrameMode.ALL_PAGES -> (0 until count).toList()
                        MultiFrameMode.PAGE_RANGE -> FormatSignatureDetector.parsePageRange(settings.pageRangeSpec, count)
                    }
                }

                val dpiScale = settings.vectorDpi.coerceIn(72, 600) / 72f
                val bgColor = settings.resolvedBackgroundColorInt()
                val results = mutableListOf<Pair<Int, Bitmap>>()

                for (pageIdx in pageIndices) {
                    pdf.openPage(pageIdx).use { page ->
                        var w = (page.width * dpiScale).roundToInt().coerceAtLeast(1)
                        var h = (page.height * dpiScale).roundToInt().coerceAtLeast(1)
                        // Guard against excessive single-page bitmap memory on mobile
                        val maxSide = 6000
                        if (max(w, h) > maxSide) {
                            val factor = maxSide.toFloat() / max(w, h).toFloat()
                            w = (w * factor).roundToInt().coerceAtLeast(1)
                            h = (h * factor).roundToInt().coerceAtLeast(1)
                        }
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bmp)
                        canvas.drawColor(bgColor)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        results.add((pageIdx + 1) to bmp)
                    }
                }
                results
            }
        }
    }

    /**
     * Inspects PDF dimensions (page 1 at 72 DPI) without rendering full pages.
     */
    fun inspectPdfDimensions(context: Context, uri: Uri): Pair<Int, Int>? {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { pdf ->
                    if (pdf.pageCount > 0) {
                        pdf.openPage(0).use { page -> page.width to page.height }
                    } else null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * ICO / CUR decoder: picks the largest embedded image (TZ 4.7).
     * Supports PNG-in-ICO and 32/24-bit DIB/BMP entries.
     */
    fun decodeIcoOrCur(bytes: ByteArray): Bitmap? {
        if (bytes.size < 6) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val reserved = buf.short.toInt() and 0xFFFF
        val type = buf.short.toInt() and 0xFFFF
        val count = buf.short.toInt() and 0xFFFF
        if (reserved != 0 || (type != 1 && type != 2) || count <= 0) return null

        data class IconEntry(val w: Int, val h: Int, val bpp: Int, val size: Int, val offset: Int)

        val entries = mutableListOf<IconEntry>()
        for (i in 0 until count) {
            val base = 6 + i * 16
            if (base + 16 > bytes.size) break
            val w = (bytes[base].toInt() and 0xFF).let { if (it == 0) 256 else it }
            val h = (bytes[base + 1].toInt() and 0xFF).let { if (it == 0) 256 else it }
            val bpp = (bytes[base + 6].toInt() and 0xFF) or ((bytes[base + 7].toInt() and 0xFF) shl 8)
            val size = ByteBuffer.wrap(bytes, base + 8, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val offset = ByteBuffer.wrap(bytes, base + 12, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (offset >= 0 && size > 0 && offset + size <= bytes.size) {
                entries.add(IconEntry(w, h, bpp, size, offset))
            }
        }

        // Pick largest image area, breaking ties by highest bit depth
        val best = entries.maxWithOrNull(compareBy<IconEntry> { it.w * it.h }.thenBy { it.bpp })
            ?: return null

        // Check if payload is embedded PNG
        if (best.size >= 8 &&
            (bytes[best.offset].toInt() and 0xFF) == 0x89 &&
            bytes[best.offset + 1] == 'P'.code.toByte()
        ) {
            return BitmapFactory.decodeByteArray(bytes, best.offset, best.size)
        }

        // Otherwise decode DIB (BITMAPINFOHEADER + pixel data)
        if (best.size < 40) return null
        val dib = ByteBuffer.wrap(bytes, best.offset, best.size).order(ByteOrder.LITTLE_ENDIAN)
        val headerSize = dib.int
        val width = dib.int
        val rawHeight = dib.int
        val height = abs(rawHeight) / 2 // ICO DIB height includes XOR + AND masks
        dib.short // planes
        val bpp = dib.short.toInt() and 0xFFFF
        val compression = dib.int
        if (compression != 0 || width <= 0 || height <= 0) return null

        val pixelOffset = best.offset + headerSize
        if (bpp == 32) {
            val pixels = IntArray(width * height)
            val bottomUp = rawHeight > 0
            for (y in 0 until height) {
                val srcRow = if (bottomUp) (height - 1 - y) else y
                val rowStart = pixelOffset + srcRow * width * 4
                if (rowStart + width * 4 > bytes.size) break
                for (x in 0 until width) {
                    val idx = rowStart + x * 4
                    val b = bytes[idx].toInt() and 0xFF
                    val g = bytes[idx + 1].toInt() and 0xFF
                    val r = bytes[idx + 2].toInt() and 0xFF
                    val a = bytes[idx + 3].toInt() and 0xFF
                    pixels[y * width + x] = Color.argb(a, r, g, b)
                }
            }
            return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        }

        // Fallback: wrap DIB in a BMP file header for BitmapFactory
        val bmpHeader = ByteArrayOutputStream()
        val fileSize = 14 + best.size
        bmpHeader.write(byteArrayOf('B'.code.toByte(), 'M'.code.toByte()))
        bmpHeader.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(fileSize).array())
        bmpHeader.write(ByteArray(4))
        bmpHeader.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(14 + headerSize).array())
        val patchedDib = bytes.copyOfRange(best.offset, best.offset + best.size)
        // Patch height in DIB header to actual image height (half)
        ByteBuffer.wrap(patchedDib, 8, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(height)
        bmpHeader.write(patchedDib)
        val bmpBytes = bmpHeader.toByteArray()
        return BitmapFactory.decodeByteArray(bmpBytes, 0, bmpBytes.size)
    }

    /**
     * Netpbm (PPM/PGM/PBM P1-P6) offline decoder.
     */
    fun decodeNetpbm(bytes: ByteArray): Bitmap? {
        var pos = 0
        fun skipWsAndComments() {
            while (pos < bytes.size) {
                val c = bytes[pos].toInt().toChar()
                if (c == '#') {
                    while (pos < bytes.size && bytes[pos].toInt().toChar() != '\n') pos++
                } else if (c.isWhitespace()) {
                    pos++
                } else break
            }
        }
        fun nextToken(): String? {
            skipWsAndComments()
            if (pos >= bytes.size) return null
            val start = pos
            while (pos < bytes.size && !bytes[pos].toInt().toChar().isWhitespace() && bytes[pos].toInt().toChar() != '#') {
                pos++
            }
            return String(bytes, start, pos - start, Charsets.US_ASCII)
        }

        val magic = nextToken() ?: return null
        val width = nextToken()?.toIntOrNull() ?: return null
        val height = nextToken()?.toIntOrNull() ?: return null
        if (width <= 0 || height <= 0 || width > 16384 || height > 16384) return null

        val maxVal = if (magic == "P1" || magic == "P4") 1 else (nextToken()?.toIntOrNull() ?: return null)
        if (maxVal <= 0) return null
        // Skip single whitespace byte before binary payload
        if (magic in listOf("P4", "P5", "P6") && pos < bytes.size) pos++

        val pixels = IntArray(width * height)
        when (magic) {
            "P6" -> {
                val scale = 255.0 / maxVal
                for (i in 0 until width * height) {
                    if (pos + 2 >= bytes.size) break
                    val r = ((bytes[pos++].toInt() and 0xFF) * scale).roundToInt().coerceIn(0, 255)
                    val g = ((bytes[pos++].toInt() and 0xFF) * scale).roundToInt().coerceIn(0, 255)
                    val b = ((bytes[pos++].toInt() and 0xFF) * scale).roundToInt().coerceIn(0, 255)
                    pixels[i] = Color.rgb(r, g, b)
                }
            }
            "P5" -> {
                val scale = 255.0 / maxVal
                for (i in 0 until width * height) {
                    if (pos >= bytes.size) break
                    val v = ((bytes[pos++].toInt() and 0xFF) * scale).roundToInt().coerceIn(0, 255)
                    pixels[i] = Color.rgb(v, v, v)
                }
            }
            "P4" -> {
                val rowBytes = (width + 7) / 8
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        val byteIdx = pos + y * rowBytes + (x / 8)
                        if (byteIdx >= bytes.size) break
                        val bit = (bytes[byteIdx].toInt() shr (7 - (x % 8))) and 1
                        val v = if (bit == 1) 0 else 255
                        pixels[y * width + x] = Color.rgb(v, v, v)
                    }
                }
            }
            "P3" -> {
                val scale = 255.0 / maxVal
                for (i in 0 until width * height) {
                    val r = ((nextToken()?.toIntOrNull() ?: 0) * scale).roundToInt().coerceIn(0, 255)
                    val g = ((nextToken()?.toIntOrNull() ?: 0) * scale).roundToInt().coerceIn(0, 255)
                    val b = ((nextToken()?.toIntOrNull() ?: 0) * scale).roundToInt().coerceIn(0, 255)
                    pixels[i] = Color.rgb(r, g, b)
                }
            }
            "P2" -> {
                val scale = 255.0 / maxVal
                for (i in 0 until width * height) {
                    val v = ((nextToken()?.toIntOrNull() ?: 0) * scale).roundToInt().coerceIn(0, 255)
                    pixels[i] = Color.rgb(v, v, v)
                }
            }
            "P1" -> {
                for (i in 0 until width * height) {
                    val v = if ((nextToken()?.toIntOrNull() ?: 0) == 1) 0 else 255
                    pixels[i] = Color.rgb(v, v, v)
                }
            }
            else -> return null
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    /**
     * Uncompressed & RLE TGA decoder (8-bit gray, 24-bit BGR, 32-bit BGRA).
     */
    fun decodeTga(bytes: ByteArray): Bitmap? {
        if (bytes.size < 18) return null
        val idLen = bytes[0].toInt() and 0xFF
        val imageType = bytes[2].toInt() and 0xFF
        val width = (bytes[12].toInt() and 0xFF) or ((bytes[13].toInt() and 0xFF) shl 8)
        val height = (bytes[14].toInt() and 0xFF) or ((bytes[15].toInt() and 0xFF) shl 8)
        val bpp = bytes[16].toInt() and 0xFF
        val descriptor = bytes[17].toInt() and 0xFF
        val topOrigin = (descriptor and 0x20) != 0
        if (width <= 0 || height <= 0 || bpp !in listOf(8, 24, 32)) return null

        val bytesPerPixel = bpp / 8
        var pos = 18 + idLen
        val total = width * height
        val rawPixels = IntArray(total)

        fun readPixel(): Int {
            if (pos + bytesPerPixel > bytes.size) return Color.BLACK
            return when (bytesPerPixel) {
                1 -> {
                    val v = bytes[pos++].toInt() and 0xFF
                    Color.rgb(v, v, v)
                }
                3 -> {
                    val b = bytes[pos++].toInt() and 0xFF
                    val g = bytes[pos++].toInt() and 0xFF
                    val r = bytes[pos++].toInt() and 0xFF
                    Color.rgb(r, g, b)
                }
                else -> {
                    val b = bytes[pos++].toInt() and 0xFF
                    val g = bytes[pos++].toInt() and 0xFF
                    val r = bytes[pos++].toInt() and 0xFF
                    val a = bytes[pos++].toInt() and 0xFF
                    Color.argb(a, r, g, b)
                }
            }
        }

        if (imageType == 2 || imageType == 3) {
            for (i in 0 until total) rawPixels[i] = readPixel()
        } else if (imageType == 10 || imageType == 11) {
            var i = 0
            while (i < total && pos < bytes.size) {
                val header = bytes[pos++].toInt() and 0xFF
                val count = (header and 0x7F) + 1
                if ((header and 0x80) != 0) {
                    val px = readPixel()
                    repeat(count) { if (i < total) rawPixels[i++] = px }
                } else {
                    repeat(count) { if (i < total) rawPixels[i++] = readPixel() }
                }
            }
        } else return null

        val pixels = if (topOrigin) {
            rawPixels
        } else {
            IntArray(total).also { flipped ->
                for (y in 0 until height) {
                    System.arraycopy(rawPixels, (height - 1 - y) * width, flipped, y * width, width)
                }
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    /**
     * Adobe PSD flattened composite decoder (Section 5: Merged Image Data, 8-bit RGB/Grayscale/CMYK, Raw & PackBits RLE).
     */
    fun decodePsdComposite(bytes: ByteArray): Bitmap? {
        if (bytes.size < 26) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        // Signature "8BPS"
        if (bytes[0] != '8'.code.toByte() || bytes[1] != 'B'.code.toByte() ||
            bytes[2] != 'P'.code.toByte() || bytes[3] != 'S'.code.toByte()
        ) return null
        val version = buf.getShort(4).toInt() and 0xFFFF
        if (version != 1) return null // Standard PSD
        val channels = buf.getShort(12).toInt() and 0xFFFF
        val height = buf.getInt(14)
        val width = buf.getInt(18)
        val depth = buf.getShort(22).toInt() and 0xFFFF
        val colorMode = buf.getShort(24).toInt() and 0xFFFF // 1=Grayscale, 3=RGB, 4=CMYK

        if (depth != 8 || width <= 0 || height <= 0 || width > 12000 || height > 12000) return null
        if (colorMode !in listOf(1, 3, 4)) return null

        // Skip Color Mode Data, Image Resources, Layer & Mask Info sections
        var offset = 26
        repeat(3) {
            if (offset + 4 > bytes.size) return null
            val sectionLen = ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.BIG_ENDIAN).int
            offset += 4 + sectionLen
        }
        if (offset + 2 > bytes.size) return null
        val compression = ByteBuffer.wrap(bytes, offset, 2).order(ByteOrder.BIG_ENDIAN).short.toInt() and 0xFFFF
        offset += 2

        val planeSize = width * height
        val planes = Array(channels) { ByteArray(planeSize) }

        if (compression == 0) {
            // Raw planar
            for (c in 0 until channels) {
                if (offset + planeSize > bytes.size) return null
                System.arraycopy(bytes, offset, planes[c], 0, planeSize)
                offset += planeSize
            }
        } else if (compression == 1) {
            // PackBits RLE: row byte counts come first (channels * height * 2 bytes)
            val rowCountTableBytes = channels * height * 2
            if (offset + rowCountTableBytes > bytes.size) return null
            val rowLengths = IntArray(channels * height)
            for (i in rowLengths.indices) {
                rowLengths[i] = ByteBuffer.wrap(bytes, offset + i * 2, 2).order(ByteOrder.BIG_ENDIAN).short.toInt() and 0xFFFF
            }
            offset += rowCountTableBytes
            for (c in 0 until channels) {
                val plane = planes[c]
                for (y in 0 until height) {
                    val rowLen = rowLengths[c * height + y]
                    val rowEnd = (offset + rowLen).coerceAtMost(bytes.size)
                    var outX = 0
                    val rowBase = y * width
                    while (offset < rowEnd && outX < width) {
                        val n = bytes[offset++].toInt() // signed
                        if (n >= 0) {
                            val count = n + 1
                            for (k in 0 until count) {
                                if (offset < rowEnd && outX < width) {
                                    plane[rowBase + outX++] = bytes[offset++]
                                }
                            }
                        } else if (n != -128) {
                            val count = -n + 1
                            if (offset < rowEnd) {
                                val value = bytes[offset++]
                                for (k in 0 until count) {
                                    if (outX < width) plane[rowBase + outX++] = value
                                }
                            }
                        }
                    }
                    offset = rowEnd
                }
            }
        } else return null

        val pixels = IntArray(planeSize)
        when (colorMode) {
            1 -> {
                val gPlane = planes[0]
                val aPlane = if (channels >= 2) planes[1] else null
                for (i in 0 until planeSize) {
                    val g = gPlane[i].toInt() and 0xFF
                    val a = aPlane?.get(i)?.toInt()?.and(0xFF) ?: 255
                    pixels[i] = Color.argb(a, g, g, g)
                }
            }
            3 -> {
                if (channels < 3) return null
                val rPlane = planes[0]
                val gPlane = planes[1]
                val bPlane = planes[2]
                val aPlane = if (channels >= 4) planes[3] else null
                for (i in 0 until planeSize) {
                    val r = rPlane[i].toInt() and 0xFF
                    val g = gPlane[i].toInt() and 0xFF
                    val b = bPlane[i].toInt() and 0xFF
                    val a = aPlane?.get(i)?.toInt()?.and(0xFF) ?: 255
                    pixels[i] = Color.argb(a, r, g, b)
                }
            }
            4 -> {
                if (channels < 4) return null
                // Adobe PSD CMYK channels are inverted (255 = 0% ink, 0 = 100% ink)
                val cPlane = planes[0]
                val mPlane = planes[1]
                val yPlane = planes[2]
                val kPlane = planes[3]
                for (i in 0 until planeSize) {
                    val c = (cPlane[i].toInt() and 0xFF) / 255.0
                    val m = (mPlane[i].toInt() and 0xFF) / 255.0
                    val y = (yPlane[i].toInt() and 0xFF) / 255.0
                    val k = (kPlane[i].toInt() and 0xFF) / 255.0
                    val r = (255.0 * c * k).roundToInt().coerceIn(0, 255)
                    val g = (255.0 * m * k).roundToInt().coerceIn(0, 255)
                    val b = (255.0 * y * k).roundToInt().coerceIn(0, 255)
                    pixels[i] = Color.rgb(r, g, b)
                }
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }
}
