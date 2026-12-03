package com.example.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.BuiltInPresets
import com.example.core.ConversionJob
import com.example.core.ConversionPreset
import com.example.core.DetectedFormat
import com.example.core.FormatSignatureDetector
import com.example.core.JobStatus
import com.example.core.OutputDestination
import com.example.core.QueueSortOrder
import com.example.ui.ToJpgUiState
import com.example.ui.resolveJobDetailMessage
import com.example.ui.str
import com.example.ui.theme.LocalExtendedColors

@Composable
fun QueueScreen(
    state: ToJpgUiState,
    onAddPhotos: () -> Unit,
    onAddFiles: () -> Unit,
    onAddFolder: () -> Unit,
    onPasteClipboard: () -> Unit,
    onApplyPreset: (ConversionPreset) -> Unit,
    onSortChange: (QueueSortOrder) -> Unit,
    onRemoveJob: (String) -> Unit,
    onClearAll: () -> Unit,
    onClearCompleted: () -> Unit,
    onRetryFailed: () -> Unit,
    onPreviewJob: (ConversionJob) -> Unit,
    onOpenResult: (Uri) -> Unit,
    onShareResult: (Uri) -> Unit,
    onStartConvert: () -> Unit,
    onCancelConvert: () -> Unit,
    onOpenQuickSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current

    Column(modifier = modifier.fillMaxSize()) {
        // Action Bar: Add Photos / Files / Folder / Paste + Preset Strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ext.surfaceContainerLow)
                .padding(top = 8.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ImportActionChip(
                    label = str(R.string.action_add_photos),
                    icon = Icons.Default.AddPhotoAlternate,
                    primary = true,
                    onClick = onAddPhotos,
                    tag = "add_photos_button"
                )
                ImportActionChip(
                    label = str(R.string.action_add_files),
                    icon = Icons.Default.InsertDriveFile,
                    primary = false,
                    onClick = onAddFiles,
                    tag = "add_files_button"
                )
                ImportActionChip(
                    label = str(R.string.action_add_folder),
                    icon = Icons.Default.CreateNewFolder,
                    primary = false,
                    onClick = onAddFolder,
                    tag = "add_folder_button"
                )
                ImportActionChip(
                    label = str(R.string.action_paste_clipboard),
                    icon = Icons.Default.ContentPaste,
                    primary = false,
                    onClick = onPasteClipboard,
                    tag = "paste_clipboard_button"
                )
            }

            // Quick Preset Selector Strip (TZ Section 5)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val allPresets = state.builtInPresets + state.customPresets
                for (preset in allPresets) {
                    val label = localizedPresetName(preset)
                    FilterChip(
                        selected = state.activePresetId == preset.id,
                        onClick = { onApplyPreset(preset) },
                        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
                        leadingIcon = if (state.activePresetId == preset.id) {
                            { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        } else null,
                        modifier = Modifier.testTag("quick_preset_${preset.id}")
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Scanning indicator
        AnimatedVisibility(visible = state.isScanningFiles) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        // Main Center Area: Empty Studio State OR Job Queue List
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (state.queue.isEmpty()) {
                EmptyStudioDropZone(
                    onAddPhotos = onAddPhotos,
                    onAddFiles = onAddFiles,
                    onAddFolder = onAddFolder,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                QueueListSection(
                    state = state,
                    onSortChange = onSortChange,
                    onClearAll = onClearAll,
                    onClearCompleted = onClearCompleted,
                    onRetryFailed = onRetryFailed,
                    onRemoveJob = onRemoveJob,
                    onPreviewJob = onPreviewJob,
                    onOpenResult = onOpenResult,
                    onShareResult = onShareResult
                )
            }
        }

        // Bottom Docked Conversion Bar (TZ Section 5.4)
        BottomConversionDock(
            state = state,
            onStartConvert = onStartConvert,
            onCancelConvert = onCancelConvert,
            onOpenQuickSettings = onOpenQuickSettings
        )
    }
}

@Composable
private fun ImportActionChip(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    if (primary) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier.testTag(tag)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    } else {
        FilledTonalButton(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier.testTag(tag)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun EmptyStudioDropZone(
    onAddPhotos: () -> Unit,
    onAddFiles: () -> Unit,
    onAddFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val sampleFormats = remember {
        listOf("HEIC", "PNG", "WebP", "AVIF", "RAW / DNG", "PDF", "SVG", "PSD", "ICO", "GIF", "BMP", "TIFF", "TGA")
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = ext.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Editorial studio hero illustration with bottom blend gradient
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_studio_1796285401100),
                            contentDescription = str(R.string.cd_empty_illustration),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.35f to Color.Transparent,
                                        1.0f to ext.surfaceContainer
                                    )
                                )
                        )
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp),
                            shape = RoundedCornerShape(8.dp),
                            color = surfaceColor.copy(alpha = 0.88f)
                        ) {
                            Text(
                                text = "100% OFFLINE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = str(R.string.empty_title),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = str(R.string.empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onAddPhotos,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("empty_add_photos_button")
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(str(R.string.action_add_photos), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onAddFiles,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("empty_add_files_button")
                            ) {
                                Icon(Icons.Default.InsertDriveFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(str(R.string.action_add_files), maxLines = 1)
                            }
                        }

                        OutlinedButton(
                            onClick = onAddFolder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("empty_add_folder_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(str(R.string.action_add_folder))
                        }

                        Spacer(Modifier.height(4.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Text(
                            text = str(R.string.empty_formats_caption),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (fmt in sampleFormats) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = fmt,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueListSection(
    state: ToJpgUiState,
    onSortChange: (QueueSortOrder) -> Unit,
    onClearAll: () -> Unit,
    onClearCompleted: () -> Unit,
    onRetryFailed: () -> Unit,
    onRemoveJob: (String) -> Unit,
    onPreviewJob: (ConversionJob) -> Unit,
    onOpenResult: (Uri) -> Unit,
    onShareResult: (Uri) -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var actionsMenuExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Queue Toolbar: Count + Sort + Bulk Actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = str(R.string.queue_summary_files, state.queue.size),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    FilledTonalButton(
                        onClick = { sortMenuExpanded = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("queue_sort_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(sortOrderLabel(state.sortOrder), style = MaterialTheme.typography.bodySmall)
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        QueueSortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = { Text(sortOrderLabel(order)) },
                                onClick = {
                                    onSortChange(order)
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Box {
                    IconButton(
                        onClick = { actionsMenuExpanded = true },
                        modifier = Modifier.testTag("queue_more_actions_button")
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = str(R.string.action_clear_all))
                    }
                    DropdownMenu(
                        expanded = actionsMenuExpanded,
                        onDismissRequest = { actionsMenuExpanded = false }
                    ) {
                        if (state.failedCount > 0) {
                            DropdownMenuItem(
                                text = { Text(str(R.string.action_retry_failed)) },
                                leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                onClick = {
                                    actionsMenuExpanded = false
                                    onRetryFailed()
                                }
                            )
                        }
                        if (state.completedCount > 0) {
                            DropdownMenuItem(
                                text = { Text(str(R.string.action_clear_completed)) },
                                leadingIcon = { Icon(Icons.Default.DoneAll, contentDescription = null) },
                                onClick = {
                                    actionsMenuExpanded = false
                                    onClearCompleted()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(str(R.string.action_clear_all)) },
                            leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                            enabled = !state.isConverting,
                            onClick = {
                                actionsMenuExpanded = false
                                onClearAll()
                            }
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(state.sortedQueue, key = { it.id }) { job ->
                JobQueueCard(
                    job = job,
                    isConverting = state.isConverting,
                    onPreview = { onPreviewJob(job) },
                    onOpenResult = { job.outputUri?.let(onOpenResult) },
                    onShareResult = { job.outputUri?.let(onShareResult) },
                    onRemove = { onRemoveJob(job.id) }
                )
            }
        }
    }
}

@Composable
private fun JobQueueCard(
    job: ConversionJob,
    isConverting: Boolean,
    onPreview: () -> Unit,
    onOpenResult: () -> Unit,
    onShareResult: () -> Unit,
    onRemove: () -> Unit
) {
    val ext = LocalExtendedColors.current
    val detailText = resolveJobDetailMessage(job.detailMessage)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("queue_job_card_${job.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = ext.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Thumbnail (lazy loaded via Coil or PDF/Vector badge)
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(enabled = job.detectedFormat.isSupported) { onPreview() },
                    contentAlignment = Alignment.Center
                ) {
                    if (job.detectedFormat == DetectedFormat.PDF) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = str(R.string.cd_thumbnail),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                    } else if (job.detectedFormat.isImageOrDocument) {
                        AsyncImage(
                            model = job.sourceUri,
                            contentDescription = str(R.string.cd_thumbnail),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.InsertDriveFile,
                            contentDescription = str(R.string.cd_thumbnail),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // File info
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = job.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Magic-bytes detected format badge
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = job.detectedFormat.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        if (job.width > 0 && job.height > 0) {
                            Text(
                                text = "${job.width}×${job.height}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = FormatSignatureDetector.formatBytes(job.sourceSizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Status + Output Bytes + Savings %
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        JobStatusPill(status = job.status)

                        if (job.outputSizeBytes > 0L) {
                            Text(
                                text = "→ ${FormatSignatureDetector.formatBytes(job.outputSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            job.savingsPercent?.let { sav ->
                                val savColor = if (sav >= 0) ext.success else MaterialTheme.colorScheme.tertiary
                                Text(
                                    text = if (sav >= 0) "-$sav%" else "+${-sav}%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = savColor
                                )
                            }
                        }
                    }
                }

                if (!isConverting) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.testTag("remove_job_${job.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = str(R.string.action_remove),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!detailText.isNullOrBlank()) {
                Text(
                    text = detailText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (job.status == JobStatus.WARNING) ext.warning else MaterialTheme.colorScheme.error
                )
            }

            // Quick per-item actions: Compare Before/After, Open JPG, Share
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (job.detectedFormat.isSupported) {
                    FilledTonalButton(
                        onClick = onPreview,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("preview_job_${job.id}")
                    ) {
                        Icon(Icons.Default.Compare, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(str(R.string.action_preview), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (job.outputUri != null) {
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onOpenResult,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("open_result_${job.id}")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(str(R.string.action_open_result), style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = onShareResult,
                        modifier = Modifier.testTag("share_result_${job.id}")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = str(R.string.action_share_result))
                    }
                }
            }
        }
    }
}

@Composable
private fun JobStatusPill(status: JobStatus) {
    val ext = LocalExtendedColors.current
    val (bg, fg, labelRes) = when (status) {
        JobStatus.PENDING -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, R.string.status_pending)
        JobStatus.PROCESSING -> Triple(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, R.string.status_processing)
        JobStatus.DONE -> Triple(ext.successContainer, ext.success, R.string.status_done)
        JobStatus.WARNING -> Triple(ext.warningContainer, ext.warning, R.string.status_warning)
        JobStatus.SKIPPED -> Triple(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, R.string.status_skipped)
        JobStatus.ERROR -> Triple(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.error, R.string.status_error)
        JobStatus.CANCELLED -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, R.string.status_cancelled)
        JobStatus.NOT_IMAGE -> Triple(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.error, R.string.status_not_image)
        JobStatus.UNSUPPORTED -> Triple(ext.warningContainer, ext.warning, R.string.status_unsupported)
    }

    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (status == JobStatus.PROCESSING) {
                CircularProgressIndicator(
                    modifier = Modifier.size(10.dp),
                    strokeWidth = 1.8.dp,
                    color = fg
                )
            }
            Text(
                text = str(labelRes),
                style = MaterialTheme.typography.labelSmall,
                color = fg
            )
        }
    }
}

@Composable
private fun BottomConversionDock(
    state: ToJpgUiState,
    onStartConvert: () -> Unit,
    onCancelConvert: () -> Unit,
    onOpenQuickSettings: (() -> Unit)?
) {
    val ext = LocalExtendedColors.current
    val destText = if (state.settings.outputDestination == OutputDestination.CUSTOM_FOLDER &&
        !state.settings.customOutputFolderLabel.isNullOrBlank()
    ) {
        state.settings.customOutputFolderLabel
    } else {
        str(R.string.output_gallery)
    }

    val qualityBadge = if (state.settings.targetSizeEnabled) {
        "≤${state.settings.targetSizeKb} KB"
    } else {
        "Q${state.settings.quality}"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = ext.surfaceContainerHigh,
        tonalElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.isConverting) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = str(R.string.status_processing),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${state.processedCount} / ${state.totalBatchCount}",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                LinearProgressIndicator(
                    progress = { state.batchProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = destText,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$qualityBadge • ${state.settings.fileExtension.uppercase()} • ${state.settings.subsampling.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (onOpenQuickSettings != null) {
                    IconButton(
                        onClick = onOpenQuickSettings,
                        modifier = Modifier.testTag("dock_quick_settings_button")
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = str(R.string.nav_settings))
                    }
                }

                if (state.isConverting) {
                    Button(
                        onClick = onCancelConvert,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("cancel_conversion_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str(R.string.action_cancel))
                    }
                } else {
                    Button(
                        onClick = onStartConvert,
                        enabled = state.convertibleCount > 0,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("start_conversion_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        val btnText = if (state.convertibleCount > 0) {
                            str(R.string.action_convert_count, state.convertibleCount)
                        } else {
                            str(R.string.action_convert)
                        }
                        Text(btnText)
                    }
                }
            }
        }
    }
}

@Composable
fun localizedPresetName(preset: ConversionPreset): String = when (preset.id) {
    BuiltInPresets.ID_MAX_QUALITY -> str(R.string.preset_max_quality)
    BuiltInPresets.ID_WEB -> str(R.string.preset_web)
    BuiltInPresets.ID_MESSENGER -> str(R.string.preset_messenger)
    BuiltInPresets.ID_MIN_SIZE -> str(R.string.preset_min_size)
    else -> preset.name
}

@Composable
private fun sortOrderLabel(order: QueueSortOrder): String = when (order) {
    QueueSortOrder.ADDED -> str(R.string.sort_added)
    QueueSortOrder.NAME -> str(R.string.sort_name)
    QueueSortOrder.FORMAT -> str(R.string.sort_format)
    QueueSortOrder.SIZE -> str(R.string.sort_size)
    QueueSortOrder.STATUS -> str(R.string.sort_status)
    QueueSortOrder.SAVINGS -> str(R.string.sort_savings)
}
