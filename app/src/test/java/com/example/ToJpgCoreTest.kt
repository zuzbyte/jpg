package com.example

import com.example.core.ConversionSettings
import com.example.core.DetectedFormat
import com.example.core.FormatSignatureDetector
import com.example.core.ImageProcessor
import com.example.core.ResizeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToJpgCoreTest {

    @Test
    fun detectsFormatsStrictlyByMagicBytes() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00)
        assertEquals(DetectedFormat.PNG, FormatSignatureDetector.detect(pngHeader))

        val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        assertEquals(DetectedFormat.JPEG, FormatSignatureDetector.detect(jpegHeader))

        val heicHeader = byteArrayOf(
            0x00, 0x00, 0x00, 0x18,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'h'.code.toByte(), 'e'.code.toByte(), 'i'.code.toByte(), 'c'.code.toByte()
        )
        assertEquals(DetectedFormat.HEIC, FormatSignatureDetector.detect(heicHeader))

        val pdfHeader = "%PDF-1.7\n".toByteArray(Charsets.US_ASCII)
        assertEquals(DetectedFormat.PDF, FormatSignatureDetector.detect(pdfHeader))

        val svgHeader = "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".toByteArray(Charsets.UTF_8)
        assertEquals(DetectedFormat.SVG, FormatSignatureDetector.detect(svgHeader))

        val psdHeader = "8BPS\u0000\u0001".toByteArray(Charsets.US_ASCII)
        assertEquals(DetectedFormat.PSD, FormatSignatureDetector.detect(psdHeader))

        val icoHeader = byteArrayOf(0x00, 0x00, 0x01, 0x00, 0x03, 0x00)
        assertEquals(DetectedFormat.ICO, FormatSignatureDetector.detect(icoHeader))
    }

    @Test
    fun parsesPageRangesCorrectly() {
        assertEquals(listOf(0, 1, 2, 4), FormatSignatureDetector.parsePageRange("1-3,5", 10))
        assertEquals(listOf(0, 1, 2), FormatSignatureDetector.parsePageRange("1-99", 3))
    }

    @Test
    fun rendersFilenameTemplateWithUnicodeAndPageSuffix() {
        val name = FormatSignatureDetector.buildOutputFilename(
            template = "{name}_{width}x{height}_q{quality}",
            originalFileName = "Фото_отпуск_🌅.heic",
            detectedFormat = DetectedFormat.HEIC,
            counter = 1,
            width = 2048,
            height = 1536,
            quality = 82,
            pageIndexOneBased = 2,
            extension = ".jpg"
        )
        assertEquals("Фото_отпуск_🌅_2048x1536_q82_p002.jpg", name)
    }

    @Test
    fun resizeRespectsNoUpscaleAndJpegMaxSideLimit() {
        val noUpscaleSettings = ConversionSettings(
            resizeMode = ResizeMode.LONG_EDGE,
            resizeValue = 2048,
            noUpscale = true
        )
        val (w1, h1, clamped1) = ImageProcessor.computeTargetDimensions(800, 600, noUpscaleSettings)
        assertEquals(800, w1)
        assertEquals(600, h1)
        assertEquals(false, clamped1)

        val (w2, h2, clamped2) = ImageProcessor.computeTargetDimensions(4000, 2000, noUpscaleSettings)
        assertEquals(2048, w2)
        assertEquals(1024, h2)
        assertEquals(false, clamped2)

        val hugeSettings = ConversionSettings(resizeMode = ResizeMode.NONE)
        val (w3, h3, clamped3) = ImageProcessor.computeTargetDimensions(70000, 35000, hugeSettings)
        assertEquals(65535, w3)
        assertTrue(h3 <= 32768)
        assertTrue(clamped3)
    }
}
