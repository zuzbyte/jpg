package com.example.core

import android.net.Uri
import androidx.compose.runtime.Immutable

enum class FormatGroup {
    RASTER, MODERN, JPEG, RAW, LAYERED, VECTOR, OTHER
}

enum class DetectedFormat(
    val displayName: String,
    val group: FormatGroup,
    val isSupported: Boolean = true,
    val isMultiFrameCapable: Boolean = false,
    val isVectorOrDoc: Boolean = false,
    val isRaw: Boolean = false
) {
    PNG("PNG", FormatGroup.RASTER),
    APNG("APNG", FormatGroup.RASTER, isMultiFrameCapable = true),
    BMP("BMP", FormatGroup.RASTER),
    GIF("GIF", FormatGroup.RASTER, isMultiFrameCapable = true),
    TIFF("TIFF", FormatGroup.RASTER, isMultiFrameCapable = true),
    ICO("ICO", FormatGroup.RASTER),
    CUR("CUR", FormatGroup.RASTER),
    WEBP("WebP", FormatGroup.MODERN, isMultiFrameCapable = true),
    HEIC("HEIC", FormatGroup.MODERN),
    HEIF("HEIF", FormatGroup.MODERN),
    AVIF("AVIF", FormatGroup.MODERN),
    JXL("JXL", FormatGroup.MODERN, isSupported = false),
    JP2("JP2", FormatGroup.MODERN, isSupported = false),
    JPEG("JPEG", FormatGroup.JPEG),
    DNG("DNG", FormatGroup.RAW, isRaw = true),
    CR2("CR2", FormatGroup.RAW, isRaw = true),
    CR3("CR3", FormatGroup.RAW, isRaw = true),
    NEF("NEF", FormatGroup.RAW, isRaw = true),
    ARW("ARW", FormatGroup.RAW, isRaw = true),
    ORF("ORF", FormatGroup.RAW, isRaw = true),
    RW2("RW2", FormatGroup.RAW, isRaw = true),
    RAF("RAF", FormatGroup.RAW, isRaw = true),
    PSD("PSD", FormatGroup.LAYERED),
    SVG("SVG", FormatGroup.VECTOR, isVectorOrDoc = true),
    PDF("PDF", FormatGroup.VECTOR, isMultiFrameCapable = true, isVectorOrDoc = true),
    TGA("TGA", FormatGroup.OTHER),
    PPM("PPM", FormatGroup.OTHER),
    PGM("PGM", FormatGroup.OTHER),
    PBM("PBM", FormatGroup.OTHER),
    EXR("EXR", FormatGroup.OTHER, isSupported = false),
    HDR("HDR", FormatGroup.OTHER, isSupported = false),
    QOI("QOI", FormatGroup.OTHER, isSupported = false),
    DDS("DDS", FormatGroup.OTHER, isSupported = false),
    UNKNOWN("UNKNOWN", FormatGroup.OTHER, isSupported = false);

    val isImageOrDocument: Boolean
        get() = this != UNKNOWN
}

enum class ChromaSubsampling(val label: String) {
    AUTO("AUTO"),
    S444("4:4:4"),
    S422("4:2:2"),
    S420("4:2:0")
}

enum class EncoderProfile {
    STANDARD, ENHANCED
}

enum class BackgroundMode {
    WHITE, BLACK, CUSTOM
}

enum class MetadataMode {
    ALL, NO_GPS, STRIP_ALL
}

enum class MultiFrameMode {
    FIRST_ONLY, ALL_PAGES, PAGE_RANGE
}

enum class ResizeMode {
    NONE, LONG_EDGE, WIDTH, HEIGHT, PERCENT, FIT_BOX
}

enum class OutputDestination {
    GALLERY, CUSTOM_FOLDER
}

enum class ConflictPolicy {
    RENAME, OVERWRITE, SKIP
}

enum class AppLanguage(val code: String) {
    RUSSIAN("ru"), ENGLISH("en")
}

enum class QueueSortOrder {
    ADDED, NAME, FORMAT, SIZE, STATUS, SAVINGS
}

