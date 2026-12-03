package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.BatchReport
import com.example.core.FormatSignatureDetector
import com.example.ui.str
import com.example.ui.theme.LocalExtendedColors

/**
 * Post-batch summary report dialog (TZ 4.13): counts, before/after byte totals,
 * elapsed duration, Open Gallery, Copy Report, and Export CSV Log.
 */
@Composable
fun ConversionReportDialog(
    report: BatchReport,
    onOpenGallery: () -> Unit,
    onCopyReport: () -> Unit,
    onExportCsv: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalExtendedColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = if (report.errorCount == 0) ext.success else ext.warning,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = str(R.string.report_title),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReportStatTile(
                        label = str(R.string.report_success),
                        value = report.successCount.toString(),
                        accent = ext.success,
                        container = ext.successContainer,
                        modifier = Modifier.weight(1f)
                    )
                    ReportStatTile(
                        label = str(R.string.report_warnings),
                        value = report.warningCount.toString(),
                        accent = ext.warning,
                        container = ext.warningContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReportStatTile(
                        label = str(R.string.report_skipped),
                        value = report.skippedCount.toString(),
                        accent = MaterialTheme.colorScheme.secondary,
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    ReportStatTile(
                        label = str(R.string.report_errors),
                        value = report.errorCount.toString(),
                        accent = MaterialTheme.colorScheme.error,
                        container = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                ReportKeyValueRow(
                    label = str(R.string.report_total_before),
                    value = FormatSignatureDetector.formatBytes(report.totalSourceBytes)
                )
                ReportKeyValueRow(
                    label = str(R.string.report_total_after),
                    value = FormatSignatureDetector.formatBytes(report.totalOutputBytes)
                )
                ReportKeyValueRow(
                    label = str(R.string.report_saved),
                    value = "${report.savingsPercent}%",
                    highlight = ext.success
                )
                ReportKeyValueRow(
                    label = str(R.string.report_duration),
                    value = FormatSignatureDetector.formatDuration(report.durationMs)
                )

                Spacer(Modifier.height(4.dp))

                Button(
                    onClick = onOpenGallery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_open_gallery_button")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(str(R.string.report_open_gallery))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onCopyReport,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("report_copy_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str(R.string.report_copy), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onExportCsv,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("report_export_csv_button")
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("CSV", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("report_close_button")
            ) {
                Text(str(R.string.action_close))
            }
        }
    )
}

@Composable
private fun ReportStatTile(
    label: String,
    value: String,
    accent: Color,
    container: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = container
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = accent
            )
        }
    }
}

@Composable
private fun ReportKeyValueRow(
    label: String,
    value: String,
    highlight: Color? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = highlight ?: MaterialTheme.colorScheme.onSurface
        )
    }
}
