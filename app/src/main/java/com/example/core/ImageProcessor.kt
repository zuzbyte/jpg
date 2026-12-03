package com.example.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

data class EncodedJpegResult(
    val bytes: ByteArray,
    val qualityUsed: Int,
    val targetSizeUnreachable: Boolean = false
)

data class ProcessedBitmapResult(
    val bitmap: Bitmap,
    val clampedTo65535: Boolean = false
)

/**
 * Pure image processing pipeline: EXIF rotation, resizing, alpha flattening,
 * color/exposure adjustment, binary-search JPEG encoding, and EXIF metadata filtering.
 */
object ImageProcessor {

    const val JPEG_MAX_SIDE = 65535

    private val NON_GPS_EXIF_TAGS = listOf(
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_LENS_MAKE,
        ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_IMAGE_DESCRIPTION,
        ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_COLOR_SPACE,
        ExifInterface.TAG_XMP
    )

    private val GPS_EXIF_TAGS = listOf(
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_GPS_SPEED,
        ExifInterface.TAG_GPS_SPEED_REF,
        ExifInterface.TAG_GPS_IMG_DIRECTION,
        ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
        ExifInterface.TAG_GPS_AREA_INFORMATION,
        ExifInterface.TAG_GPS_MAP_DATUM
    )

    fun readExifOrientation(streamProvider: () -> InputStream?): Int {
        return try {
            streamProvider()?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
            else -> return source
        }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (rotated !== source) source.recycle()
        return rotated
    }

    fun computeTargetDimensions(
        srcW: Int,
        srcH: Int,
        settings: ConversionSettings
    ): Triple<Int, Int, Boolean> {
        var targetW = srcW
        var targetH = srcH

        when (settings.resizeMode) {
            ResizeMode.NONE -> Unit
            ResizeMode.LONG_EDGE -> {
                val limit = settings.resizeValue.coerceIn(16, JPEG_MAX_SIDE)
                val longEdge = max(srcW, srcH)
                if (longEdge > limit || (!settings.noUpscale && longEdge != limit)) {
                    val scale = limit.toDouble() / longEdge.toDouble()
                    targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
                    targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
                }
            }
            ResizeMode.WIDTH -> {
                val limitW = settings.resizeValue.coerceIn(16, JPEG_MAX_SIDE)
                if (srcW > limitW || (!settings.noUpscale && srcW != limitW)) {
                    val scale = limitW.toDouble() / srcW.toDouble()
                    targetW = limitW
                    targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
                }
            }
            ResizeMode.HEIGHT -> {
                val limitH = settings.resizeValue.coerceIn(16, JPEG_MAX_SIDE)
                if (srcH > limitH || (!settings.noUpscale && srcH != limitH)) {
                    val scale = limitH.toDouble() / srcH.toDouble()
                    targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
                    targetH = limitH
                }
            }
            ResizeMode.PERCENT -> {
                val pct = settings.resizeValue.coerceIn(1, 400)
                if (pct < 100 || !settings.noUpscale) {
                    val scale = pct / 100.0
                    targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
                    targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
                }
            }
            ResizeMode.FIT_BOX -> {
                val boxW = settings.resizeBoxWidth.coerceIn(16, JPEG_MAX_SIDE)
                val boxH = settings.resizeBoxHeight.coerceIn(16, JPEG_MAX_SIDE)
                val scale = min(boxW.toDouble() / srcW.toDouble(), boxH.toDouble() / srcH.toDouble())
                if (scale < 1.0 || (!settings.noUpscale && scale != 1.0)) {
                    targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
                    targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
                }
            }
        }

        // Enforce JPEG 65,535 px side limit (TZ 6.2)
        var clamped = false
        if (targetW > JPEG_MAX_SIDE || targetH > JPEG_MAX_SIDE) {
            val clampScale = JPEG_MAX_SIDE.toDouble() / max(targetW, targetH).toDouble()
            targetW = (targetW * clampScale).roundToInt().coerceAtLeast(1)
            targetH = (targetH * clampScale).roundToInt().coerceAtLeast(1)
            clamped = true
        }

        return Triple(targetW, targetH, clamped)
    }