@Immutable
data class ConversionSettings(
    // JPEG Parameters (4.3)
    val quality: Int = 90,
    val targetSizeEnabled: Boolean = false,
    val targetSizeKb: Int = 300,
    val minQualityFloor: Int = 40,
    val subsampling: ChromaSubsampling = ChromaSubsampling.AUTO,
    val progressive: Boolean = false,
    val optimizeHuffman: Boolean = true,
    val encoderProfile: EncoderProfile = EncoderProfile.ENHANCED,

    // Transparency & Color (4.4, 4.5)
    val backgroundMode: BackgroundMode = BackgroundMode.WHITE,
    val customBackgroundHex: String = "#FFFFFF",
    val grayscale: Boolean = false,
    val preserveColorProfile: Boolean = true,
    val exposureEv: Float = 0f,

    // Orientation & Metadata (4.6)
    val autoRotateExif: Boolean = true,
    val metadataMode: MetadataMode = MetadataMode.NO_GPS,
    val preserveTimestamps: Boolean = true,

    // Multi-frame, Vector, RAW (4.7, 4.8)
    val multiFrameMode: MultiFrameMode = MultiFrameMode.FIRST_ONLY,
    val pageRangeSpec: String = "1-3",
    val vectorDpi: Int = 300,
    val rawUseEmbeddedPreview: Boolean = false,

    // Resize (4.9)
    val resizeMode: ResizeMode = ResizeMode.NONE,
    val resizeValue: Int = 2048,
    val resizeBoxWidth: Int = 1920,
    val resizeBoxHeight: Int = 1080,
    val noUpscale: Boolean = true,

    // Output & Naming (4.10)
    val outputDestination: OutputDestination = OutputDestination.GALLERY,
    val customOutputTreeUri: String? = null,
    val customOutputFolderLabel: String? = null,
    val keepSubfolderStructure: Boolean = true,
    val filenameTemplate: String = "{name}",
    val fileExtension: String = ".jpg",
    val conflictPolicy: ConflictPolicy = ConflictPolicy.RENAME,
    val deleteOriginalsAfterSuccess: Boolean = false,

    // Folder import & performance / safety (4.1, 6.1, 6.4)
    val includeSubfoldersOnImport: Boolean = true,
    val workerThreads: Int = Runtime.getRuntime().availableProcessors().coerceIn(2, 8),
    val maxMegapixelsLimit: Int = 200
) {
    fun resolvedBackgroundColorInt(): Int {
        return when (backgroundMode) {
            BackgroundMode.WHITE -> 0xFFFFFFFF.toInt()
            BackgroundMode.BLACK -> 0xFF000000.toInt()
            BackgroundMode.CUSTOM -> parseHexColorOrWhite(customBackgroundHex)
        }
    }

    companion object {
        fun parseHexColorOrWhite(hex: String): Int {
            val cleaned = hex.trim().removePrefix("#")
            return try {
                when (cleaned.length) {
                    6 -> (0xFF000000L or cleaned.toLong(16)).toInt()
                    3 -> {
                        val r = cleaned[0].toString().repeat(2)
                        val g = cleaned[1].toString().repeat(2)
                        val b = cleaned[2].toString().repeat(2)
                        (0xFF000000L or "$r$g$b".toLong(16)).toInt()
                    }
                    else -> 0xFFFFFFFF.toInt()
                }
            } catch (_: Exception) {
                0xFFFFFFFF.toInt()
            }
        }
    }
}

@Immutable
data class ConversionPreset(
    val id: String,
    val name: String,
    val description: String = "",
    val isBuiltIn: Boolean = false,
    val settings: ConversionSettings
)

object BuiltInPresets {
    const val ID_MAX_QUALITY = "builtin_max_quality"
    const val ID_WEB = "builtin_web"
    const val ID_MESSENGER = "builtin_messenger"
    const val ID_MIN_SIZE = "builtin_min_size"

