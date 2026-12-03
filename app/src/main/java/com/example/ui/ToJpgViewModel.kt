package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.AppLanguage
import com.example.core.BatchReport
import com.example.core.BuiltInPresets
import com.example.core.ConversionEngine
import com.example.core.ConversionJob
import com.example.core.ConversionPreset
import com.example.core.ConversionSettings
import com.example.core.FormatSignatureDetector
import com.example.core.JobStatus
import com.example.core.PreviewComparisonData
import com.example.core.QueueSortOrder
import com.example.core.ReportRow
import com.example.core.SessionLogEntry
import com.example.data.SettingsRepository
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

data class SnackbarNotice(
    val id: Long = System.nanoTime(),
    val resId: Int,
    val formatArg: Int? = null
)

data class ToJpgUiState(
    val queue: List<ConversionJob> = emptyList(),
    val sortOrder: QueueSortOrder = QueueSortOrder.ADDED,
    val settings: ConversionSettings = ConversionSettings(),
    val builtInPresets: List<ConversionPreset> = BuiltInPresets.list(),
    val customPresets: List<ConversionPreset> = emptyList(),
    val activePresetId: String? = null,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.RUSSIAN,
    val isScanningFiles: Boolean = false,
    val isConverting: Boolean = false,
    val processedCount: Int = 0,
    val totalBatchCount: Int = 0,
    val previewJob: ConversionJob? = null,
    val previewData: PreviewComparisonData? = null,
    val isPreviewCalculating: Boolean = false,
    val latestReport: BatchReport? = null,
    val showReportDialog: Boolean = false,
    val showDeleteOriginalsConfirm: Boolean = false,
    val sessionLogs: List<SessionLogEntry> = emptyList(),
    val snackbarNotice: SnackbarNotice? = null
) {
    val sortedQueue: List<ConversionJob>
        get() = when (sortOrder) {
            QueueSortOrder.ADDED -> queue.sortedBy { it.addedOrder }
            QueueSortOrder.NAME -> queue.sortedBy { it.displayName.lowercase(Locale.ROOT) }
            QueueSortOrder.FORMAT -> queue.sortedBy { it.detectedFormat.displayName }
            QueueSortOrder.SIZE -> queue.sortedByDescending { it.sourceSizeBytes }
            QueueSortOrder.STATUS -> queue.sortedBy { it.status.ordinal }
            QueueSortOrder.SAVINGS -> queue.sortedByDescending { it.savingsPercent ?: Int.MIN_VALUE }
        }

    val convertibleCount: Int
        get() = queue.count { it.isConvertible }

    val failedCount: Int
        get() = queue.count { it.status == JobStatus.ERROR || it.status == JobStatus.CANCELLED }

    val completedCount: Int
        get() = queue.count { it.status == JobStatus.DONE || it.status == JobStatus.WARNING }

    val batchProgress: Float
        get() = if (totalBatchCount > 0) (processedCount.toFloat() / totalBatchCount.toFloat()).coerceIn(0f, 1f) else 0f
}

class ToJpgViewModel(application: Application) : AndroidViewModel(application) {

    private val engine = ConversionEngine(application)
    private val repository = SettingsRepository(application)

    private val _uiState = MutableStateFlow(ToJpgUiState())
    val uiState: StateFlow<ToJpgUiState> = _uiState.asStateFlow()

    private var batchJob: Job? = null
    private var previewDebounceJob: Job? = null

    init {
        viewModelScope.launch {
            val persisted = repository.stateFlow.first()
            _uiState.update {
                it.copy(
                    settings = persisted.settings,
                    customPresets = persisted.customPresets,
                    activePresetId = persisted.activePresetId,
                    themeMode = persisted.themeMode,
                    language = persisted.language
                )
            }
        }
    }

    fun dismissSnackbar() {
        _uiState.update { it.copy(snackbarNotice = null) }
    }

    private fun postNotice(resId: Int, arg: Int? = null) {
        _uiState.update { it.copy(snackbarNotice = SnackbarNotice(resId = resId, formatArg = arg)) }
    }

    // --- Adding files, folders, clipboard, share intents (TZ 4.1) ---

