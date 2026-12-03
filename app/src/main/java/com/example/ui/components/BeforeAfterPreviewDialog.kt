package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.core.ConversionJob
import com.example.core.ConversionSettings
import com.example.core.FormatSignatureDetector
import com.example.core.PreviewComparisonData
import com.example.ui.str
import com.example.ui.theme.LocalExtendedColors
import kotlin.math.roundToInt

/**
 * Interactive Before / After split-curtain comparison dialog with 100% zoom toggle
 * and live 300ms-debounced JPG size preview as quality is adjusted (TZ 4.11).
 */
@Composable
fun BeforeAfterPreviewDialog(
    job: ConversionJob,
    settings: ConversionSettings,
    previewData: PreviewComparisonData?,
    isCalculating: Boolean,
    onQualityChange: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var isZoomed100 by remember { mutableStateOf(false) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = str(R.string.preview_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = job.displayName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            isZoomed100 = !isZoomed100
                            if (!isZoomed100) panOffset = Offset.Zero
                        },
                        modifier = Modifier.testTag("preview_zoom_toggle")
                    ) {
                        Icon(
                            imageVector = if (isZoomed100) Icons.Default.ZoomOutMap else Icons.Default.ZoomIn,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isZoomed100) str(R.string.preview_zoom_fit) else str(R.string.preview_zoom_100))
                    }
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("preview_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = str(R.string.action_close))
                    }
                }

                // Split-Curtain Comparison Viewport
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clipToBounds()
                ) {
                    val containerWidthPx = with(LocalDensity.current) { maxWidth.toPx() }.coerceAtLeast(1f)
                    val containerHeightPx = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(1f)

                    if (previewData != null) {
                        val beforeImg = remember(previewData.beforeBitmap) { previewData.beforeBitmap.asImageBitmap() }
                        val afterImg = remember(previewData.afterBitmap) { previewData.afterBitmap.asImageBitmap() }

                        val scaleFactor = if (isZoomed100) 2.5f else 1f
                        val imageModifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scaleFactor,
                                scaleY = scaleFactor,
                                translationX = panOffset.x,
                                translationY = panOffset.y
                            )

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(isZoomed100) {
                                    if (isZoomed100) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            val maxX = containerWidthPx * 0.8f
                                            val maxY = containerHeightPx * 0.8f
                                            panOffset = Offset(
                                                x = (panOffset.x + dragAmount.x).coerceIn(-maxX, maxX),
                                                y = (panOffset.y + dragAmount.y).coerceIn(-maxY, maxY)
                                            )
                                        }
                                    } else {
                                        detectHorizontalDragGestures { change, _ ->
                                            change.consume()
                                            splitFraction = (change.position.x / containerWidthPx).coerceIn(0.05f, 0.95f)
                                        }
                                    }
                                }
                        ) {
                            // Right side: AFTER JPG
                            Image(
                                bitmap = afterImg,
                                contentDescription = str(R.string.preview_after),
                                contentScale = ContentScale.Fit,
                                modifier = imageModifier
                            )

                            // Left side clipped by split curtain: BEFORE
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(LeftCurtainShape(splitFraction))
                            ) {
                                Image(
                                    bitmap = beforeImg,
                                    contentDescription = str(R.string.preview_before),
                                    contentScale = ContentScale.Fit,
                                    modifier = imageModifier
                                )
                            }

                            // Divider line + draggable handle
                            val dividerX = containerWidthPx * splitFraction
                            val lineColor = MaterialTheme.colorScheme.primary
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawLine(
                                    color = lineColor,
                                    start = Offset(dividerX, 0f),
                                    end = Offset(dividerX, size.height),
                                    strokeWidth = 3.dp.toPx()
                                )
                            }

                            // Handle pill (always draggable even in 100% zoom mode!)
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            x = (dividerX - 24.dp.toPx()).roundToInt(),
                                            y = ((containerHeightPx / 2f) - 24.dp.toPx()).roundToInt()
                                        )
                                    }
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .border(2.dp, MaterialTheme.colorScheme.onPrimary, CircleShape)
                                    .pointerInput(Unit) {
                                        detectHorizontalDragGestures { change, dragAmount ->
                                            change.consume()
                                            splitFraction = (splitFraction + dragAmount / containerWidthPx)
                                                .coerceIn(0.05f, 0.95f)
                                        }
                                    }
                                    .testTag("preview_curtain_handle"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CompareArrows,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            // Top corner badges
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                PreviewCornerPill(
                                    label = "${str(R.string.preview_before)} • ${job.detectedFormat.displayName}"
                                )
                                PreviewCornerPill(
                                    label = "${str(R.string.preview_after)} • Q${previewData.qualityUsed}"
                                )
                            }
                        }
                    }

                    if (isCalculating) {
                        Surface(
                            modifier = Modifier.align(Alignment.Center),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            tonalElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                                Text(str(R.string.preview_calculating), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                // Bottom live telemetry + quality tuner (300ms debounced in ViewModel)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val sizeText = if (previewData != null) {
                            str(R.string.preview_estimated_size, FormatSignatureDetector.formatBytes(previewData.estimatedOutputBytes))
                        } else {
                            str(R.string.preview_calculating)
                        }
                        Text(
                            text = sizeText,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )

                        if (previewData != null && job.sourceSizeBytes > 0L) {
                            val savings = (((job.sourceSizeBytes - previewData.estimatedOutputBytes).toDouble() / job.sourceSizeBytes.toDouble()) * 100.0).toInt()
                            val badgeColor = if (savings >= 0) LocalExtendedColors.current.success else MaterialTheme.colorScheme.tertiary
                            Text(
                                text = "${previewData.outputWidth}×${previewData.outputHeight}  •  ${if (savings >= 0) "-$savings%" else "+${-savings}%"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = badgeColor
                            )
                        }
                    }

                    if (!settings.targetSizeEnabled) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "${str(R.string.setting_quality)}: ${settings.quality}",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.width(104.dp)
                            )
                            Slider(
                                value = settings.quality.toFloat(),
                                onValueChange = { onQualityChange(it.roundToInt()) },
                                valueRange = 1f..100f,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("preview_quality_slider")
                            )
                        }
                    }

                    Text(
                        text = str(R.string.preview_drag_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewCornerPill(label: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private class LeftCurtainShape(private val fraction: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): androidx.compose.ui.graphics.Outline {
        val rect = Rect(0f, 0f, size.width * fraction.coerceIn(0f, 1f), size.height)
        return androidx.compose.ui.graphics.Outline.Rectangle(rect)
    }
}
