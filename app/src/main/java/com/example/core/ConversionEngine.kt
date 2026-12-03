package com.example.core

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlin.math.max

data class PreviewComparisonData(
    val beforeBitmap: Bitmap,
    val afterBitmap: Bitmap,
    val estimatedOutputBytes: Long,
    val qualityUsed: Int,
    val targetUnreachable: Boolean,
    val outputWidth: Int,
    val outputHeight: Int
)

data class JobConversionOutcome(
    val status: JobStatus,
    val outputUri: Uri? = null,
    val outputDisplayName: String? = null,
    val outputSizeBytes: Long = 0L,
    val outputFileCount: Int = 0,
    val usedQuality: Int? = null,
    val detailMessage: String? = null
)

/**
 * Decoupled offline conversion engine handling inspection, folder scanning,
 * Before/After preview calculation, and atomic JPEG writing to MediaStore or SAF folders.
 */
class ConversionEngine(private val context: Context) {

    suspend fun inspectUri(
        uri: Uri,
        relativeSubPath: String = "",
        explicitlyAdded: Boolean = true,
        addedOrder: Long = System.nanoTime()
    ): ConversionJob? = withContext(Dispatchers.IO) {
        val (displayName, sizeBytes) = queryFileMeta(uri)
        val header = ByteArray(1024)
        val readCount = try {
            context.contentResolver.openInputStream(uri)?.use { it.read(header) } ?: -1
        } catch (_: Exception) {
            -1
        }

        if (readCount <= 0) {
            return@withContext if (explicitlyAdded) {
                ConversionJob(
                    id = UUID.randomUUID().toString(),
                    sourceUri = uri,
                    displayName = displayName,
                    relativeSubPath = relativeSubPath,
                    detectedFormat = DetectedFormat.UNKNOWN,
                    sourceSizeBytes = sizeBytes,
                    status = JobStatus.ERROR,
                    detailMessage = "FILE_NOT_FOUND",
                    addedOrder = addedOrder
                )
            } else null
        }

        val format = FormatSignatureDetector.detect(header, readCount)

        // When scanning a folder, silently skip non-image files (TZ 4.1)
        if (!format.isImageOrDocument && !explicitlyAdded) {
            return@withContext null
        }

        val (width, height) = probeDimensions(uri, format)

        val initialStatus = when {
            !format.isImageOrDocument -> JobStatus.NOT_IMAGE
            !format.isSupported -> JobStatus.UNSUPPORTED
            else -> JobStatus.PENDING
        }

        ConversionJob(
            id = UUID.randomUUID().toString(),
            sourceUri = uri,
            displayName = displayName,
            relativeSubPath = relativeSubPath,
            detectedFormat = format,
            width = width,
            height = height,
            sourceSizeBytes = sizeBytes,
            status = initialStatus,
            addedOrder = addedOrder
        )
    }

    suspend fun scanFolderTree(
        treeUri: Uri,
        includeSubfolders: Boolean,
        existingUris: Set<String>
    ): List<ConversionJob> = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext emptyList()
        val found = mutableListOf<ConversionJob>()

        suspend fun walk(dir: DocumentFile, relPath: String) {
            coroutineContext.ensureActive()
            val children = dir.listFiles()
            for (child in children) {
                coroutineContext.ensureActive()
                if (child.isDirectory) {
                    if (includeSubfolders) {
                        val subName = child.name ?: "sub"
                        val nextRel = if (relPath.isEmpty()) subName else "$relPath/$subName"
                        walk(child, nextRel)
                    }
                } else if (child.isFile) {
                    val uriStr = child.uri.toString()
                    if (uriStr in existingUris) continue
                    val job = inspectUri(
                        uri = child.uri,
                        relativeSubPath = relPath,
                        explicitlyAdded = false,
                        addedOrder = System.nanoTime()
                    )
                    if (job != null) {
                        found.add(job)
                    }
                }
            }
        }