    fun addUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningFiles = true) }
            val existing = _uiState.value.queue.map { it.sourceUri.toString() }.toHashSet()
            var duplicatesSkipped = 0
            val added = mutableListOf<ConversionJob>()

            for (uri in uris) {
                val uriStr = uri.toString()
                if (uriStr in existing) {
                    duplicatesSkipped++
                    continue
                }
                existing.add(uriStr)
                val job = engine.inspectUri(uri = uri, explicitlyAdded = true)
                if (job != null) {
                    added.add(job)
                }
            }

            _uiState.update { state ->
                state.copy(
                    queue = state.queue + added,
                    isScanningFiles = false
                )
            }
            if (duplicatesSkipped > 0 && added.isEmpty()) {
                postNotice(R.string.msg_duplicates_skipped)
            }
        }
    }

    fun addFolderTree(treeUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningFiles = true) }
            val existing = _uiState.value.queue.map { it.sourceUri.toString() }.toHashSet()
            val includeSubs = _uiState.value.settings.includeSubfoldersOnImport
            val scanned = engine.scanFolderTree(treeUri, includeSubs, existing)
            _uiState.update { state ->
                state.copy(
                    queue = state.queue + scanned,
                    isScanningFiles = false
                )
            }
            if (scanned.isNotEmpty()) {
                postNotice(R.string.msg_folder_added, scanned.size)
            } else {
                postNotice(R.string.msg_folder_empty)
            }
        }
    }

    fun pasteFromClipboard() {
        val ctx = getApplication<Application>()
        val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = clipboard?.primaryClip
        if (clip == null || clip.itemCount == 0) {
            postNotice(R.string.msg_no_clipboard_image)
            return
        }

        val item = clip.getItemAt(0)
        val uri = item.uri
        if (uri == null) {
            postNotice(R.string.msg_no_clipboard_image)
            return
        }

        viewModelScope.launch {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val copiedUri = withContext(Dispatchers.IO) {
                try {
                    val target = File(ctx.cacheDir, "clipboard_$timestamp")
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(target).use { output -> input.copyTo(output) }
                    } ?: return@withContext null
                    FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", target)
                } catch (_: Exception) {
                    null
                }
            }

            if (copiedUri == null) {
                postNotice(R.string.msg_no_clipboard_image)
                return@launch
            }

            val inspected = engine.inspectUri(copiedUri, explicitlyAdded = true)
            if (inspected != null) {
                val renamed = inspected.copy(displayName = "clipboard_$timestamp")
                _uiState.update { it.copy(queue = it.queue + renamed) }
            } else {
                postNotice(R.string.msg_no_clipboard_image)
            }
        }
    }

    // --- Queue operations (TZ 4.2) ---

    fun setSortOrder(order: QueueSortOrder) {
        _uiState.update { it.copy(sortOrder = order) }
    }

    fun removeJob(jobId: String) {
        _uiState.update { it.copy(queue = it.queue.filterNot { j -> j.id == jobId }) }
    }

    fun clearAll() {
        if (_uiState.value.isConverting) return
        _uiState.update { it.copy(queue = emptyList()) }
    }

    fun clearCompleted() {
        _uiState.update { state ->
            state.copy(queue = state.queue.filterNot { it.status == JobStatus.DONE || it.status == JobStatus.WARNING })
        }
    }

    fun retryFailed() {
        if (_uiState.value.isConverting) return
        _uiState.update { state ->
            state.copy(
                queue = state.queue.map { job ->
                    if (job.status == JobStatus.ERROR || job.status == JobStatus.CANCELLED) {
                        job.copy(status = JobStatus.PENDING, detailMessage = null)
                    } else job
                }
            )
        }
        requestStartConversion()
    }

    // --- Settings & Presets (TZ 4.3-4.10, 4.12) ---

    fun updateSettings(transform: (ConversionSettings) -> ConversionSettings) {
        val updated = transform(_uiState.value.settings)
        _uiState.update { it.copy(settings = updated, activePresetId = null) }
        viewModelScope.launch { repository.saveSettings(updated, null) }

        // If Before/After preview is currently open, recalculate with 300ms debounce (TZ 4.11)
        val previewJob = _uiState.value.previewJob
        if (previewJob != null) {
            schedulePreviewCalculation(previewJob, updated, debounceMs = 300L)
        }
    }

    fun setCustomOutputFolder(treeUri: Uri) {
        val label = DocumentFile.fromTreeUri(getApplication(), treeUri)?.name ?: treeUri.lastPathSegment
        updateSettings {
            it.copy(
                outputDestination = com.example.core.OutputDestination.CUSTOM_FOLDER,
                customOutputTreeUri = treeUri.toString(),
                customOutputFolderLabel = label
            )
        }
    }

    fun applyPreset(preset: ConversionPreset) {
        // Keep user's selected output destination/folder & thread limit while applying conversion profile
        val current = _uiState.value.settings
        val merged = preset.settings.copy(
            outputDestination = current.outputDestination,
            customOutputTreeUri = current.customOutputTreeUri,
            customOutputFolderLabel = current.customOutputFolderLabel,
            keepSubfolderStructure = current.keepSubfolderStructure,
            filenameTemplate = current.filenameTemplate,
            fileExtension = current.fileExtension,
            conflictPolicy = current.conflictPolicy,
            includeSubfoldersOnImport = current.includeSubfoldersOnImport,
            workerThreads = current.workerThreads,
            maxMegapixelsLimit = current.maxMegapixelsLimit
        )
        _uiState.update { it.copy(settings = merged, activePresetId = preset.id) }
        viewModelScope.launch { repository.saveSettings(merged, preset.id) }
    }

    fun createCustomPreset(name: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val preset = ConversionPreset(
            id = "custom_${UUID.randomUUID()}",
            name = cleanName,
            isBuiltIn = false,
            settings = _uiState.value.settings
        )
        val updated = _uiState.value.customPresets + preset
        _uiState.update { it.copy(customPresets = updated, activePresetId = preset.id) }
        viewModelScope.launch {
            repository.saveCustomPresets(updated)
            repository.saveSettings(_uiState.value.settings, preset.id)
        }
    }

    fun renameCustomPreset(presetId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val updated = _uiState.value.customPresets.map {
            if (it.id == presetId) it.copy(name = clean) else it
        }
        _uiState.update { it.copy(customPresets = updated) }
        viewModelScope.launch { repository.saveCustomPresets(updated) }
    }

    fun deleteCustomPreset(presetId: String) {
        val updated = _uiState.value.customPresets.filterNot { it.id == presetId }
        val active = if (_uiState.value.activePresetId == presetId) null else _uiState.value.activePresetId
        _uiState.update { it.copy(customPresets = updated, activePresetId = active) }
        viewModelScope.launch { repository.saveCustomPresets(updated) }
    }

    fun exportPresetsToClipboard() {
        val allPresets = _uiState.value.customPresets.ifEmpty { _uiState.value.builtInPresets }
        val json = repository.exportPresetsToJson(allPresets)
        val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("ToJPG Presets JSON", json))
        postNotice(R.string.preset_json_copied)
    }

    fun importPresetsFromJson(rawJson: String) {
        val imported = repository.importPresetsFromJson(rawJson)
        if (imported.isNullOrEmpty()) {
            postNotice(R.string.preset_json_invalid)
            return
        }
        val updated = _uiState.value.customPresets + imported
        _uiState.update { it.copy(customPresets = updated) }
        viewModelScope.launch { repository.saveCustomPresets(updated) }
        postNotice(R.string.preset_json_imported, imported.size)
    }

    fun setThemeMode(mode: AppThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
        viewModelScope.launch { repository.saveThemeMode(mode) }
    }

    fun setLanguage(language: AppLanguage) {
        _uiState.update { it.copy(language = language) }
        viewModelScope.launch { repository.saveLanguage(language) }
    }

    // --- Before / After Preview with 300ms Debounce (TZ 4.11) ---

    fun openPreview(job: ConversionJob) {
        _uiState.update { it.copy(previewJob = job, previewData = null, isPreviewCalculating = true) }
        schedulePreviewCalculation(job, _uiState.value.settings, debounceMs = 0L)
    }

    fun closePreview() {
        previewDebounceJob?.cancel()
        _uiState.update { it.copy(previewJob = null, previewData = null, isPreviewCalculating = false) }
    }

    private fun schedulePreviewCalculation(
        job: ConversionJob,
        settings: ConversionSettings,
        debounceMs: Long
    ) {
        previewDebounceJob?.cancel()
        previewDebounceJob = viewModelScope.launch {
            _uiState.update { it.copy(isPreviewCalculating = true) }
            if (debounceMs > 0L) delay(debounceMs)
            val data = engine.generatePreview(job, settings)
            _uiState.update { it.copy(previewData = data, isPreviewCalculating = false) }
        }
    }

    // --- Batch Conversion Execution (TZ 4.2, 6.1, 6.3, 4.13) ---

    fun requestStartConversion() {
        val state = _uiState.value
        if (state.isConverting) return
        val targets = state.queue.filter { it.isConvertible }
        if (targets.isEmpty()) return

        if (state.settings.deleteOriginalsAfterSuccess) {
            _uiState.update { it.copy(showDeleteOriginalsConfirm = true) }
        } else {
            startConversionInternal()
        }
    }

    fun confirmDeleteOriginalsAndStart() {
        _uiState.update { it.copy(showDeleteOriginalsConfirm = false) }
        startConversionInternal()
    }

    fun dismissDeleteOriginalsConfirm() {
        _uiState.update { it.copy(showDeleteOriginalsConfirm = false) }
    }

    fun cancelConversion() {
        batchJob?.cancel()
    }

    fun dismissReportDialog() {
        _uiState.update { it.copy(showReportDialog = false) }
    }

    private fun startConversionInternal() {
        val currentSettings = _uiState.value.settings
        val targets = _uiState.value.sortedQueue.filter { it.isConvertible }
        if (targets.isEmpty()) return

        batchJob?.cancel()
        batchJob = viewModelScope.launch {
            val startTime = SystemClock.elapsedRealtime()
            val total = targets.size
            val doneCounter = AtomicInteger(0)
            val semaphore = Semaphore(currentSettings.workerThreads.coerceIn(1, 8))

            _uiState.update {
                it.copy(
                    isConverting = true,
                    processedCount = 0,
                    totalBatchCount = total,
                    showReportDialog = false
                )
            }

            try {
                targets.mapIndexed { index, job ->
                    async(Dispatchers.Default) {
                        semaphore.withPermit {
                            updateJobInQueue(job.id) { it.copy(status = JobStatus.PROCESSING, detailMessage = null) }
                            val outcome = engine.convertJob(job, currentSettings, jobCounter = index + 1)
                            updateJobInQueue(job.id) {
                                it.copy(
                                    status = outcome.status,
                                    outputUri = outcome.outputUri,
                                    outputDisplayName = outcome.outputDisplayName,
                                    outputSizeBytes = outcome.outputSizeBytes,
                                    outputFileCount = outcome.outputFileCount,
                                    usedQuality = outcome.usedQuality,
                                    detailMessage = outcome.detailMessage
                                )
                            }
                            appendLog(job.displayName, outcome.status, outcome.detailMessage ?: outcome.outputDisplayName.orEmpty())
                            val progress = doneCounter.incrementAndGet()
                            _uiState.update { it.copy(processedCount = progress) }
                        }
                    }
                }.awaitAll()
            } catch (_: CancellationException) {
                // Mark remaining processing or pending targets from this batch as CANCELLED
                val targetIds = targets.map { it.id }.toSet()
                _uiState.update { state ->
                    state.copy(
                        queue = state.queue.map { j ->
                            if (j.id in targetIds && (j.status == JobStatus.PROCESSING || j.status == JobStatus.PENDING)) {
                                j.copy(status = JobStatus.CANCELLED)
                            } else j
                        }
                    )
                }
            } finally {
                val duration = SystemClock.elapsedRealtime() - startTime
                val targetIds = targets.map { it.id }.toSet()
                val finalJobs = _uiState.value.queue.filter { it.id in targetIds }

                val report = BatchReport(
                    totalProcessed = finalJobs.size,
                    successCount = finalJobs.count { it.status == JobStatus.DONE },
                    warningCount = finalJobs.count { it.status == JobStatus.WARNING },
                    skippedCount = finalJobs.count { it.status == JobStatus.SKIPPED },
                    errorCount = finalJobs.count { it.status == JobStatus.ERROR || it.status == JobStatus.UNSUPPORTED || it.status == JobStatus.NOT_IMAGE },
                    cancelledCount = finalJobs.count { it.status == JobStatus.CANCELLED },
                    totalSourceBytes = finalJobs.filter { it.status == JobStatus.DONE || it.status == JobStatus.WARNING }
                        .sumOf { it.sourceSizeBytes },
                    totalOutputBytes = finalJobs.filter { it.status == JobStatus.DONE || it.status == JobStatus.WARNING }
                        .sumOf { it.outputSizeBytes },
                    durationMs = duration,
                    rows = finalJobs.map { j ->
                        ReportRow(
                            fileName = j.displayName,
                            format = j.detectedFormat.displayName,
                            resolution = if (j.width > 0 && j.height > 0) "${j.width}x${j.height}" else "-",
                            sourceBytes = j.sourceSizeBytes,
                            outputBytes = j.outputSizeBytes,
                            status = j.status,
                            message = j.detailMessage.orEmpty()
                        )
                    }
                )

                _uiState.update {
                    it.copy(
                        isConverting = false,
                        latestReport = report,
                        showReportDialog = true
                    )
                }
            }
        }
    }

    private fun updateJobInQueue(jobId: String, transform: (ConversionJob) -> ConversionJob) {
        _uiState.update { state ->
            state.copy(queue = state.queue.map { if (it.id == jobId) transform(it) else it })
        }
    }

    private fun appendLog(fileName: String, status: JobStatus, message: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val entry = SessionLogEntry(ts, fileName, status, message)
        _uiState.update { state ->
            state.copy(sessionLogs = (listOf(entry) + state.sessionLogs).take(150))
        }
    }

    fun buildPlainTextReport(report: BatchReport): String = buildString {
        appendLine("ToJPG Conversion Report")
        appendLine("Success: ${report.successCount} | Warnings: ${report.warningCount} | Skipped: ${report.skippedCount} | Errors: ${report.errorCount}")
        appendLine("Before: ${FormatSignatureDetector.formatBytes(report.totalSourceBytes)} -> After: ${FormatSignatureDetector.formatBytes(report.totalOutputBytes)} (${report.savingsPercent}% saved)")
        appendLine("Duration: ${FormatSignatureDetector.formatDuration(report.durationMs)}")
        appendLine("---")
        for (row in report.rows) {
            appendLine("${row.fileName} [${row.format}, ${row.resolution}] -> ${row.status.name} (${FormatSignatureDetector.formatBytes(row.sourceBytes)} -> ${FormatSignatureDetector.formatBytes(row.outputBytes)}) ${row.message}")
        }
    }

    fun copyReportToClipboard(report: BatchReport) {
        val text = buildPlainTextReport(report)
        val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("ToJPG Report", text))
        postNotice(R.string.report_copied)
    }

    fun createCsvReportFileUri(report: BatchReport): Uri? {
        val ctx = getApplication<Application>()
        return try {
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val csvFile = File(ctx.cacheDir, "tojpg_log_$ts.csv")
            csvFile.writeText(
                buildString {
                    appendLine("FileName,Format,Resolution,SourceBytes,OutputBytes,Status,Message")
                    for (r in report.rows) {
                        val safeName = "\"${r.fileName.replace("\"", "\"\"")}\""
                        val safeMsg = "\"${r.message.replace("\"", "\"\"")}\""
                        appendLine("$safeName,${r.format},${r.resolution},${r.sourceBytes},${r.outputBytes},${r.status.name},$safeMsg")
                    }
                },
                Charsets.UTF_8
            )
            FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", csvFile)
        } catch (_: Exception) {
            null
        }
    }
}
