package com.example.ui

import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.BeforeAfterPreviewDialog
import com.example.ui.components.ConversionReportDialog
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.PresetsScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.ToJpgTheme

enum class MainTab {
    QUEUE, SETTINGS, PRESETS, INFO
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToJpgApp(viewModel: ToJpgViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(MainTab.QUEUE) }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addUris(uris)
    }

    // Zero-permission SAF OpenMultipleDocuments for RAW / PDF / SVG / PSD / ICO / any file
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            viewModel.addUris(uris)
        }
    }

    // Zero-permission SAF Folder Picker for importing folders recursively
    val inputFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        treeUri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    it, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.addFolderTree(it)
        }
    }

    // Zero-permission SAF Folder Picker for custom output folder
    val outputFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        treeUri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.setCustomOutputFolder(it)
        }
    }

    // Back navigation from secondary tabs returns cleanly to Queue
    BackHandler(enabled = currentTab != MainTab.QUEUE) {
        currentTab = MainTab.QUEUE
    }

    ToJpgTheme(themeMode = state.themeMode) {
        ProvideLocalizedResources(language = state.language) {
            val localizedRes = LocalAppResources.current

            // Show localized snackbars cleanly
            LaunchedEffect(state.snackbarNotice) {
                val notice = state.snackbarNotice ?: return@LaunchedEffect
                val text = if (notice.formatArg != null) {
                    localizedRes.getString(notice.resId, notice.formatArg)
                } else {
                    localizedRes.getString(notice.resId)
                }
                snackbarHostState.showSnackbar(text)
                viewModel.dismissSnackbar()
            }

            fun openResultUri(uri: Uri) {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "image/jpeg")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, localizedRes.getString(R.string.action_open_result)))
                }
            }

            fun shareResultUri(uri: Uri) {
                runCatching {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, localizedRes.getString(R.string.action_share_result)))
                }
            }

            fun openGallery() {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                    context.startActivity(intent)
                }
            }

            fun shareCsvReport() {
                val report = state.latestReport ?: return
                val csvUri = viewModel.createCsvReportFileUri(report) ?: return
                runCatching {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_STREAM, csvUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, localizedRes.getString(R.string.report_export_csv)))
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isExpanded = maxWidth >= 840.dp
                val ext = LocalExtendedColors.current

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_tojpg_logo_1796285400973),
                                        contentDescription = str(R.string.cd_app_logo),
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Text(
                                        text = str(R.string.app_name),
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                }
                            },
                            actions = {
                                // Quality / Target-size quick indicator pill
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.padding(end = 12.dp)
                                ) {
                                    val pillText = if (state.settings.targetSizeEnabled) {
                                        "≤${state.settings.targetSizeKb} KB"
                                    } else {
                                        "JPG Q${state.settings.quality}"
                                    }
                                    Text(
                                        text = pillText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = ext.surfaceContainerLow
                            )
                        )
                    },
                    bottomBar = {
                        if (!isExpanded) {
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = ext.surfaceContainerLow
                            ) {
                                NavigationBarItem(
                                    selected = currentTab == MainTab.QUEUE,
                                    onClick = { currentTab = MainTab.QUEUE },
                                    icon = {
                                        Icon(
                                            if (currentTab == MainTab.QUEUE) Icons.Filled.PhotoLibrary else Icons.Outlined.PhotoLibrary,
                                            contentDescription = str(R.string.nav_queue)
                                        )
                                    },
                                    label = { Text(str(R.string.nav_queue)) },
                                    modifier = Modifier.testTag("nav_tab_queue")
                                )
                                NavigationBarItem(
                                    selected = currentTab == MainTab.SETTINGS,
                                    onClick = { currentTab = MainTab.SETTINGS },
                                    icon = {
                                        Icon(
                                            if (currentTab == MainTab.SETTINGS) Icons.Filled.Tune else Icons.Outlined.Tune,
                                            contentDescription = str(R.string.nav_settings)
                                        )
                                    },
                                    label = { Text(str(R.string.nav_settings)) },
                                    modifier = Modifier.testTag("nav_tab_settings")
                                )
                                NavigationBarItem(
                                    selected = currentTab == MainTab.PRESETS,
                                    onClick = { currentTab = MainTab.PRESETS },
                                    icon = {
                                        Icon(
                                            if (currentTab == MainTab.PRESETS) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome,
                                            contentDescription = str(R.string.nav_presets)
                                        )
                                    },
                                    label = { Text(str(R.string.nav_presets)) },
                                    modifier = Modifier.testTag("nav_tab_presets")
                                )
                                NavigationBarItem(
                                    selected = currentTab == MainTab.INFO,
                                    onClick = { currentTab = MainTab.INFO },
                                    icon = {
                                        Icon(
                                            if (currentTab == MainTab.INFO) Icons.Filled.Info else Icons.Outlined.Info,
                                            contentDescription = str(R.string.nav_info)
                                        )
                                    },
                                    label = { Text(str(R.string.nav_info)) },
                                    modifier = Modifier.testTag("nav_tab_info")
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (isExpanded) {
                            // Expanded layout: NavigationRail on the left + two-pane Queue/Settings workspace (TZ Section 5)
                            NavigationRail(containerColor = ext.surfaceContainerLow) {
                                NavigationRailItem(
                                    selected = currentTab == MainTab.QUEUE || currentTab == MainTab.SETTINGS,
                                    onClick = { currentTab = MainTab.QUEUE },
                                    icon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = str(R.string.nav_queue)) },
                                    label = { Text(str(R.string.nav_queue)) }
                                )
                                NavigationRailItem(
                                    selected = currentTab == MainTab.PRESETS,
                                    onClick = { currentTab = MainTab.PRESETS },
                                    icon = { Icon(Icons.Filled.AutoAwesome, contentDescription = str(R.string.nav_presets)) },
                                    label = { Text(str(R.string.nav_presets)) }
                                )
                                NavigationRailItem(
                                    selected = currentTab == MainTab.INFO,
                                    onClick = { currentTab = MainTab.INFO },
                                    icon = { Icon(Icons.Filled.Info, contentDescription = str(R.string.nav_info)) },
                                    label = { Text(str(R.string.nav_info)) }
                                )
                            }
                            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            when {
                                isExpanded && (currentTab == MainTab.QUEUE || currentTab == MainTab.SETTINGS) -> {
                                    // Canonical two-pane desktop-inspired studio layout from TZ Section 5!
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        QueueScreen(
                                            state = state,
                                            onAddPhotos = {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            onAddFiles = { documentPickerLauncher.launch(arrayOf("*/*")) },
                                            onAddFolder = { inputFolderLauncher.launch(null) },
                                            onPasteClipboard = viewModel::pasteFromClipboard,
                                            onApplyPreset = viewModel::applyPreset,
                                            onSortChange = viewModel::setSortOrder,
                                            onRemoveJob = viewModel::removeJob,
                                            onClearAll = viewModel::clearAll,
                                            onClearCompleted = viewModel::clearCompleted,
                                            onRetryFailed = viewModel::retryFailed,
                                            onPreviewJob = viewModel::openPreview,
                                            onOpenResult = ::openResultUri,
                                            onShareResult = ::shareResultUri,
                                            onStartConvert = viewModel::requestStartConversion,
                                            onCancelConvert = viewModel::cancelConversion,
                                            modifier = Modifier.weight(1f)
                                        )
                                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        SettingsScreen(
                                            settings = state.settings,
                                            themeMode = state.themeMode,
                                            language = state.language,
                                            onUpdateSettings = viewModel::updateSettings,
                                            onPickOutputFolder = { outputFolderLauncher.launch(null) },
                                            onThemeChange = viewModel::setThemeMode,
                                            onLanguageChange = viewModel::setLanguage,
                                            modifier = Modifier.width(380.dp)
                                        )
                                    }
                                }
                                currentTab == MainTab.QUEUE -> {
                                    QueueScreen(
                                        state = state,
                                        onAddPhotos = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        onAddFiles = { documentPickerLauncher.launch(arrayOf("*/*")) },
                                        onAddFolder = { inputFolderLauncher.launch(null) },
                                        onPasteClipboard = viewModel::pasteFromClipboard,
                                        onApplyPreset = viewModel::applyPreset,
                                        onSortChange = viewModel::setSortOrder,
                                        onRemoveJob = viewModel::removeJob,
                                        onClearAll = viewModel::clearAll,
                                        onClearCompleted = viewModel::clearCompleted,
                                        onRetryFailed = viewModel::retryFailed,
                                        onPreviewJob = viewModel::openPreview,
                                        onOpenResult = ::openResultUri,
                                        onShareResult = ::shareResultUri,
                                        onStartConvert = viewModel::requestStartConversion,
                                        onCancelConvert = viewModel::cancelConversion,
                                        onOpenQuickSettings = { currentTab = MainTab.SETTINGS }
                                    )
                                }
                                currentTab == MainTab.SETTINGS -> {
                                    SettingsScreen(
                                        settings = state.settings,
                                        themeMode = state.themeMode,
                                        language = state.language,
                                        onUpdateSettings = viewModel::updateSettings,
                                        onPickOutputFolder = { outputFolderLauncher.launch(null) },
                                        onThemeChange = viewModel::setThemeMode,
                                        onLanguageChange = viewModel::setLanguage
                                    )
                                }
                                currentTab == MainTab.PRESETS -> {
                                    PresetsScreen(
                                        builtInPresets = state.builtInPresets,
                                        customPresets = state.customPresets,
                                        activePresetId = state.activePresetId,
                                        onApplyPreset = {
                                            viewModel.applyPreset(it)
                                            currentTab = MainTab.QUEUE
                                        },
                                        onCreatePreset = viewModel::createCustomPreset,
                                        onRenamePreset = viewModel::renameCustomPreset,
                                        onDeletePreset = viewModel::deleteCustomPreset,
                                        onExportJson = viewModel::exportPresetsToClipboard,
                                        onImportJson = viewModel::importPresetsFromJson
                                    )
                                }
                                currentTab == MainTab.INFO -> {
                                    AboutScreen(sessionLogs = state.sessionLogs)
                                }
                            }
                        }
                    }
                }

                // Before / After Preview Comparison Dialog (TZ 4.11)
                state.previewJob?.let { job ->
                    BeforeAfterPreviewDialog(
                        job = job,
                        settings = state.settings,
                        previewData = state.previewData,
                        isCalculating = state.isPreviewCalculating,
                        onQualityChange = { q -> viewModel.updateSettings { it.copy(quality = q) } },
                        onDismiss = viewModel::closePreview
                    )
                }

                // Batch Completion Report Dialog (TZ 4.13)
                if (state.showReportDialog && state.latestReport != null) {
                    val report = state.latestReport!!
                    ConversionReportDialog(
                        report = report,
                        onOpenGallery = ::openGallery,
                        onCopyReport = { viewModel.copyReportToClipboard(report) },
                        onExportCsv = ::shareCsvReport,
                        onDismiss = viewModel::dismissReportDialog
                    )
                }

                // Confirmation before deleting originals (TZ 4.10)
                if (state.showDeleteOriginalsConfirm) {
                    AlertDialog(
                        onDismissRequest = viewModel::dismissDeleteOriginalsConfirm,
                        title = { Text(str(R.string.confirm_delete_title)) },
                        text = { Text(str(R.string.confirm_delete_body)) },
                        confirmButton = {
                            Button(
                                onClick = viewModel::confirmDeleteOriginalsAndStart,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                )
                            ) {
                                Text(str(R.string.action_convert))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = viewModel::dismissDeleteOriginalsConfirm) {
                                Text(str(R.string.action_cancel))
                            }
                        }
                    )
                }
            }
        }
    }
}
