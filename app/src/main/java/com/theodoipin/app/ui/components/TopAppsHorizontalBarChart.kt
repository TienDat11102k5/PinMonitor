package com.theodoipin.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theodoipin.app.R
import com.theodoipin.app.domain.model.AppLanguage
import com.theodoipin.app.domain.model.ConfidenceLevel
import com.theodoipin.app.domain.model.TopAppChartEntry
import com.theodoipin.app.domain.model.TopAppChartMetric

@Composable
fun TopAppsHorizontalBarChart(
    entries: List<TopAppChartEntry>,
    metric: TopAppChartMetric,
    activeLanguage: AppLanguage,
    onSelectMetric: (TopAppChartMetric) -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = activeLanguage.toLocale()
    val chartCd = stringResource(R.string.cd_chart_top_apps)
    val estimatedBadge = stringResource(R.string.label_estimated_badge)
    val insufficientText = stringResource(R.string.label_insufficient_data)
    val textMeasurer = rememberTextMeasurer()

    val top10 = remember(entries, metric) {
        entries.sortedByDescending { entry ->
            when (metric) {
                TopAppChartMetric.MAH -> entry.estimatedMah ?: -1.0
                TopAppChartMetric.PERCENT -> entry.estimatedCapacityPercent ?: -1.0
                TopAppChartMetric.TIME -> entry.foregroundDurationMs.toDouble()
            }
        }.take(10)
    }

    var selectedIndex by remember(top10, metric) { mutableStateOf<Int?>(null) }

    val barColor = MaterialTheme.colorScheme.primary
    val selectedBarColor = MaterialTheme.colorScheme.tertiary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val labelColor = MaterialTheme.colorScheme.onSurface
    val labelStyle = remember(labelColor) { TextStyle(color = labelColor, fontSize = 11.sp) }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.chart_top_apps_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = estimatedBadge,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = metric == TopAppChartMetric.MAH,
                    onClick = { onSelectMetric(TopAppChartMetric.MAH) },
                    label = { Text(stringResource(R.string.chart_metric_mah)) }
                )
                FilterChip(
                    selected = metric == TopAppChartMetric.PERCENT,
                    onClick = { onSelectMetric(TopAppChartMetric.PERCENT) },
                    label = { Text(stringResource(R.string.chart_metric_percent)) }
                )
                FilterChip(
                    selected = metric == TopAppChartMetric.TIME,
                    onClick = { onSelectMetric(TopAppChartMetric.TIME) },
                    label = { Text(stringResource(R.string.chart_metric_time)) }
                )
            }

            if (top10.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = insufficientText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val selectedEntry = selectedIndex?.let { top10.getOrNull(it) }
                Text(
                    text = if (selectedEntry != null) {
                        val valStr = when (metric) {
                            TopAppChartMetric.MAH -> selectedEntry.estimatedMah?.let {
                                "${String.format(locale, stringResource(R.string.format_mah), it)} ($estimatedBadge)"
                            } ?: insufficientText
                            TopAppChartMetric.PERCENT -> selectedEntry.estimatedCapacityPercent?.let {
                                "${String.format(locale, stringResource(R.string.format_percent_decimal), it)} ($estimatedBadge)"
                            } ?: insufficientText
                            TopAppChartMetric.TIME -> formatDurationForChart(selectedEntry.foregroundDurationMs)
                        }
                        val confStr = when (selectedEntry.confidence) {
                            ConfidenceLevel.HIGH -> stringResource(R.string.label_confidence_high)
                            ConfidenceLevel.MEDIUM -> stringResource(R.string.label_confidence_medium)
                            ConfidenceLevel.LOW -> stringResource(R.string.label_confidence_low)
                        }
                        stringResource(
                            R.string.chart_top_apps_selected_point,
                            selectedEntry.displayName,
                            valStr,
                            confStr
                        )
                    } else {
                        stringResource(R.string.chart_top_apps_touch_hint)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selectedEntry != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )

                val maxValue = remember(top10, metric) {
                    val rawMax = top10.maxOfOrNull { entry ->
                        when (metric) {
                            TopAppChartMetric.MAH -> entry.estimatedMah ?: 0.0
                            TopAppChartMetric.PERCENT -> entry.estimatedCapacityPercent ?: 0.0
                            TopAppChartMetric.TIME -> entry.foregroundDurationMs.toDouble()
                        }
                    } ?: 0.0
                    rawMax.coerceAtLeast(0.001)
                }

                val rowHeightDp = 30.dp
                val totalHeight = rowHeightDp * top10.size

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(totalHeight)
                        .semantics { contentDescription = chartCd }
                        .pointerInput(top10) {
                            val rowH = size.height / top10.size.toFloat()
                            detectTapGestures { offset ->
                                val idx = (offset.y / rowH).toInt().coerceIn(0, top10.lastIndex)
                                selectedIndex = idx
                            }
                        }
                ) {
                    val rowH = size.height / top10.size.toFloat()
                    val labelAreaW = (size.width * 0.36f).coerceIn(90.dp.toPx(), 150.dp.toPx())
                    val barStartX = labelAreaW + 8.dp.toPx()
                    val barMaxW = (size.width - barStartX - 4.dp.toPx()).coerceAtLeast(1f)
                    val barH = (rowH * 0.56f).coerceAtLeast(8.dp.toPx())

                    top10.forEachIndexed { idx, entry ->
                        val rowTop = idx * rowH
                        val measuredName = textMeasurer.measure(
                            text = entry.displayName,
                            style = labelStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            constraints = androidx.compose.ui.unit.Constraints(maxWidth = labelAreaW.toInt())
                        )
                        drawText(
                            textLayoutResult = measuredName,
                            topLeft = Offset(0f, rowTop + (rowH - measuredName.size.height) / 2f)
                        )

                        val barTop = rowTop + (rowH - barH) / 2f
                        drawRoundRect(
                            color = trackColor,
                            topLeft = Offset(barStartX, barTop),
                            size = Size(barMaxW, barH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )

                        val value = when (metric) {
                            TopAppChartMetric.MAH -> entry.estimatedMah
                            TopAppChartMetric.PERCENT -> entry.estimatedCapacityPercent
                            TopAppChartMetric.TIME -> entry.foregroundDurationMs.toDouble()
                        }
                        if (value != null && value > 0.0) {
                            val frac = (value / maxValue).toFloat().coerceIn(0.03f, 1f)
                            drawRoundRect(
                                color = if (selectedIndex == idx) selectedBarColor else barColor,
                                topLeft = Offset(barStartX, barTop),
                                size = Size(barMaxW * frac, barH),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                        } else if (value == null) {
                            val noDataLabel = textMeasurer.measure(
                                text = insufficientText,
                                style = labelStyle.copy(fontSize = 10.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                constraints = androidx.compose.ui.unit.Constraints(maxWidth = barMaxW.toInt())
                            )
                            drawText(
                                textLayoutResult = noDataLabel,
                                topLeft = Offset(
                                    barStartX + 6.dp.toPx(),
                                    rowTop + (rowH - noDataLabel.size.height) / 2f
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
