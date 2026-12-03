package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoFilter
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppLanguage
import com.example.core.BackgroundMode
import com.example.core.ChromaSubsampling
import com.example.core.ConflictPolicy
import com.example.core.ConversionSettings
import com.example.core.EncoderProfile
import com.example.core.MetadataMode
import com.example.core.MultiFrameMode
import com.example.core.OutputDestination
import com.example.core.ResizeMode
import com.example.ui.str
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.SwatchBlack
import com.example.ui.theme.SwatchNavy
import com.example.ui.theme.SwatchSage
import com.example.ui.theme.SwatchStudioGray
import com.example.ui.theme.SwatchWarmPaper
import com.example.ui.theme.SwatchWhite
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: ConversionSettings,
    themeMode: AppThemeMode,
    language: AppLanguage,
    onUpdateSettings: ((ConversionSettings) -> ConversionSettings) -> Unit,
    onPickOutputFolder: () -> Unit,
    onThemeChange: (AppThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAdvancedJpeg by rememberSaveable { mutableStateOf(false) }
    var showAdvancedSafety by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. JPEG Quality & Encoding (TZ 4.3)
        item {
            SettingsSectionCard(
                title = str(R.string.section_jpeg),
                icon = Icons.Default.Tune
            ) {
                if (!settings.targetSizeEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(str(R.string.setting_quality), style = MaterialTheme.typography.titleSmall)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${settings.quality}%",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Slider(
                        value = settings.quality.toFloat(),
                        onValueChange = { q -> onUpdateSettings { it.copy(quality = q.roundToInt().coerceIn(1, 100)) } },
                        valueRange = 1f..100f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_quality_slider")
                    )
                }

                SettingSwitchRow(
                    title = str(R.string.setting_target_size_enable),
                    checked = settings.targetSizeEnabled,
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(targetSizeEnabled = enabled) } },
                    tag = "settings_target_size_switch"
                )

                AnimatedVisibility(visible = settings.targetSizeEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = settings.targetSizeKb.toString(),
                            onValueChange = { raw ->
                                raw.filter(Char::isDigit).toIntOrNull()?.let { kb ->
                                    onUpdateSettings { it.copy(targetSizeKb = kb.coerceIn(10, 50000)) }
                                }
                            },
                            label = { Text(str(R.string.setting_target_size_kb)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_target_kb_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(str(R.string.setting_min_quality), style = MaterialTheme.typography.bodyMedium)
                            Text("${settings.minQualityFloor}%", style = MaterialTheme.typography.labelMedium)
                        }
                        Slider(
                            value = settings.minQualityFloor.toFloat(),
                            onValueChange = { v -> onUpdateSettings { it.copy(minQualityFloor = v.roundToInt().coerceIn(5, 95)) } },
                            valueRange = 5f..95f
                        )
                    }
                }

                // Collapsible Advanced JPEG options (TZ Section 5.3)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAdvancedJpeg = !showAdvancedJpeg }
                        .padding(vertical = 8.dp)
                        .testTag("settings_toggle_advanced_jpeg"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = str(R.string.section_advanced),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (showAdvancedJpeg) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = str(R.string.cd_toggle_advanced),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                AnimatedVisibility(visible = showAdvancedJpeg) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(str(R.string.setting_subsampling), style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ChromaSubsampling.entries.forEach { mode ->
                                val label = if (mode == ChromaSubsampling.AUTO) str(R.string.subsampling_auto) else mode.label
                                FilterChip(
                                    selected = settings.subsampling == mode,
                                    onClick = { onUpdateSettings { it.copy(subsampling = mode) } },
                                    label = { Text(label, style = MaterialTheme.typography.bodySmall) }
                                )
                            }
                        }

                        SettingSwitchRow(
                            title = str(R.string.setting_progressive),
                            checked = settings.progressive,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(progressive = v) } },
                            tag = "settings_progressive_switch"
                        )
                        SettingSwitchRow(
                            title = str(R.string.setting_huffman),
                            checked = settings.optimizeHuffman,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(optimizeHuffman = v) } },
                            tag = "settings_huffman_switch"
                        )

                        Text(str(R.string.setting_encoder), style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.encoderProfile == EncoderProfile.STANDARD,
                                onClick = { onUpdateSettings { it.copy(encoderProfile = EncoderProfile.STANDARD) } },
                                label = { Text(str(R.string.encoder_standard)) }
                            )
                            FilterChip(
                                selected = settings.encoderProfile == EncoderProfile.ENHANCED,
                                onClick = { onUpdateSettings { it.copy(encoderProfile = EncoderProfile.ENHANCED) } },
                                label = { Text(str(R.string.encoder_enhanced)) }
                            )
                        }
                    }
                }
            }
        }

        // 2. Transparency & Color (TZ 4.4, 4.5)
        item {
            SettingsSectionCard(
                title = str(R.string.section_transparency),
                icon = Icons.Default.ColorLens
            ) {
                Text(str(R.string.setting_bg_fill), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.backgroundMode == BackgroundMode.WHITE,
                        onClick = { onUpdateSettings { it.copy(backgroundMode = BackgroundMode.WHITE) } },
                        label = { Text(str(R.string.bg_white)) }
                    )
                    FilterChip(
                        selected = settings.backgroundMode == BackgroundMode.BLACK,
                        onClick = { onUpdateSettings { it.copy(backgroundMode = BackgroundMode.BLACK) } },
                        label = { Text(str(R.string.bg_black)) }
                    )
                    FilterChip(
                        selected = settings.backgroundMode == BackgroundMode.CUSTOM,
                        onClick = { onUpdateSettings { it.copy(backgroundMode = BackgroundMode.CUSTOM) } },
                        label = { Text(str(R.string.bg_custom)) }
                    )
                }

                AnimatedVisibility(visible = settings.backgroundMode == BackgroundMode.CUSTOM) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val swatches = remember {
                            listOf(
                                "#FFFFFF" to SwatchWhite,
                                "#000000" to SwatchBlack,
                                "#F5F0E6" to SwatchWarmPaper,
                                "#808080" to SwatchStudioGray,
                                "#1A2B4C" to SwatchNavy,
                                "#DCE5DC" to SwatchSage
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for ((hex, swatchColor) in swatches) {
                                val selected = settings.customBackgroundHex.equals(hex, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                        .clickable { onUpdateSettings { it.copy(customBackgroundHex = hex) } }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = settings.customBackgroundHex,
                            onValueChange = { hex ->
                                if (hex.length <= 7) onUpdateSettings { it.copy(customBackgroundHex = hex.uppercase(Locale.US)) }
                            },
                            label = { Text("HEX (#RRGGBB)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_custom_hex_input")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SettingSwitchRow(
                    title = str(R.string.setting_preserve_icc),
                    checked = settings.preserveColorProfile,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(preserveColorProfile = v) } },
                    tag = "settings_icc_switch"
                )
                SettingSwitchRow(
                    title = str(R.string.setting_grayscale),
                    checked = settings.grayscale,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(grayscale = v) } },
                    tag = "settings_grayscale_switch"
                )

                Text(
                    text = str(R.string.setting_exposure, settings.exposureEv),
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.exposureEv,
                    onValueChange = { ev ->
                        val stepped = (ev * 10f).roundToInt() / 10f
                        onUpdateSettings { it.copy(exposureEv = stepped.coerceIn(-3f, 3f)) }
                    },
                    valueRange = -3f..3f,
                    steps = 59
                )
            }
        }

        // 3. Orientation & Metadata (TZ 4.6)
        item {
            SettingsSectionCard(
                title = str(R.string.section_metadata),
                icon = Icons.Default.PhotoFilter
            ) {
                SettingSwitchRow(
                    title = str(R.string.setting_auto_rotate),
                    checked = settings.autoRotateExif,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(autoRotateExif = v) } },
                    tag = "settings_autorotate_switch"
                )

                Text(str(R.string.setting_metadata_mode), style = MaterialTheme.typography.titleSmall)
                MetadataRadioOption(
                    label = str(R.string.meta_all),
                    selected = settings.metadataMode == MetadataMode.ALL,
                    onClick = { onUpdateSettings { it.copy(metadataMode = MetadataMode.ALL) } }
                )
                MetadataRadioOption(
                    label = str(R.string.meta_no_gps),
                    selected = settings.metadataMode == MetadataMode.NO_GPS,
                    onClick = { onUpdateSettings { it.copy(metadataMode = MetadataMode.NO_GPS) } }
                )
                MetadataRadioOption(
                    label = str(R.string.meta_strip),
                    selected = settings.metadataMode == MetadataMode.STRIP_ALL,
                    onClick = { onUpdateSettings { it.copy(metadataMode = MetadataMode.STRIP_ALL) } }
                )

                SettingSwitchRow(
                    title = str(R.string.setting_preserve_dates),
                    checked = settings.preserveTimestamps,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(preserveTimestamps = v) } },
                    tag = "settings_timestamps_switch"
                )
            }
        }

        // 4. Resize (TZ 4.9)
        item {
            SettingsSectionCard(
                title = str(R.string.section_resize),
                icon = Icons.Default.AspectRatio
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ResizeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.resizeMode == mode,
                            onClick = { onUpdateSettings { it.copy(resizeMode = mode) } },
                            label = { Text(resizeModeLabel(mode), style = MaterialTheme.typography.bodySmall) }
                        )
                    }
                }

                AnimatedVisibility(visible = settings.resizeMode != ResizeMode.NONE) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (settings.resizeMode == ResizeMode.FIT_BOX) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = settings.resizeBoxWidth.toString(),
                                    onValueChange = { raw ->
                                        raw.filter(Char::isDigit).toIntOrNull()?.let { w ->
                                            onUpdateSettings { it.copy(resizeBoxWidth = w.coerceIn(16, 65535)) }
                                        }
                                    },
                                    label = { Text(str(R.string.setting_width_px)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = settings.resizeBoxHeight.toString(),
                                    onValueChange = { raw ->
                                        raw.filter(Char::isDigit).toIntOrNull()?.let { h ->
                                            onUpdateSettings { it.copy(resizeBoxHeight = h.coerceIn(16, 65535)) }
                                        }
                                    },
                                    label = { Text(str(R.string.setting_height_px)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            val unitLabel = if (settings.resizeMode == ResizeMode.PERCENT) {
                                str(R.string.setting_percent)
                            } else {
                                str(R.string.setting_pixels)
                            }
                            OutlinedTextField(
                                value = settings.resizeValue.toString(),
                                onValueChange = { raw ->
                                    raw.filter(Char::isDigit).toIntOrNull()?.let { v ->
                                        onUpdateSettings { it.copy(resizeValue = v.coerceIn(1, 65535)) }
                                    }
                                },
                                label = { Text(unitLabel) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdateSettings { it.copy(noUpscale = !it.noUpscale) } }
                        ) {
                            Checkbox(
                                checked = settings.noUpscale,
                                onCheckedChange = { v -> onUpdateSettings { it.copy(noUpscale = v) } }
                            )
                            Text(str(R.string.setting_no_upscale), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // 5. Multi-frame, PDF, Vector & RAW (TZ 4.7, 4.8)
        item {
            SettingsSectionCard(
                title = str(R.string.section_multiframe),
                icon = Icons.Default.Layers
            ) {
                Text(str(R.string.setting_pages_mode), style = MaterialTheme.typography.titleSmall)
                MetadataRadioOption(
                    label = str(R.string.pages_first),
                    selected = settings.multiFrameMode == MultiFrameMode.FIRST_ONLY,
                    onClick = { onUpdateSettings { it.copy(multiFrameMode = MultiFrameMode.FIRST_ONLY) } }
                )
                MetadataRadioOption(
                    label = str(R.string.pages_all),
                    selected = settings.multiFrameMode == MultiFrameMode.ALL_PAGES,
                    onClick = { onUpdateSettings { it.copy(multiFrameMode = MultiFrameMode.ALL_PAGES) } }
                )
                MetadataRadioOption(
                    label = str(R.string.pages_range),
                    selected = settings.multiFrameMode == MultiFrameMode.PAGE_RANGE,
                    onClick = { onUpdateSettings { it.copy(multiFrameMode = MultiFrameMode.PAGE_RANGE) } }
                )

                AnimatedVisibility(visible = settings.multiFrameMode == MultiFrameMode.PAGE_RANGE) {
                    OutlinedTextField(
                        value = settings.pageRangeSpec,
                        onValueChange = { spec -> onUpdateSettings { it.copy(pageRangeSpec = spec) } },
                        label = { Text(str(R.string.setting_page_range_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(str(R.string.setting_vector_dpi), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(150, 300, 450, 600).forEach { dpi ->
                        FilterChip(
                            selected = settings.vectorDpi == dpi,
                            onClick = { onUpdateSettings { it.copy(vectorDpi = dpi) } },
                            label = { Text("$dpi DPI") }
                        )
                    }
                }

                SettingSwitchRow(
                    title = str(R.string.setting_raw_preview),
                    checked = settings.rawUseEmbeddedPreview,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(rawUseEmbeddedPreview = v) } },
                    tag = "settings_raw_preview_switch"
                )
            }
        }

        // 6. Output & Naming (TZ 4.10)
        item {
            SettingsSectionCard(
                title = str(R.string.section_output),
                icon = Icons.Default.SaveAlt
            ) {
                Text(str(R.string.setting_output_dest), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.outputDestination == OutputDestination.GALLERY,
                        onClick = { onUpdateSettings { it.copy(outputDestination = OutputDestination.GALLERY) } },
                        label = { Text(str(R.string.output_gallery), style = MaterialTheme.typography.bodySmall) }
                    )
                    FilterChip(
                        selected = settings.outputDestination == OutputDestination.CUSTOM_FOLDER,
                        onClick = { onUpdateSettings { it.copy(outputDestination = OutputDestination.CUSTOM_FOLDER) } },
                        label = { Text(str(R.string.output_folder), style = MaterialTheme.typography.bodySmall) }
                    )
                }

                AnimatedVisibility(visible = settings.outputDestination == OutputDestination.CUSTOM_FOLDER) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onPickOutputFolder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_pick_output_folder_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(settings.customOutputFolderLabel ?: str(R.string.output_pick_folder))
                        }
                        SettingSwitchRow(
                            title = str(R.string.setting_keep_subfolders),
                            checked = settings.keepSubfolderStructure,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(keepSubfolderStructure = v) } },
                            tag = "settings_keep_subfolders_switch"
                        )
                    }
                }

                OutlinedTextField(
                    value = settings.filenameTemplate,
                    onValueChange = { tpl -> onUpdateSettings { it.copy(filenameTemplate = tpl) } },
                    label = { Text(str(R.string.setting_filename_template)) },
                    supportingText = { Text(str(R.string.setting_template_vars)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_filename_template_input")
                )

                // Quick variable insert chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("{name}", "{ext}", "{n}", "{date}", "{width}", "{height}", "{quality}").forEach { token ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable {
                                onUpdateSettings { it.copy(filenameTemplate = it.filenameTemplate + "_" + token) }
                            }
                        ) {
                            Text(
                                text = token,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(str(R.string.setting_extension), style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.fileExtension == ".jpg",
                            onClick = { onUpdateSettings { it.copy(fileExtension = ".jpg") } },
                            label = { Text(".jpg") }
                        )
                        FilterChip(
                            selected = settings.fileExtension == ".jpeg",
                            onClick = { onUpdateSettings { it.copy(fileExtension = ".jpeg") } },
                            label = { Text(".jpeg") }
                        )
                    }
                }

                Text(str(R.string.setting_conflict), style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = settings.conflictPolicy == ConflictPolicy.RENAME,
                        onClick = { onUpdateSettings { it.copy(conflictPolicy = ConflictPolicy.RENAME) } },
                        label = { Text(str(R.string.conflict_rename), style = MaterialTheme.typography.bodySmall) }
                    )
                    FilterChip(
                        selected = settings.conflictPolicy == ConflictPolicy.OVERWRITE,
                        onClick = { onUpdateSettings { it.copy(conflictPolicy = ConflictPolicy.OVERWRITE) } },
                        label = { Text(str(R.string.conflict_overwrite), style = MaterialTheme.typography.bodySmall) }
                    )
                    FilterChip(
                        selected = settings.conflictPolicy == ConflictPolicy.SKIP,
                        onClick = { onUpdateSettings { it.copy(conflictPolicy = ConflictPolicy.SKIP) } },
                        label = { Text(str(R.string.conflict_skip), style = MaterialTheme.typography.bodySmall) }
                    )
                }

                SettingSwitchRow(
                    title = str(R.string.include_subfolders_title),
                    subtitle = str(R.string.include_subfolders_desc),
                    checked = settings.includeSubfoldersOnImport,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(includeSubfoldersOnImport = v) } },
                    tag = "settings_import_subfolders_switch"
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SettingSwitchRow(
                    title = str(R.string.setting_delete_originals),
                    subtitle = str(R.string.setting_delete_originals_warning),
                    checked = settings.deleteOriginalsAfterSuccess,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(deleteOriginalsAfterSuccess = v) } },
                    tag = "settings_delete_originals_switch"
                )
            }
        }

        // 7. Advanced Performance & Decompression Bomb Safety (TZ 6.1, 6.4)
        item {
            SettingsSectionCard(
                title = str(R.string.section_advanced),
                icon = Icons.Default.Security
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAdvancedSafety = !showAdvancedSafety }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${str(R.string.setting_threads, settings.workerThreads)} • ${str(R.string.setting_pixel_limit, settings.maxMegapixelsLimit)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = if (showAdvancedSafety) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = str(R.string.cd_toggle_advanced)
                    )
                }

                AnimatedVisibility(visible = showAdvancedSafety) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(str(R.string.setting_threads, settings.workerThreads), style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = settings.workerThreads.toFloat(),
                            onValueChange = { t -> onUpdateSettings { it.copy(workerThreads = t.roundToInt().coerceIn(1, 8)) } },
                            valueRange = 1f..8f,
                            steps = 6
                        )

                        Text(str(R.string.setting_pixel_limit, settings.maxMegapixelsLimit), style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = settings.maxMegapixelsLimit.toFloat(),
                            onValueChange = { mp -> onUpdateSettings { it.copy(maxMegapixelsLimit = (mp / 50f).roundToInt() * 50) } },
                            valueRange = 50f..1000f,
                            steps = 18
                        )
                    }
                }
            }
        }

        // 8. Appearance & Language (TZ Section 1 & 5)
        item {
            SettingsSectionCard(
                title = str(R.string.section_app),
                icon = Icons.Default.Palette
            ) {
                Text(str(R.string.setting_theme), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = themeMode == AppThemeMode.SYSTEM,
                        onClick = { onThemeChange(AppThemeMode.SYSTEM) },
                        label = { Text(str(R.string.theme_system)) }
                    )
                    FilterChip(
                        selected = themeMode == AppThemeMode.LIGHT,
                        onClick = { onThemeChange(AppThemeMode.LIGHT) },
                        label = { Text(str(R.string.theme_light)) }
                    )
                    FilterChip(
                        selected = themeMode == AppThemeMode.DARK,
                        onClick = { onThemeChange(AppThemeMode.DARK) },
                        label = { Text(str(R.string.theme_dark)) }
                    )
                }

                Text(str(R.string.setting_language), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = language == AppLanguage.RUSSIAN,
                        onClick = { onLanguageChange(AppLanguage.RUSSIAN) },
                        label = { Text(str(R.string.lang_russian)) },
                        modifier = Modifier.testTag("settings_lang_ru")
                    )
                    FilterChip(
                        selected = language == AppLanguage.ENGLISH,
                        onClick = { onLanguageChange(AppLanguage.ENGLISH) },
                        label = { Text(str(R.string.lang_english)) },
                        modifier = Modifier.testTag("settings_lang_en")
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalExtendedColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = ext.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(18.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
    subtitle: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun MetadataRadioOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(4.dp))
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun resizeModeLabel(mode: ResizeMode): String = when (mode) {
    ResizeMode.NONE -> str(R.string.resize_none)
    ResizeMode.LONG_EDGE -> str(R.string.resize_long_edge)
    ResizeMode.WIDTH -> str(R.string.resize_width)
    ResizeMode.HEIGHT -> str(R.string.resize_height)
    ResizeMode.PERCENT -> str(R.string.resize_percent)
    ResizeMode.FIT_BOX -> str(R.string.resize_fit_box)
}
