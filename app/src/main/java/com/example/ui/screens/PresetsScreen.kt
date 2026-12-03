package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.BuiltInPresets
import com.example.core.ConversionPreset
import com.example.core.MetadataMode
import com.example.core.ResizeMode
import com.example.ui.str
import com.example.ui.theme.LocalExtendedColors

/**
 * Presets manager: 4 built-in TZ presets + custom create/rename/delete + JSON export/import (TZ 4.12).
 */
@Composable
fun PresetsScreen(
    builtInPresets: List<ConversionPreset>,
    customPresets: List<ConversionPreset>,
    activePresetId: String?,
    onApplyPreset: (ConversionPreset) -> Unit,
    onCreatePreset: (String) -> Unit,
    onRenamePreset: (String, String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onExportJson: () -> Unit,
    onImportJson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    var newPresetName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<ConversionPreset?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Save current settings card + Export / Import JSON
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = ext.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = str(R.string.preset_save_current),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newPresetName,
                            onValueChange = { newPresetName = it },
                            placeholder = { Text(str(R.string.preset_name_hint)) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preset_new_name_input")
                        )
                        Button(
                            onClick = {
                                if (newPresetName.isNotBlank()) {
                                    onCreatePreset(newPresetName)
                                    newPresetName = ""
                                }
                            },
                            enabled = newPresetName.isNotBlank(),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("preset_create_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onExportJson,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preset_export_json_button")
                        ) {
                            Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(str(R.string.preset_export_json))
                        }
                        OutlinedButton(
                            onClick = {
                                importJsonText = ""
                                showImportDialog = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preset_import_json_button")
                        ) {
                            Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(str(R.string.preset_import_json))
                        }
                    }
                }
            }
        }

        // Built-in presets header
        item {
            Text(
                text = str(R.string.presets_builtin),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(builtInPresets, key = { it.id }) { preset ->
            PresetCard(
                preset = preset,
                displayName = localizedPresetName(preset),
                description = builtInPresetDescription(preset.id),
                isActive = preset.id == activePresetId,
                onApply = { onApplyPreset(preset) },
                onRename = null,
                onDelete = null
            )
        }

        // Custom presets header
        item {
            Text(
                text = str(R.string.presets_custom),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (customPresets.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = ext.surfaceContainerLow
                ) {
                    Text(
                        text = str(R.string.preset_empty_custom),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(customPresets, key = { it.id }) { preset ->
                PresetCard(
                    preset = preset,
                    displayName = preset.name,
                    description = presetSummaryLine(preset),
                    isActive = preset.id == activePresetId,
                    onApply = { onApplyPreset(preset) },
                    onRename = {
                        renameTarget = preset
                        renameText = preset.name
                    },
                    onDelete = { onDeletePreset(preset.id) }
                )
            }
        }
    }

    // Rename Dialog
    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(str(R.string.action_rename)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text(str(R.string.preset_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenamePreset(target.id, renameText)
                        renameTarget = null
                    },
                    enabled = renameText.isNotBlank()
                ) {
                    Text(str(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(str(R.string.action_cancel))
                }
            }
        )
    }

    // Import JSON Dialog
    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text(str(R.string.preset_import_json)) },
            text = {
                OutlinedTextField(
                    value = importJsonText,
                    onValueChange = { importJsonText = it },
                    label = { Text("JSON") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preset_import_json_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportJson(importJsonText)
                        showImportDialog = false
                    },
                    enabled = importJsonText.isNotBlank()
                ) {
                    Text(str(R.string.action_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text(str(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun PresetCard(
    preset: ConversionPreset,
    displayName: String,
    description: String,
    isActive: Boolean,
    onApply: () -> Unit,
    onRename: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val ext = LocalExtendedColors.current
    val border = if (isActive) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Card(
        onClick = onApply,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("preset_card_${preset.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else ext.surfaceContainer
        ),
        border = border
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isActive) Icons.Default.Check else Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }

                if (onRename != null && onDelete != null) {
                    Row {
                        IconButton(onClick = onRename) {
                            Icon(Icons.Default.Edit, contentDescription = str(R.string.action_rename), modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.Delete, contentDescription = str(R.string.action_delete), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Telemetry pills
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val s = preset.settings
                PresetMetricPill(
                    text = if (s.targetSizeEnabled) "≤${s.targetSizeKb} KB" else "Q${s.quality}"
                )
                PresetMetricPill(text = s.subsampling.label)
                if (s.resizeMode != ResizeMode.NONE) {
                    PresetMetricPill(
                        text = if (s.resizeMode == ResizeMode.FIT_BOX) {
                            "${s.resizeBoxWidth}×${s.resizeBoxHeight}"
                        } else "${s.resizeValue}px"
                    )
                }
                val metaLabel = when (s.metadataMode) {
                    MetadataMode.ALL -> "EXIF+"
                    MetadataMode.NO_GPS -> "No GPS"
                    MetadataMode.STRIP_ALL -> "No EXIF"
                }
                PresetMetricPill(text = metaLabel)
            }
        }
    }
}

@Composable
private fun PresetMetricPill(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun builtInPresetDescription(id: String): String = when (id) {
    BuiltInPresets.ID_MAX_QUALITY -> str(R.string.preset_max_quality_desc)
    BuiltInPresets.ID_WEB -> str(R.string.preset_web_desc)
    BuiltInPresets.ID_MESSENGER -> str(R.string.preset_messenger_desc)
    BuiltInPresets.ID_MIN_SIZE -> str(R.string.preset_min_size_desc)
    else -> ""
}

private fun presetSummaryLine(preset: ConversionPreset): String {
    val s = preset.settings
    val qPart = if (s.targetSizeEnabled) "≤${s.targetSizeKb} KB (min Q${s.minQualityFloor})" else "Quality ${s.quality}"
    return "$qPart • ${s.subsampling.label} • ${s.fileExtension}"
}