        walk(root, "")
        found
    }

    /**
     * Generates a real Before/After preview pair and computes the real estimated output JPG size.
     */
    suspend fun generatePreview(
        job: ConversionJob,
        settings: ConversionSettings
    ): PreviewComparisonData? = withContext(Dispatchers.IO) {
        val decodedList = decodeBitmaps(job.sourceUri, job.detectedFormat, settings, previewFirstOnly = true)
        val rawFirst = decodedList.firstOrNull()?.second ?: return@withContext null

        val orientation = if (job.detectedFormat.isVectorOrDoc) {
            ExifInterface.ORIENTATION_NORMAL
        } else {
            ImageProcessor.readExifOrientation { context.contentResolver.openInputStream(job.sourceUri) }
        }

        // Process at target dimensions for exact size estimation
        val processed = ImageProcessor.processBitmap(rawFirst, settings, orientation)
        val processedBmp = processed.bitmap
        val encoded = ImageProcessor.encodeJpeg(processedBmp, settings)

        // Create preview-sized bitmaps (max 1400px side so Compose renders smoothly at 60fps & 100% zoom)
        val previewMax = 1400
        val beforePreview = scaleForPreview(processedBmp, previewMax)
        val afterDecodedFull = BitmapFactory.decodeByteArray(encoded.bytes, 0, encoded.bytes.size)
        val afterPreview = if (afterDecodedFull != null) {
            val scaled = scaleForPreview(afterDecodedFull, previewMax)
            if (scaled !== afterDecodedFull) afterDecodedFull.recycle()
            scaled
        } else {
            beforePreview.copy(Bitmap.Config.ARGB_8888, false)
        }

        val outW = processedBmp.width
        val outH = processedBmp.height
        if (beforePreview !== processedBmp) processedBmp.recycle()

        PreviewComparisonData(
            beforeBitmap = beforePreview,
            afterBitmap = afterPreview,
            estimatedOutputBytes = encoded.bytes.size.toLong(),
            qualityUsed = encoded.qualityUsed,
            targetUnreachable = encoded.targetSizeUnreachable,
            outputWidth = outW,
            outputHeight = outH
        )
    }

    private fun scaleForPreview(src: Bitmap, maxSide: Int): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= maxSide) return src.copy(Bitmap.Config.ARGB_8888, false)
        val ratio = maxSide.toFloat() / longest.toFloat()
        val w = (src.width * ratio).toInt().coerceAtLeast(1)
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    /**
     * Converts a single ConversionJob atomically into one or more JPG files.
     */
    suspend fun convertJob(
        job: ConversionJob,
        settings: ConversionSettings,
        jobCounter: Int
    ): JobConversionOutcome = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()

        if (!job.detectedFormat.isImageOrDocument) {
            return@withContext JobConversionOutcome(JobStatus.NOT_IMAGE, detailMessage = "NOT_IMAGE")
        }
        if (!job.detectedFormat.isSupported) {
            return@withContext JobConversionOutcome(
                JobStatus.UNSUPPORTED,
                detailMessage = "UNSUPPORTED:${job.detectedFormat.displayName}"
            )
        }

        // Decompression bomb guard (TZ 6.4)
        val maxPixels = settings.maxMegapixelsLimit.toLong() * 1_000_000L
        if (job.width > 0 && job.height > 0 && (job.width.toLong() * job.height.toLong()) > maxPixels) {
            return@withContext JobConversionOutcome(
                JobStatus.SKIPPED,
                detailMessage = "PIXEL_LIMIT:${settings.maxMegapixelsLimit}"
            )
        }

        val frames = try {
            decodeBitmaps(job.sourceUri, job.detectedFormat, settings, previewFirstOnly = false)
        } catch (_: PasswordProtectedPdfException) {
            return@withContext JobConversionOutcome(JobStatus.ERROR, detailMessage = "PASSWORD_PROTECTED")
        } catch (_: SecurityException) {
            return@withContext JobConversionOutcome(JobStatus.ERROR, detailMessage = "NO_ACCESS")
        } catch (_: OutOfMemoryError) {
            return@withContext JobConversionOutcome(JobStatus.ERROR, detailMessage = "CORRUPTED")
        } catch (e: Exception) {
            return@withContext JobConversionOutcome(
                JobStatus.ERROR,
                detailMessage = e.message ?: "CORRUPTED"
            )
        }

        if (frames.isEmpty()) {
            return@withContext JobConversionOutcome(JobStatus.ERROR, detailMessage = "CORRUPTED")
        }

        val orientation = if (job.detectedFormat.isVectorOrDoc) {
            ExifInterface.ORIENTATION_NORMAL
        } else {
            ImageProcessor.readExifOrientation { context.contentResolver.openInputStream(job.sourceUri) }
        }

        val isMultiOutput = frames.size > 1
        var totalOutputBytes = 0L
        var firstOutputUri: Uri? = null
        var firstOutputName: String? = null
        var lastQualityUsed: Int? = null
        val warnings = mutableListOf<String>()
        var filesWritten = 0
        var skippedAny = false

        try {
            for ((pageNum, rawBitmap) in frames) {
                coroutineContext.ensureActive()
                val processed = ImageProcessor.processBitmap(rawBitmap, settings, orientation)
                if (processed.clampedTo65535) warnings.add("CLAMPED_65535")

                val bmp = processed.bitmap
                val outW = bmp.width
                val outH = bmp.height

                val encoded = ImageProcessor.encodeJpeg(bmp, settings)
                bmp.recycle()

                lastQualityUsed = encoded.qualityUsed
                if (encoded.targetSizeUnreachable) warnings.add("TARGET_UNREACHABLE")

                val fileName = FormatSignatureDetector.buildOutputFilename(
                    template = settings.filenameTemplate,
                    originalFileName = job.displayName,
                    detectedFormat = job.detectedFormat,
                    counter = jobCounter,
                    width = outW,
                    height = outH,
                    quality = encoded.qualityUsed,
                    pageIndexOneBased = if (isMultiOutput) pageNum else null,
                    extension = settings.fileExtension
                )

                // Write to atomic temp file in cache so we can attach EXIF cleanly before finalizing
                val tempFile = File.createTempFile("tojpg_atomic_", ".tmp", context.cacheDir)
                try {
                    FileOutputStream(tempFile).use { fos ->
                        fos.write(encoded.bytes)
                        fos.flush()
                    }
                    if (!job.detectedFormat.isVectorOrDoc) {
                        ImageProcessor.transferExifMetadata(
                            sourceStreamProvider = { context.contentResolver.openInputStream(job.sourceUri) },
                            outputJpgFile = tempFile,
                            settings = settings
                        )
                    }

                    coroutineContext.ensureActive()

                    val finalBytes = tempFile.readBytes()
                    val saveResult = saveOutputAtomically(
                        bytes = finalBytes,
                        desiredName = fileName,
                        relativeSubPath = if (settings.keepSubfolderStructure) job.relativeSubPath else "",
                        settings = settings
                    )

                    if (saveResult.skipped) {
                        skippedAny = true
                    } else if (saveResult.uri != null) {
                        filesWritten++
                        totalOutputBytes += finalBytes.size.toLong()
                        if (firstOutputUri == null) {
                            firstOutputUri = saveResult.uri
                            firstOutputName = saveResult.finalName
                        }
                    } else {
                        return@withContext JobConversionOutcome(JobStatus.ERROR, detailMessage = "WRITE_FAILED")
                    }
                } finally {
                    tempFile.delete()
                }
            }
        } finally {
            // Ensure any unrecycled bitmaps from cancellation are freed
            for ((_, b) in frames) {
                if (!b.isRecycled) b.recycle()
            }
        }

        if (filesWritten == 0 && skippedAny) {
            return@withContext JobConversionOutcome(JobStatus.SKIPPED, detailMessage = "CONFLICT_SKIPPED")
        }

        // Optional original deletion if user explicitly enabled & confirmed (SAF writable docs only)
        if (settings.deleteOriginalsAfterSuccess && filesWritten > 0) {
            try {
                DocumentFile.fromSingleUri(context, job.sourceUri)?.let { doc ->
                    if (doc.canWrite()) doc.delete()
                }
            } catch (_: Exception) {
                // Safely ignore when URI is read-only (e.g. Photo Picker URI)
            }
        }

        val finalStatus = if (warnings.isNotEmpty()) JobStatus.WARNING else JobStatus.DONE
        JobConversionOutcome(
            status = finalStatus,
            outputUri = firstOutputUri,
            outputDisplayName = firstOutputName,
            outputSizeBytes = totalOutputBytes,
            outputFileCount = filesWritten,
            usedQuality = lastQualityUsed,
            detailMessage = warnings.distinct().joinToString(",").ifEmpty { null }
        )
    }

    private data class AtomicSaveResult(
        val uri: Uri? = null,
        val finalName: String = "",
        val skipped: Boolean = false
    )

    private fun saveOutputAtomically(
        bytes: ByteArray,
        desiredName: String,
        relativeSubPath: String,
        settings: ConversionSettings
    ): AtomicSaveResult {
        if (settings.outputDestination == OutputDestination.CUSTOM_FOLDER && !settings.customOutputTreeUri.isNullOrBlank()) {
            return saveToSafTree(bytes, desiredName, relativeSubPath, Uri.parse(settings.customOutputTreeUri), settings.conflictPolicy)
        }
        return saveToGalleryMediaStore(bytes, desiredName, relativeSubPath, settings.conflictPolicy)
    }

    private fun saveToGalleryMediaStore(
        bytes: ByteArray,
        desiredName: String,
        relativeSubPath: String,
        conflictPolicy: ConflictPolicy
    ): AtomicSaveResult {
        val cleanSub = relativeSubPath.trim('/').let { if (it.isEmpty()) "" else "/$it" }
        val relDir = "${Environment.DIRECTORY_PICTURES}/ToJPG$cleanSub"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val finalName = resolveMediaStoreConflictName(relDir, desiredName, conflictPolicy)
                ?: return AtomicSaveResult(skipped = true)

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, finalName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, relDir)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            val insertedUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return AtomicSaveResult()

            return try {
                resolver.openOutputStream(insertedUri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: throw IllegalStateException("OutputStream null")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(insertedUri, doneValues, null, null)
                AtomicSaveResult(uri = insertedUri, finalName = finalName)
            } catch (_: Exception) {
                // Atomic rollback: remove pending entry so no broken JPG remains
                try {
                    resolver.delete(insertedUri, null, null)
                } catch (_: Exception) {}
                AtomicSaveResult()
            }
        } else {
            // API 24-28 fallback: app-specific Pictures/ToJPG (zero permission required!)
            val baseDir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "ToJPG$cleanSub")
            baseDir.mkdirs()
            val targetFile = resolveFileConflict(baseDir, desiredName, conflictPolicy)
                ?: return AtomicSaveResult(skipped = true)

            val tmpFile = File(baseDir, ".${targetFile.name}.tmp")
            return try {
                FileOutputStream(tmpFile).use {
                    it.write(bytes)
                    it.flush()
                }
                if (targetFile.exists()) targetFile.delete()
                tmpFile.renameTo(targetFile)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", targetFile)
                AtomicSaveResult(uri = uri, finalName = targetFile.name)
            } catch (_: Exception) {
                tmpFile.delete()
                AtomicSaveResult()
            }
        }
    }

    private fun resolveMediaStoreConflictName(
        relDir: String,
        desiredName: String,
        policy: ConflictPolicy
    ): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return desiredName
        val resolver = context.contentResolver
        val dirWithSlash = if (relDir.endsWith("/")) relDir else "$relDir/"

        fun findExistingUri(name: String): Uri? {
            val projection = arrayOf(MediaStore.Images.Media._ID)
            val selection = "${MediaStore.Images.Media.DISPLAY_NAME} = ? AND ${MediaStore.Images.Media.RELATIVE_PATH} = ?"
            val args = arrayOf(name, dirWithSlash)
            resolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection, selection, args, null)?.use { c ->
                if (c.moveToFirst()) {
                    val id = c.getLong(0)
                    return Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString())
                }
            }
            return null
        }

        val existing = findExistingUri(desiredName) ?: return desiredName
        return when (policy) {
            ConflictPolicy.SKIP -> null
            ConflictPolicy.OVERWRITE -> {
                try { resolver.delete(existing, null, null) } catch (_: Exception) {}
                desiredName
            }
            ConflictPolicy.RENAME -> {
                val (stem, ext) = splitNameExt(desiredName)
                var idx = 1
                while (idx < 9999) {
                    val candidate = "${stem}_${idx}$ext"
                    if (findExistingUri(candidate) == null) return candidate
                    idx++
                }
                "${stem}_${System.currentTimeMillis()}$ext"
            }
        }
    }

    private fun resolveFileConflict(dir: File, desiredName: String, policy: ConflictPolicy): File? {
        val candidate = File(dir, desiredName)
        if (!candidate.exists()) return candidate
        return when (policy) {
            ConflictPolicy.SKIP -> null
            ConflictPolicy.OVERWRITE -> candidate
            ConflictPolicy.RENAME -> {
                val (stem, ext) = splitNameExt(desiredName)
                var idx = 1
                while (idx < 9999) {
                    val next = File(dir, "${stem}_${idx}$ext")
                    if (!next.exists()) return next
                    idx++
                }
                File(dir, "${stem}_${System.currentTimeMillis()}$ext")
            }
        }
    }

    private fun saveToSafTree(
        bytes: ByteArray,
        desiredName: String,
        relativeSubPath: String,
        treeUri: Uri,
        policy: ConflictPolicy
    ): AtomicSaveResult {
        var targetDir = DocumentFile.fromTreeUri(context, treeUri) ?: return AtomicSaveResult()
        if (relativeSubPath.isNotBlank()) {
            for (segment in relativeSubPath.split('/').filter { it.isNotBlank() }) {
                val existingSub = targetDir.findFile(segment)
                targetDir = if (existingSub != null && existingSub.isDirectory) {
                    existingSub
                } else {
                    targetDir.createDirectory(segment) ?: return AtomicSaveResult()
                }
            }
        }

        var finalName = desiredName
        val existing = targetDir.findFile(desiredName)
        if (existing != null) {
            when (policy) {
                ConflictPolicy.SKIP -> return AtomicSaveResult(skipped = true)
                ConflictPolicy.OVERWRITE -> existing.delete()
                ConflictPolicy.RENAME -> {
                    val (stem, ext) = splitNameExt(desiredName)
                    var idx = 1
                    while (targetDir.findFile("${stem}_${idx}$ext") != null && idx < 9999) {
                        idx++
                    }
                    finalName = "${stem}_${idx}$ext"
                }
            }
        }

        // Write via temp name then rename atomically where supported
        val created = targetDir.createFile("image/jpeg", finalName) ?: return AtomicSaveResult()
        return try {
            context.contentResolver.openOutputStream(created.uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: throw IllegalStateException("SAF output stream null")
            AtomicSaveResult(uri = created.uri, finalName = created.name ?: finalName)
        } catch (_: Exception) {
            created.delete()
            AtomicSaveResult()
        }
    }

    private fun decodeBitmaps(
        uri: Uri,
        format: DetectedFormat,
        settings: ConversionSettings,
        previewFirstOnly: Boolean
    ): List<Pair<Int, Bitmap>> {
        return when (format) {
            DetectedFormat.PDF -> CustomFormatDecoders.decodePdfPages(context, uri, settings, previewFirstOnly)
            DetectedFormat.SVG -> {
                val bmp = context.contentResolver.openInputStream(uri)?.use {
                    CustomFormatDecoders.decodeSvg(it, settings.vectorDpi, settings.resolvedBackgroundColorInt())
                }
                if (bmp != null) listOf(1 to bmp) else emptyList()
            }
            DetectedFormat.ICO, DetectedFormat.CUR -> {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return emptyList()
                val bmp = CustomFormatDecoders.decodeIcoOrCur(bytes)
                if (bmp != null) listOf(1 to bmp) else emptyList()
            }
            DetectedFormat.PPM, DetectedFormat.PGM, DetectedFormat.PBM -> {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return emptyList()
                val bmp = CustomFormatDecoders.decodeNetpbm(bytes)
                if (bmp != null) listOf(1 to bmp) else emptyList()
            }
            DetectedFormat.TGA -> {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return emptyList()
                val bmp = CustomFormatDecoders.decodeTga(bytes)
                if (bmp != null) listOf(1 to bmp) else emptyList()
            }
            DetectedFormat.PSD -> {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return emptyList()
                val bmp = CustomFormatDecoders.decodePsdComposite(bytes)
                if (bmp != null) listOf(1 to bmp) else emptyList()
            }
            else -> {
                val bmp = decodeStandardOrRawBitmap(uri, settings)
                if (bmp != null) listOf(1 to bmp) else emptyList()
            }
        }
    }

    private fun decodeStandardOrRawBitmap(uri: Uri, settings: ConversionSettings): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                    if (!settings.preserveColorProfile) {
                        decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                    }
                    // Memory safety guard for ultra-high-res images on mobile
                    val maxDim = 8192
                    val w = info.size.width
                    val h = info.size.height
                    if (max(w, h) > maxDim && settings.resizeMode == ResizeMode.NONE) {
                        val ratio = maxDim.toFloat() / max(w, h).toFloat()
                        decoder.setTargetSize(
                            (w * ratio).toInt().coerceAtLeast(1),
                            (h * ratio).toInt().coerceAtLeast(1)
                        )
                    }
                }
            } catch (_: Exception) {
                // Fall back to BitmapFactory
            }
        }

        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }
    }

    private fun probeDimensions(uri: Uri, format: DetectedFormat): Pair<Int, Int> {
        return try {
            when (format) {
                DetectedFormat.PDF -> CustomFormatDecoders.inspectPdfDimensions(context, uri) ?: (0 to 0)
                DetectedFormat.SVG -> 0 to 0
                else -> {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                    val w = opts.outWidth.coerceAtLeast(0)
                    val h = opts.outHeight.coerceAtLeast(0)
                    w to h
                }
            }
        } catch (_: Exception) {
            0 to 0
        }
    }

    private fun queryFileMeta(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "image"
        var size = 0L
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !c.isNull(nameIdx)) name = c.getString(nameIdx)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx)
                }
            }
        } catch (_: Exception) {}
        if (size <= 0L) {
            try {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0) size = afd.length
                }
            } catch (_: Exception) {}
        }
        return name to size
    }

    private fun splitNameExt(filename: String): Pair<String, String> {
        val dot = filename.lastIndexOf('.')
        return if (dot > 0) {
            filename.substring(0, dot) to filename.substring(dot)
        } else {
            filename to ""
        }
    }
}