    /**
     * Progressive multi-step high-quality downscaler + alpha flattening + color/exposure adjustments.
     */
    fun processBitmap(
        source: Bitmap,
        settings: ConversionSettings,
        exifOrientation: Int = ExifInterface.ORIENTATION_NORMAL
    ): ProcessedBitmapResult {
        var current = if (settings.autoRotateExif && exifOrientation != ExifInterface.ORIENTATION_NORMAL) {
            applyExifOrientation(source, exifOrientation)
        } else {
            source
        }

        val (targetW, targetH, clamped) = computeTargetDimensions(current.width, current.height, settings)

        // Progressive halving downscale prevents aliasing when shrinking significantly (>2x)
        while (current.width / 2 >= targetW && current.height / 2 >= targetH) {
            val next = Bitmap.createScaledBitmap(current, current.width / 2, current.height / 2, true)
            if (next !== current) current.recycle()
            current = next
        }

        val finalBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(finalBitmap)

        // Step 1: Solid background fill for transparency (TZ 4.4 — avoids dark edge halos)
        canvas.drawColor(settings.resolvedBackgroundColorInt())

        // Step 2: Build paint with premultiplied SRC_OVER + optional exposure & grayscale
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_OVER)
        }

        val colorMatrix = ColorMatrix()
        var hasColorFilter = false

        if (settings.exposureEv != 0f) {
            val gain = 2f.pow(settings.exposureEv.coerceIn(-3f, 3f))
            colorMatrix.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        gain, 0f, 0f, 0f, 0f,
                        0f, gain, 0f, 0f, 0f,
                        0f, 0f, gain, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            hasColorFilter = true
        }

        if (settings.grayscale) {
            val gray = ColorMatrix().apply { setSaturation(0f) }
            colorMatrix.postConcat(gray)
            hasColorFilter = true
        }

        if (hasColorFilter) {
            paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        }

        // Step 3: Draw scaled into target dimensions over solid background
        val drawMatrix = Matrix().apply {
            setScale(
                targetW.toFloat() / current.width.toFloat(),
                targetH.toFloat() / current.height.toFloat()
            )
        }
        canvas.drawBitmap(current, drawMatrix, paint)
        if (current !== source) {
            current.recycle()
        }

        return ProcessedBitmapResult(finalBitmap, clamped)
    }

    /**
     * Encodes bitmap to JPEG. In Target File Size mode, runs binary search across [minQualityFloor..100]
     * to hit <= targetSizeKb * 1024 bytes (TZ 4.3).
     */
    fun encodeJpeg(bitmap: Bitmap, settings: ConversionSettings): EncodedJpegResult {
        if (!settings.targetSizeEnabled) {
            val q = settings.quality.coerceIn(1, 100)
            val bytes = compressSingle(bitmap, q)
            return EncodedJpegResult(bytes, qualityUsed = q, targetSizeUnreachable = false)
        }

        val maxBytes = settings.targetSizeKb.coerceAtLeast(10) * 1024L
        val minQ = settings.minQualityFloor.coerceIn(5, 95)

        // First check if quality=100 already fits
        val maxBytesAtTop = compressSingle(bitmap, 100)
        if (maxBytesAtTop.size <= maxBytes) {
            return EncodedJpegResult(maxBytesAtTop, qualityUsed = 100, targetSizeUnreachable = false)
        }

        var low = minQ
        var high = 99
        var bestBytes: ByteArray? = null
        var bestQ = minQ

        while (low <= high) {
            val mid = (low + high) ushr 1
            val candidate = compressSingle(bitmap, mid)
            if (candidate.size <= maxBytes) {
                bestBytes = candidate
                bestQ = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }

        return if (bestBytes != null) {
            EncodedJpegResult(bestBytes, qualityUsed = bestQ, targetSizeUnreachable = false)
        } else {
            val floorBytes = compressSingle(bitmap, minQ)
            EncodedJpegResult(
                bytes = floorBytes,
                qualityUsed = minQ,
                targetSizeUnreachable = floorBytes.size > maxBytes
            )
        }
    }

    private fun compressSingle(bitmap: Bitmap, quality: Int): ByteArray {
        val baos = ByteArrayOutputStream(64 * 1024)
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(1, 100), baos)
        return baos.toByteArray()
    }

    /**
     * Copies selected EXIF tags from source stream to output JPG temp file (TZ 4.6).
     * Always resets TAG_ORIENTATION to 1 when auto-rotate was applied.
     */
    fun transferExifMetadata(
        sourceStreamProvider: () -> InputStream?,
        outputJpgFile: File,
        settings: ConversionSettings
    ) {
        if (settings.metadataMode == MetadataMode.STRIP_ALL) {
            // Freshly compressed Android JPEG has no EXIF tags
            return
        }
        try {
            val srcExif = sourceStreamProvider()?.use { ExifInterface(it) } ?: return
            val dstExif = ExifInterface(outputJpgFile.absolutePath)

            for (tag in NON_GPS_EXIF_TAGS) {
                srcExif.getAttribute(tag)?.let { value ->
                    dstExif.setAttribute(tag, value)
                }
            }

            if (settings.metadataMode == MetadataMode.ALL) {
                for (gpsTag in GPS_EXIF_TAGS) {
                    srcExif.getAttribute(gpsTag)?.let { value ->
                        dstExif.setAttribute(gpsTag, value)
                    }
                }
            } else {
                // Ensure zero GPS tags in NO_GPS mode
                for (gpsTag in GPS_EXIF_TAGS) {
                    dstExif.setAttribute(gpsTag, null)
                }
            }

            if (settings.autoRotateExif) {
                dstExif.setAttribute(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL.toString()
                )
            } else {
                srcExif.getAttribute(ExifInterface.TAG_ORIENTATION)?.let {
                    dstExif.setAttribute(ExifInterface.TAG_ORIENTATION, it)
                }
            }

            dstExif.saveAttributes()
        } catch (_: Exception) {
            // Non-EXIF sources (PNG without eXIf, BMP, SVG, PDF) safely skip EXIF transfer
        }
    }
}
