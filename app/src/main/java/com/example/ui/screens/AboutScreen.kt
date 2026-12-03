package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.DetectedFormat
import com.example.core.FormatGroup
import com.example.core.JobStatus
import com.example.core.SessionLogEntry
import com.example.ui.str
import com.example.ui.theme.LocalExtendedColors

/**
 * About screen with offline guarantee badge, complete Supported Input Formats list (TZ Section 3),
 * session error/event log viewer (TZ Section 7), and open-source licenses (TZ Section 6.6).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutScreen(
    sessionLogs: List<SessionLogEntry>,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Identity Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = ext.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_tojpg_logo_1796285400973),
                            contentDescription = str(R.string.cd_app_logo),
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Column {
                            Text(
                                text = str(R.string.about_title),
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = "v1.0 • Android",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ext.successContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = ext.success,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = str(R.string.about_offline_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.success
                            )
                        }
                    }

                    Text(
                        text = str(R.string.about_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Supported Formats Directory (TZ Section 3)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = ext.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = str(R.string.about_formats_title),
                        style = MaterialTheme.typography.titleLarge
                    )

                    val grouped = DetectedFormat.entries
                        .filter { it != DetectedFormat.UNKNOWN }
                        .groupBy { it.group }

                    FormatGroup.entries.forEach { group ->
                        val fmts = grouped[group].orEmpty()
                        if (fmts.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = formatGroupLabel(group),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    fmts.forEach { fmt ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (fmt.isSupported) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            }
                                        ) {
                                            Text(
                                                text = if (fmt.isSupported) fmt.displayName else "${fmt.displayName}*",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (fmt.isSupported) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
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

        // Session Log (TZ Section 7)
        item {
            Text(
                text = str(R.string.about_logs_title),
                style = MaterialTheme.typography.titleLarge
            )
        }

        if (sessionLogs.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = ext.surfaceContainerLow
                ) {
                    Text(
                        text = str(R.string.about_logs_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(sessionLogs.take(40)) { entry ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = ext.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = entry.timestamp,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.fileName,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            if (entry.message.isNotBlank()) {
                                Text(
                                    text = entry.message,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (entry.status == JobStatus.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = entry.status.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = when (entry.status) {
                                JobStatus.DONE -> ext.success
                                JobStatus.WARNING -> ext.warning
                                JobStatus.ERROR -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }

        // Third-party open-source licenses (TZ Section 6.6)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = ext.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = str(R.string.about_licenses_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "• AndroidX & Jetpack Compose — Apache License 2.0\n" +
                            "• AndroidX ExifInterface & DocumentFile — Apache License 2.0\n" +
                            "• AndroidX DataStore — Apache License 2.0\n" +
                            "• Coil Image Loader — Apache License 2.0\n" +
                            "• AndroidSVG — Apache License 2.0",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun formatGroupLabel(group: FormatGroup): String = when (group) {
    FormatGroup.RASTER -> str(R.string.fmt_group_raster)
    FormatGroup.MODERN -> str(R.string.fmt_group_modern)
    FormatGroup.JPEG -> str(R.string.fmt_group_jpeg)
    FormatGroup.RAW -> str(R.string.fmt_group_raw)
    FormatGroup.LAYERED -> str(R.string.fmt_group_layered)
    FormatGroup.VECTOR -> str(R.string.fmt_group_vector)
    FormatGroup.OTHER -> str(R.string.fmt_group_other)
}