    fun list(): List<ConversionPreset> = listOf(
        ConversionPreset(
            id = ID_MAX_QUALITY,
            name = "Максимальное качество",
            isBuiltIn = true,
            settings = ConversionSettings(
                quality = 100,
                targetSizeEnabled = false,
                subsampling = ChromaSubsampling.S444,
                progressive = false,
                metadataMode = MetadataMode.NO_GPS,
                resizeMode = ResizeMode.NONE
            )
        ),
        ConversionPreset(
            id = ID_WEB,
            name = "Для веба",
            isBuiltIn = true,
            settings = ConversionSettings(
                quality = 82,
                targetSizeEnabled = false,
                subsampling = ChromaSubsampling.AUTO,
                progressive = true,
                metadataMode = MetadataMode.STRIP_ALL,
                resizeMode = ResizeMode.LONG_EDGE,
                resizeValue = 2048,
                noUpscale = true
            )
        ),
        ConversionPreset(
            id = ID_MESSENGER,
            name = "Для почты и мессенджеров",
            isBuiltIn = true,
            settings = ConversionSettings(
                quality = 75,
                targetSizeEnabled = false,
                subsampling = ChromaSubsampling.S420,
                progressive = false,
                metadataMode = MetadataMode.NO_GPS,
                resizeMode = ResizeMode.LONG_EDGE,
                resizeValue = 1600,
                noUpscale = true
            )
        ),
        ConversionPreset(
            id = ID_MIN_SIZE,
            name = "Минимальный размер",
            isBuiltIn = true,
            settings = ConversionSettings(
                quality = 80,
                targetSizeEnabled = true,
                targetSizeKb = 300,
                minQualityFloor = 40,
                subsampling = ChromaSubsampling.S420,
                metadataMode = MetadataMode.STRIP_ALL,
                resizeMode = ResizeMode.NONE
            )
        )
    )
}

enum class JobStatus {
    PENDING,
    PROCESSING,
    DONE,
    WARNING,
    SKIPPED,
    ERROR,
    CANCELLED,
    NOT_IMAGE,
    UNSUPPORTED
}

@Immutable
data class ConversionJob(
    val id: String,
    val sourceUri: Uri,
    val displayName: String,
    val relativeSubPath: String = "",
    val detectedFormat: DetectedFormat,
    val width: Int = 0,
    val height: Int = 0,
    val sourceSizeBytes: Long = 0L,
    val status: JobStatus = JobStatus.PENDING,
    val outputUri: Uri? = null,
    val outputDisplayName: String? = null,
    val outputSizeBytes: Long = 0L,
    val outputFileCount: Int = 0,
    val usedQuality: Int? = null,
    val detailMessage: String? = null,
    val addedOrder: Long = 0L
) {
    val savingsPercent: Int?
        get() {
            if (sourceSizeBytes <= 0L || outputSizeBytes <= 0L) return null
            val diff = sourceSizeBytes - outputSizeBytes
            return ((diff.toDouble() / sourceSizeBytes.toDouble()) * 100.0).toInt()
        }

    val isConvertible: Boolean
        get() = status == JobStatus.PENDING || status == JobStatus.ERROR ||
            status == JobStatus.CANCELLED || status == JobStatus.SKIPPED
}

@Immutable
data class BatchReport(
    val totalProcessed: Int,
    val successCount: Int,
    val warningCount: Int,
    val skippedCount: Int,
    val errorCount: Int,
    val cancelledCount: Int,
    val totalSourceBytes: Long,
    val totalOutputBytes: Long,
    val durationMs: Long,
    val rows: List<ReportRow>
) {
    val savingsPercent: Int
        get() = if (totalSourceBytes > 0L && totalOutputBytes > 0L) {
            (((totalSourceBytes - totalOutputBytes).toDouble() / totalSourceBytes) * 100.0).toInt()
        } else 0
}

@Immutable
data class ReportRow(
    val fileName: String,
    val format: String,
    val resolution: String,
    val sourceBytes: Long,
    val outputBytes: Long,
    val status: JobStatus,
    val message: String
)

@Immutable
data class SessionLogEntry(
    val timestamp: String,
    val fileName: String,
    val status: JobStatus,
    val message: String
)
